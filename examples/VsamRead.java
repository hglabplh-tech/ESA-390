import esa390.dasd.*;
import java.nio.file.Path;
import java.nio.charset.Charset;
class VsamRead {
    /** Runs the command-line example with the supplied volume and cluster arguments. */
    public static void main(String[] args) throws Exception {
        var charset=Charset.forName("Cp037");
        try (var volume=new Volume(Path.of(args[0]));
             var clients=new Vsam(volume, "DEMO.CLIENTS")) {
            var row=clients.get(0,"0001".getBytes(charset));
            System.out.println(new String(row.data(),charset).stripTrailing());
        }
    }
}
