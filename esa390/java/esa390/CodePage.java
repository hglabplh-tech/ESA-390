// See CODEPAGE.md for the guest startup policy.
package esa390;

import java.nio.charset.Charset;
import java.util.List;
import java.util.Locale;

/** Boot-time text encoding for the shared guest runtime. See CODEPAGE.md. */
public final class CodePage {
    /** One-byte EBCDIC pages supported by the 3270 presentation space. */
    private static final List<String> PAGES = List.of("037", "273", "1047", "1141");
    /** The default also applies to standalone assembler tools. */
    private static volatile String active = "037";
    /** Concurrent CP instances sharing a JVM must agree on their active page. */
    private static int hosts;
    /** Static service. */
    private CodePage() {}

    /** Validate a proposed page before saving it.
     * @param value CP operand
     * @return canonical three- or four-digit identifier
     */
    public static String validate(String value) {
        String id = value == null ? "" : value.toUpperCase(Locale.ROOT);
        if (id.startsWith("CP")) id = id.substring(2);
        if ("37".equals(id)) id = "037";
        if (id == null || !PAGES.contains(id) || !Charset.isSupported("Cp" + id))
            throw new IllegalArgumentException("Expected CODEPAGE " + supported());
        return id;
    }

    /** List the supported EBCDIC pages for CP QUERY CODEPAGE LIST.
     * @return the supported CP command names in display order */
    public static String supported() { return "CP" + String.join(" CP", PAGES); }

    /** Join the process-wide runtime at boot, never halfway through a screen.
     * @param value saved directory setting
     */
    public static synchronized void open(String value) {
        String id = validate(value);
        if (hosts > 0 && !active.equals(id))
            throw new IllegalStateException("Start the second code page in a separate JVM");
        active = id;
        hosts++;
    }

    /** Release the page after the last guest worker has stopped. */
    public static synchronized void close() {
        if (--hosts == 0) active = "037";
    }

    /** Keep the guest C byte interface separate from EBCDIC cells.
     * @return single-byte C text encoding, with the Euro sign on page 1141 */
    public static Charset cText() {
        return "1141".equals(active) ? Charset.forName("ISO-8859-15")
                                    : java.nio.charset.StandardCharsets.ISO_8859_1;
    }

    /** Report the booted page, even when a change is pending.
     * @return active EBCDIC identifier */
    public static String id() { return active; }

    /** Resolve the charset for the current host.
     * @return Java charset name for guest text */
    public static String name() { return "Cp" + active; }
}
