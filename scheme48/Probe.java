// C90-837.md
import java.nio.file.*;
import esa390.c.*;
/** Run each member independently, without a CMS disk or link step. */
public class Probe {
  static Path root;
  static String read(String name) {
    try { return Files.readString(root.resolve(name)); }
    catch(Exception e){throw new IllegalArgumentException("missing "+name);}
  }
  public static void main(String[] args) {
    root=Path.of(args[0]);
    for(String line:read("S48MAP.DATA").split("\n")){
      String[] parts=line.split(" ");
      if(!parts[1].equals("C")) continue;
      try {
        String expanded=CPreprocessor.mapped(read(parts[0]+".C"),h->read(h+".H"),parts[0],read("CHEADERS.MAP"));
        GuestC.object(parts[0],expanded);
        System.out.println(line+" OK");
      } catch(Exception e){ System.out.println(line+" FAIL "+e.getMessage()); }
    }
  }
}
