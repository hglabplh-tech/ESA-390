// PLI.md documents the guest-language bridges.
package esa390.pli;

import esa390.CodePage;
import esa390.c.*;
import esa390.cobol.Cobol72;
import esa390.fortran.Fortran77;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Cross-language adapters never resolve a host path. */
public final class Foreign {
  /** Utility class. */
  private Foreign() {}

  /** Limit nested language switches even when a callee creates another interpreter. */
  private static final ThreadLocal<Integer> DEPTH = ThreadLocal.withInitial(() -> 0);

  /**
   * Run a guest program with copied signed fullwords and a signed result.
   *
   * @param driver current guest device
   * @param cancel cancellation predicate
   * @param lang target runtime
   * @param name CMS source member on disk A
   * @param values positional numeric arguments
   * @param bytes available memory
   * @return guest return code
   */
  public static int run(
      Streams.Device driver,
      BooleanSupplier cancel,
      String lang,
      String name,
      Object[] values,
      int bytes) {
    int depth = DEPTH.get();
    if (depth >= 8
        || cancel.getAsBoolean()
        || values.length > 16
        || !name.matches("[A-Z0-9@$#]{1,8}"))
      throw new IllegalArgumentException("Invalid guest call " + name);
    DEPTH.set(depth + 1);
    try {
      int[] args =
          Arrays.stream(values).mapToInt(v -> Arithmetic.decimal(v).intValueExact()).toArray();
      String type = lang.equals("ASM") ? "ASSEMBLE" : lang;
      String source =
          new String(driver.transfer(name + " " + type + " A", "r", null), CodePage.cText());
      if (source.length() > 65536) throw new IllegalArgumentException("Foreign source too large");
      if (lang.equals("PLI")) return new Pli(source).runWords(driver, cancel, bytes, args);
      if (lang.equals("ASM")) {
        int[] rc = driver.assemble(source, args);
        if (rc == null || rc.length != 1)
          throw new IllegalArgumentException("Assembler call failed " + name);
        return rc[0];
      }
      if (lang.equals("C"))
        return new GuestC(source).runWithArgs(new Heap(4096, bytes), driver, args, cancel);
      if (args.length != 0)
        throw new IllegalArgumentException(lang + " requires a zero-argument program");
      class Console implements Fortran77.Devices, Cobol72.Devices {
        public int cics(
            int i,
            java.util.function.Function<String, String> g,
            java.util.function.BiConsumer<String, String> p) {
          throw new UnsupportedOperationException("No CICS task");
        }

        public void print(String line) {
          driver.transfer("STDOUT", "w", (line + "\n").getBytes(CodePage.cText()));
        }

        public String input() {
          return null;
        }

        public String read(String member) {
          throw new UnsupportedOperationException("Console bridge only");
        }

        public void write(String member, String data) {
          throw new UnsupportedOperationException("Console bridge only");
        }
      }
      if (lang.equals("COBOL")) return Cobol72.run(Cobol72.compile(source), new Console());
      if (lang.equals("FORTRAN")) return Fortran77.run(Fortran77.compile(source), new Console());
      throw new IllegalArgumentException("Unknown language " + lang);
    } finally {
      if (depth == 0) DEPTH.remove();
      else DEPTH.set(depth);
    }
  }
}
