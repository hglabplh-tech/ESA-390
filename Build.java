// See BUILD.md for the offline build and verification steps.
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.*;
import java.util.regex.*;
import javax.tools.ToolProvider;

/** Offline build and launch helper for Java 21. Run from the project root. */
class Build {
    /** Resource roots follow build-uberjar.sh order. */
    static final String[] ROOTS = {"src","CICS/src","CMS","native","examples","CICS","VSE","MVS"};

    /** Read a quoted project setting without evaluating the project file. */
    static String setting(String pattern) throws IOException {
        var m=Pattern.compile(pattern+"\\s+\"([^\"]+)\"").matcher(Files.readString(Path.of("project.clj")));
        if (!m.find()) throw new IOException("Missing setting "+pattern);
        return m.group(1);
    }

    /** Invoke the same JDK with an argument vector, preserving spaces and quotes. */
    static int runJava(String... args) throws Exception {
        var cmd=new ArrayList<String>();
        cmd.add(Path.of(System.getProperty("java.home"),"bin",File.separatorChar=='\\'?"java.exe":"java").toString());
        cmd.addAll(Arrays.asList(args));
        return new ProcessBuilder(cmd).inheritIO().start().waitFor();
    }

    /** Copy one consistent runtime into both the compiler classpath and the executable JAR. */
    static void copyRuntime(JarOutputStream out) throws IOException {
        // Keep bytecode strictly newer than bundled sources across ZIP timestamp rounding.
        try(var runtime=new JarFile("runtime/clojure.jar")){
            for(var entry:Collections.list(runtime.entries())){
                if(entry.isDirectory()||!entry.getName().startsWith("clojure/"))continue;
                var copy=new JarEntry(entry.getName());
                copy.setTime(entry.getName().endsWith(".class") ? 978307200000L : 946684800000L);
                out.putNextEntry(copy);
                try(var input=runtime.getInputStream(entry)){input.transferTo(out);}
                out.closeEntry();
            }
        }
    }

