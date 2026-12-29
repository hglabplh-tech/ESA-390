# Cold boot and portable VM state

[Offline disk backup, verification and restore](DISK-BACKUP.md)
[VM format version and offline migration](VM-VERSION.md)

Start the packaged application with an absolute path, for example on macOS

    sh start.sh --state-dir "$HOME/Virtual Machines/ESA390"
    java -Desa390.tick.ms=500 -jar ESA390-0.82.8.jar --state-dir "$HOME/Virtual Machines/ESA390"

For double click, put one absolute directory path in ~/.esa390/state-dir.txt (UTF-8, no quotes or shell variables). Precedence is --state-dir or positional directory, JVM property esa390.state.dir, ESA390_STATE_DIR, configuration file, then ~/.esa390/cp-home for packaged launches. An empty or missing directory creates a fresh lab. Verify the path with QUERY STATE at the operator console. Use POWER ON, IPL 249 and normal logon. Only one CP may own a directory. Back up older installations before upgrading.

## Durability

CP publishes cp.edn by forced temporary write and atomic rename on each directory commit. This includes credentials as password verifiers, privileges, guest configuration, spool and notes. Modified HostIO devices flush at close. The state.edn generation for local devices and CP commits advances on a coalescing timer (default 1000 ms, 50 to 60000 ms). This is a marker, not a second disk copy. Reads do not dirty devices. External volumes remain in their registered locations during operation.

Disk-backed CICS writes the KSDS and CICS.STATE to a staged image before atomic publication. The shared checkpoint contains committed data, TS, TD, CWA and journal. Rollback may update the journal. Private workspaces, locks and tasks are discarded. Keep free space for a second CICS image and a complete shutdown archive. Do not edit the backing KSDS independently.

## Stop and restore

Use POWER OFF or SHUTDOWN at the operator console and wait for completion. EXIT in text mode and closing the operator window also request shutdown. Finish jobs and save editor buffers first. The live directory is the normal restart source. A clean application shutdown after IPL also generates shutdown.zip with CP metadata, IPL image, registered disks including copies of external volumes, CICS images, TSO private disks and system logs. It replaces the prior archive after successful creation. Keep independent backup generations. Copy the closed directory or extract shutdown.zip into a new empty directory and select it at launch. Local disk references follow the directory. Use the archive when moving external disks. Preserve the matching JAR separately.

This is a cold boot. Sessions, CPU registers, active jobs, uncommitted inputs, temporary messages, external tape and transfer files are outside the checkpoint. Abrupt termination can leave partial in-place device writes. The archive is unencrypted and contains private data. Restrict access to the VM directory and all backups. Use a local filesystem supporting atomic rename. Do not run external writers against active images.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
