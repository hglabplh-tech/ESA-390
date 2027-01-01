# CP SET ZONE and CP QUERY ZONE

Use MAIN or a privileged operator to set the system-wide display zone at a CP/CMS command line. Users can query it. Time comes from the host. This setting changes the guest's interpretation of the instant, never the Mac clock, JVM default, database server clock or stored UTC audit times. No restart is required. Existing screens reflect changes on refresh.

## Format

    CP SET ZONE identifier
    CP QUERY ZONE
    CP QUERY ZONE LIST [prefix]
    CP QUERY TIME

TIMEZONE and CLOCK are synonyms for ZONE in all three zone commands. CP Q abbreviates CP QUERY. Enter the identifier without quotes. Matching ignores case. Query output starts with CLOCK, then the saved ID and the current time with offset. Z means UTC. A failed validation leaves the previous setting active. cp.edn stores :clock-zone. A missing setting behaves like HOST. Use one CP per JVM to change the zone.

    CP QUERY ZONE LIST Asia/To
    CP SET ZONE Asia/Tokyo
    CP QUERY ZONE
    CP SET TIMEZONE Australia/Sydney
    CP QUERY TIMEZONE
    CP SET CLOCK Europe/Dublin
    CP QUERY CLOCK
    CP QUERY TIME

Select one of the following examples. Each SET replaces the previous global choice. For a permanent local civil time use a regional ID. A fixed offset ignores summer time and legislative changes.

| Desired clock | Command |
|---|---|
| Follow the host's default zone | CP SET ZONE HOST |
| Universal time | CP SET ZONE UTC |
| Fixed German standard time, UTC+01:00 | CP SET ZONE MEZ |
| Fixed German summer time, UTC+02:00 | CP SET ZONE MESZ |
| Germany with seasonal changes | CP SET ZONE Europe/Berlin |
| Fixed half-hour offset | CP SET ZONE +05:30 |
| Ireland | CP SET ZONE Europe/Dublin |
| Japan, Tokyo (Tokio) | CP SET ZONE Asia/Tokyo |
| India or Nepal | CP SET ZONE Asia/Kolkata or CP SET ZONE Asia/Kathmandu |
| China or Singapore | CP SET ZONE Asia/Shanghai or CP SET ZONE Asia/Singapore |
| Eastern Australia | CP SET ZONE Australia/Sydney |
| Central Australia | CP SET ZONE Australia/Adelaide or CP SET ZONE Australia/Darwin |
| Western Australia | CP SET ZONE Australia/Perth |
| North Africa | CP SET ZONE Africa/Cairo or CP SET ZONE Africa/Casablanca |
| West, East or Southern Africa | CP SET ZONE Africa/Lagos or Africa/Nairobi or Africa/Johannesburg |
| Western Russia | CP SET ZONE Europe/Moscow |
| Urals and Russian Far East | CP SET ZONE Asia/Yekaterinburg or Asia/Vladivostok or Asia/Kamchatka |
| Ukraine, Latvia, Georgia, Kazakhstan | CP SET ZONE Europe/Kyiv or Europe/Riga or Asia/Tbilisi or Asia/Almaty |
| United States | CP SET ZONE America/New_York or America/Los_Angeles |
| Brazil | CP SET ZONE America/Sao_Paulo |
| New Zealand and Hawaii | CP SET ZONE Pacific/Auckland or Pacific/Honolulu |
| Iceland | CP SET ZONE Atlantic/Reykjavik |
| Antarctic example | CP SET ZONE Antarctica/McMurdo |

Use a single city ID per command. There is no single USSR or Australian zone. Regional rules come from your Java installation. [Full identifier list](TIME-ZONES.md) records the build JDK and aliases. The running JVM is authoritative. Filter on short screens, for example CP QUERY ZONE LIST Africa/Na. The clock is used for CP QUERY TIME, CMS TIME and DATE, TSO TIME, MVS time displays, the login clock, 3270 ACTDATE and status clocks. Historical file timestamps are not rewritten.

## CP SET CODEPAGE and CP QUERY CODEPAGE

Code-page changes are global too. Unlike a zone change, switching to a different page takes effect when the emulator reopens the VM state. Test on a copy first. A page switch does not translate existing bytes. Check the keyboard and terminal settings before editing source files containing punctuation.

    CP QUERY CODEPAGE LIST
    CP QUERY CODEPAGE
    CP SET CODEPAGE CP1141
    CP QUERY CODEPAGE

For a fresh CP037 installation, the last output shows CODEPAGE CP037 ACTIVE - NEXT START CP1141. Stop normally, restart with the same state and repeat CP QUERY CODEPAGE. To return to the default, enter CP SET CODEPAGE CP037 and restart.

| Identifier | Use |
|---|---|
| CP037 | Default US EBCDIC |
| CP273 | German EBCDIC |
| CP1047 | Open Systems EBCDIC |
| CP1141 | German EBCDIC with euro |

UTF-8 remains a host/file encoding. See [code-page handling](CODEPAGE.md). The zone and EBCDIC selection are independent.