    /** Compile sources, copy resources and publish the JAR only after successful packaging. */
    static void build(Path jar,Path work) throws Exception {
        for(String input:List.of("runtime/clojure.jar","src/icons/es9000.png","CICS/src/cics/languages.clj",
                "src/esa390/rxenv.clj","src/esa390/host_transfer.clj","src/esa390/batch_languages.clj","src/esa390/mvs/station.clj","java/esa390/cobol/Cobol72.java",
                "java/esa390/fortran/Fortran77.java","java/esa390/c/GuestIpc.java","java/esa390/c/NamedIpc.java"))
            if(!Files.isRegularFile(Path.of(input))) throw new IOException("Missing "+input+" - extract the complete source ZIP");
        Path classes=Files.createDirectory(work.resolve("classes"));
        System.out.println("[1/3] Compiling Java");
        var opts=new ArrayList<>(List.of("-encoding","UTF-8","-classpath",String.join(File.pathSeparator,"runtime/http/kwik-0.13.jar","runtime/cpp/jcpp-1.4.14.jar"),"-d",classes.toString()));
        try(var files=Files.walk(Path.of("java"))){
            files.filter(p->p.toString().endsWith(".java")&&!p.getFileName().toString().startsWith("._")).sorted().map(Path::toString).forEach(opts::add);
        }
        if(ToolProvider.getSystemJavaCompiler().run(null,null,null,opts.toArray(String[]::new))!=0)
            throw new IOException("Java compilation failed");
        // A separate runtime JAR keeps source lookup independent of filesystem timestamps.
        Path compiler=work.resolve("runtime.jar");
        try(var out=new JarOutputStream(Files.newOutputStream(compiler))){copyRuntime(out);}
        System.out.println("[2/3] Compiling Clojure and packaging "+jar);
        String cp=String.join(File.pathSeparator,compiler.toString(),classes.toString(),"runtime/cpp/jcpp-1.4.14.jar","runtime/cpp/slf4j-api-1.7.36.jar","runtime/cpp/slf4j-nop-1.7.36.jar",String.join(File.pathSeparator,ROOTS));
        String compile="""
            (try
              (doseq [unit '[cics.languages esa390.batch-languages esa390.mvs.station esa390.es9000]]
                (println "Compiling" unit)
                (compile unit))
              (catch Throwable t
                (.printStackTrace t System/err)
                (System/exit 1)))
            """;
        if(runJava("-Dfile.encoding=UTF-8","-Dclojure.compile.path="+classes,"-cp",cp,"clojure.main","-e",compile)!=0)
            throw new IOException("AOT failed. See the first exception and its Caused by lines above.");
        for(String root:ROOTS){
            Path dir=Path.of(root);
            if(!Files.isDirectory(dir))continue;
            try(var files=Files.walk(dir)){
                for(Path f:files.filter(Files::isRegularFile).toList()){
                    if(f.getFileName().toString().startsWith("._")||f.getFileName().toString().matches(".*\\.(clj|md|py)|\\.DS_Store|system\\.3390"))continue;
                    Path dest=classes.resolve(dir.relativize(f));
                    Files.createDirectories(dest.getParent());
                    Files.copy(f,dest);
                }
            }
        }
        Manifest manifest=new Manifest();
        var attrs=manifest.getMainAttributes();
        attrs.putValue("Manifest-Version","1.0");
        attrs.putValue("Class-Path","runtime/jdbc/mariadb-java-client-3.5.7.jar runtime/cpp/jcpp-1.4.14.jar runtime/cpp/slf4j-api-1.7.36.jar runtime/cpp/slf4j-nop-1.7.36.jar runtime/http/agent15-4.0.jar runtime/http/flupke-0.9.6.jar runtime/http/hkdf-2.0.0.jar runtime/http/io.whitfin.siphash-2.0.1.jar runtime/http/kwik-0.13.jar runtime/http/qpack-2.1.jar");
        attrs.putValue("Main-Class","esa390.es9000");
        attrs.putValue("Implementation-Version",setting("defproject esa390"));
        attrs.putValue("Implementation-Title","ESA 390");
        attrs.putValue("Implementation-Vendor","Harald Glab-Plhak");
        Files.createDirectories(jar.getParent().resolve("runtime/http"));
        Files.createDirectories(jar.getParent().resolve("runtime/jdbc"));
        Files.createDirectories(jar.getParent().resolve("runtime/cpp"));
        for(String dep:attrs.getValue("Class-Path").split(" "))
            Files.copy(Path.of(dep),jar.getParent().resolve(dep),StandardCopyOption.REPLACE_EXISTING);
        Path tmp=work.resolve("app.jar");
        try(var out=new JarOutputStream(Files.newOutputStream(tmp),manifest);var files=Files.walk(classes)){
            copyRuntime(out);
            for(Path f:files.filter(Files::isRegularFile).sorted().toList()){
                out.putNextEntry(new JarEntry(classes.relativize(f).toString().replace('\\','/')));
                Files.copy(f,out);
                out.closeEntry();
            }
        }
        String check="(try (require 'esa390.mvs.station 'cics.languages 'esa390.app-icon 'clojure.pprint) "+
            "((resolve 'esa390.app-icon/load-image)) ((resolve 'clojure.pprint/pprint) :verified) (catch Throwable t (.printStackTrace t) (System/exit 1)))";
        if(runJava("-Djava.awt.headless=true","-cp",tmp.toString(),"clojure.main","-e",check)!=0)
            throw new IOException("JAR verification failed");
        Files.move(tmp,jar,StandardCopyOption.REPLACE_EXISTING);
        System.out.println("Built "+jar);
    }

    /** Process build options separately from guest arguments and return the guest exit code. */
    public static void main(String[] args) throws Exception {
        Path target=Files.createDirectories(Path.of("target"));
        Path jar=target.resolve(setting(":uberjar-name"));
        var flags=new ArrayList<>(Arrays.asList(args));
        boolean start=!flags.isEmpty() && flags.get(0).equals("--run");
        if(start)flags.remove(0);
        boolean force=!flags.isEmpty() && List.of("--offline","--build").contains(flags.get(0));
        if(force)flags.remove(0);
        if(!start&&!flags.isEmpty())throw new IllegalArgumentException("Usage: java Build.java [--run [arguments]]");
        {
            Path work=Files.createTempDirectory(target,"build-");
            try{build(jar,work);}
            finally{
                try(var files=Files.walk(work)){
                    for(Path f:files.sorted(Comparator.reverseOrder()).toList())Files.delete(f);
                }
            }
        }
        if(start){
            System.out.println("[3/3] Starting "+jar);
            flags.addAll(0,List.of("-jar",jar.toString()));
            System.exit(runJava(flags.toArray(String[]::new)));
        }
    }
}
