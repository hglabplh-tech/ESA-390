// See VSAM.md in the project root.
package esa390.dasd;

import java.nio.file.Path;
import java.util.HexFormat;
import static java.lang.Long.parseLong;

/** Binary-safe access from programs that can launch Java. Each process owns the volume lock. */
public final class VsamCli {
    /** Create an instance with no per-instance configuration. */
    public VsamCli() {}
    /** Hexadecimal codec for CLI records. */
    private static final HexFormat HEX = HexFormat.of();
    /**
     * Print address, key and record as tab-separated output for external clients.
     * @param row VSAM row to display
     */
    private static void print(Vsam.Row row) {
        System.out.printf("%d\t%s\t%s%n", row.address(), HEX.formatHex(row.key()), HEX.formatHex(row.data()));
    }
    /**
     * Runs the command-line example with the supplied volume and cluster arguments.
     * @param args command-line arguments in invocation order
     * @throws Exception if the command or its file operation fails
     */
    public static void main(String[] args) throws Exception {
        if(args.length < 3)
            throw new IllegalArgumentException("image cluster scan|get|put|update|erase [keyHex|address] [recordHex]");
        try (var vol=new Volume(Path.of(args[0])); var h=new Vsam(vol,args[1])) {
            String op=args[2];
            int required=switch(op) {
                case "scan" -> 3;
                case "get","erase" -> 4;
                case "put","update" -> 5;
                default -> throw new IllegalArgumentException("Unknown VSAM operation");
            };
            if(args.length!=required) throw new IllegalArgumentException("Wrong number of operands");
            if(op.equals("scan")) { h.scan().forEach(VsamCli::print); return; }
            boolean keyed=h.spec.org()==Vsam.Org.KSDS;
            byte[] key=keyed && !op.equals("put") ? HEX.parseHex(args[3]) : null;
            long addr=keyed ? 0 : parseLong(args[3]);
            switch(op) {
                case "get" -> print(h.get(addr,key));
                case "put" -> print(h.put(addr,HEX.parseHex(args[4])));
                case "update" -> h.update(addr,key,HEX.parseHex(args[4]));
                case "erase" -> h.erase(addr,key);
            }
        } catch(Vsam.Feedback ex) {
            System.err.println(ex.getMessage());
            System.exit(ex.code);
        }
    }
}
