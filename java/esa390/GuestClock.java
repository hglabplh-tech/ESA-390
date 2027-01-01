package esa390;

import java.time.*;
import java.util.*;

/** Shared guest display zone. Never change the JVM default or the host time. */
public final class GuestClock {
    private static volatile String current = "HOST";
    private static int users;
    private static final SortedSet<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    static {
        names.addAll(ZoneId.getAvailableZoneIds());
        Collections.addAll(names, "HOST", "UTC", "MEZ", "MESZ");
    }
    private GuestClock() {}

    /** Return a known canonical region, or a validated fixed offset. */
    public static String validate(String arg) {
        String name = arg == null ? "" : arg.trim().toUpperCase(Locale.ROOT);
        for (String id : names) if (id.equalsIgnoreCase(name)) return id;
        if (name.matches("(UTC)?[+-]\\d{2}:\\d{2}"))
            return "UTC" + ZoneOffset.of(name.replace("UTC", "")).getId().replace("Z","+00:00");
        throw new IllegalArgumentException("Expected HOST, UTC, MEZ, MESZ, +/-HH:MM or a region from QUERY CLOCK LIST");
    }
    /** Filter by prefix for short terminals. */
    public static String list(String prefix) {
        return String.join(" ", names.stream().filter(id ->
            id.regionMatches(true,0,prefix,0,prefix.length())).toList());
    }
    /** MEZ and MESZ are fixed offsets. Europe/Berlin follows the seasonal rules. */
    public static Clock clock() {
        String id = current;
        return Clock.system(switch(id) {
            case "HOST" -> ZoneId.systemDefault();
            case "MEZ" -> ZoneOffset.ofHours(1);
            case "MESZ" -> ZoneOffset.ofHours(2);
            default -> ZoneId.of(id);
        });
    }
    /** Render one instant with the effective UTC offset. */
    public static String time() { return OffsetDateTime.now(clock()).toString(); }
    public static synchronized String query() { return "CLOCK " + current + " " + time(); }

    /** Simultaneous test machines in one JVM may share only the same zone. */
    public static synchronized void open(String id) {
        String next = validate(id);
        if (users != 0 && !current.equals(next)) throw new IllegalStateException("Conflicting guest clock");
        current = next;
        users++;
    }
    public static synchronized void close() { if (--users == 0) current = "HOST"; }
    /** Persist before publishing. Failed writes leave the active clock unchanged. */
    public static synchronized String change(String name, Runnable save) {
        if (users != 1) throw new IllegalStateException("Only one CP may be open for clock changes");
        String next = validate(name);
        save.run();
        current = next;
        return query();
    }
}
