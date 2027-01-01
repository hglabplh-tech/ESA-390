// SCHEME48-AUTO.md
package esa390.c;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static java.nio.charset.StandardCharsets.UTF_8;

/** One authenticated loopback connection per CMS EXEC invocation. */
public final class SchemeSession implements AutoCloseable {
    private Process child;
    private Socket socket;
    private DataInputStream input;
    private DataOutputStream output;

    /** Read trusted host settings only. */
    private static String option(String name, String fallback) {
        return System.getenv().getOrDefault(name, fallback);
    }

    /** The key travels over the child pipe, never in arguments or guest variables. */
    public SchemeSession(String user) throws IOException {
        this(user, Arrays.stream(option("ESA390_S48_USERS","MAIN").split(","))
                .anyMatch(x -> user.equalsIgnoreCase(x.trim())));
    }

    /** CP supplies its policy decision for the authenticated guest account. */
    public SchemeSession(String user, boolean authorized) throws IOException {
        if (!authorized || user == null || user.isBlank())
            throw new IOException("Scheme 48 access denied");
        String base = option("ESA390_S48_ROOT","");
        if (base.isBlank()) throw new IOException("Start through the ESA launcher");
        Path root=Path.of(base).toAbsolutePath();
        Path home=Path.of(option("S48_HOME",root.resolve("s48ref").toString()));
        Path vm=home.resolve("scheme48vm");
        Path image=Path.of(option("S48_IMAGE",home.resolve("scheme48.image").toString()));
        if (!Files.isExecutable(vm) || !Files.isRegularFile(image))
            throw new IOException("Build Scheme 48 first");
        byte[] key=new byte[32];
        new SecureRandom().nextBytes(key);
        try (ServerSocket listener=new ServerSocket(0,2,InetAddress.getByName("127.0.0.1"))) {
            listener.setSoTimeout(10000);
            ProcessBuilder worker=new ProcessBuilder(option("ESA390_S48_PYTHON","python3"),"-I","-u",
                root.resolve("scheme48/private_session.py").toString(),
                vm.toString(),image.toString(),Integer.toString(listener.getLocalPort()))
                 .redirectError(ProcessBuilder.Redirect.INHERIT);
            worker.environment().keySet().removeIf(k->k.startsWith("ESA390_DB_")||k.startsWith("ESA390_SQL_"));
            child=worker.start();
            try (OutputStream pipe=child.getOutputStream()) { pipe.write(key); }
            socket=listener.accept();
            socket.setSoTimeout(10000);
            input=new DataInputStream(socket.getInputStream());
            output=new DataOutputStream(socket.getOutputStream());
            if (!MessageDigest.isEqual(key,input.readNBytes(key.length)))
                throw new IOException("Scheme handshake failed");
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        } finally { Arrays.fill(key,(byte)0); }
    }

    /** Exchange one length-prefixed UTF-8 expression and result. */
    public String evaluate(String expr) throws IOException {
        byte[] bytes=expr.getBytes(UTF_8);
        if (bytes.length>8192 || expr.contains("\n") || expr.contains("\r") || expr.stripLeading().startsWith(","))
            throw new IOException("One Scheme expression required");
        return exchange(bytes, false);
    }

    /** Negative framing selects the Scheme loader for one complete CMS file. */
    public String loadSource(String source) throws IOException {
        byte[] bytes=source.getBytes(UTF_8);
        if (bytes.length>4194304) throw new IOException("Scheme source exceeds 4 MiB");
        socket.setSoTimeout(125000);
        return exchange(bytes, true);
    }

    /** A negative reply carries an interpreter diagnostic. */
    private String exchange(byte[] bytes, boolean batch) throws IOException {
        output.writeInt(batch ? ~bytes.length : bytes.length);
        output.write(bytes);
        output.flush();
        int n=input.readInt();
        boolean failed=n<0;
        if (failed) n=~n;
        if (n>262144) throw new IOException("Invalid response");
        byte[] data=new byte[n];
        input.readFully(data);
        String text=new String(data,UTF_8);
        if (failed) throw new IOException(text);
        return text;
    }

    /** Closing the socket lets the helper reap the interpreter. */
    public void close() {
        if (socket!=null) try { socket.close(); } catch(IOException ignored) {}
        if (child!=null) {
            try { if(child.waitFor(3,TimeUnit.SECONDS)) return; }
            catch(InterruptedException e) { Thread.currentThread().interrupt(); }
            child.descendants().forEach(ProcessHandle::destroyForcibly);
            child.destroyForcibly();
        }
    }
}
