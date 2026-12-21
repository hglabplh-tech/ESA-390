// See VSAM.md in the project root.
import esa390.dasd.*;
import java.nio.file.Path;
import java.nio.charset.Charset;
/** Demonstrate keyed access to the DEMO.CLIENTS cluster. */
class VsamRead {
    /** Create an instance with no per-instance configuration. */
    VsamRead() {}
    /**
     * Runs the command-line example with the supplied volume and the DEMO.CLIENTS cluster.
     * @param args command-line arguments in invocation order
     * @throws Exception if the command or its file operation fails
     */
    public static void main(String[] args) throws Exception {
        var charset=Charset.forName("Cp037");
        try (var volume=new Volume(Path.of(args[0]));
             var clients=new Vsam(volume, "DEMO.CLIENTS")) {
            var row=clients.get(0,"0001".getBytes(charset));
            System.out.println(new String(row.data(),charset).stripTrailing());
        }
    }
}
