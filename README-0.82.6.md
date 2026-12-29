# ESA/390 0.82.6 upgrade and operator guide

Use the full ZIP in a fresh application directory or apply ESA826-Patch.zip
beside project.clj in a copy of ESA825-Full.zip. Keep the stopped VM state
and its independent backup separate. The patch leaves the unused 0.82.5 JAR
in place. Software and admin scripts must match. No disk or configuration
format change is required. Start the new JAR once to use the new commands.

    sh cli.sh RELEASE
    java -jar ESA390-0.82.6.jar --state-dir "$HOME/vm-state"

Replace the example path with the existing state. See the [regression report](verification/ESA826.txt).

## Let a guest inspect its own HOST permissions

As MAIN with OPERATOR delegation, enter the following in CMS.

    CP GRANT HGLABPLH QUERY HOST
    CP QUERY RIGHTS HGLABPLH

The grant persists in cp.edn. An already logged-on guest can immediately run

    CP QUERY HOST
    CP QUERY HOST UPLOAD
    CP QUERY HOST DOWNLOAD

Example with the five scoped [transfer grants](HOST-GRANTS.md) already in place

    HOST ENABLED
    UPLOAD SOURCES READ DIR EXISTS
    DOWNLOAD BACKUP WRITE EXISTS

READ means uploading from host storage to the guest. WRITE means downloading
from a guest disk to host storage. DIR and EXISTS are separate capabilities.
DEFAULT identifies the original private root if granted. Only assigned
aliases appear. A user with no transfer rights sees only the HOST status.
No host paths, other users or unassigned aliases appear. DISABLED indicates
configured permissions cannot currently be used. The query checks grants,
not the physical availability of a directory.

MAIN and OPERATOR keep their administrative listing. To withdraw only
the ability to list permissions, enter

    CP REVOKE HGLABPLH QUERY HOST

This does not revoke transfers. To remove an individual transfer right use,
for example, CP REVOKE HGLABPLH HOST DIR SOURCES. Use the complete
DEFINE HOST syntax for new aliases as documented in [HOST administration](HOST-ADMIN.md).

## Offline administration

Run one of these alternatives against a stopped state. The first grants
query permission and the second withdraws it.

    sh cli.sh HOST "$HOME/vm-state" GRANT HGLABPLH QUERY HOST
    sh cli.sh HOST "$HOME/vm-state" REVOKE HGLABPLH QUERY HOST

The GUI and batch syntax omit the leading sh cli.sh. See [CLI](CLI.md).

## Live administration through OPERATOR

Use MAIN in CMS. Enter one line at a time and inspect the reply and RC.
Use CP RECEIVE MSG to retrieve queued operator messages.

    CP MSG OPERATOR CLI HELP
    CP MSG OPERATOR CLI RELEASE
    CP MSG OPERATOR CLI VERSION
    CP MSG OPERATOR CLI VOLUMES
    CP MSG OPERATOR CLI DISKS HGLABPLH

VERSION returns the configuration identifier. VOLUMES lists serial, kind
and device units. DISKS lists address, volume, mode, start and length.
These two lists omit host file paths. Existing HOST operations use
their ordinary syntax after OPERATOR, without CLI. For example

    CP MSG OPERATOR GRANT HGLABPLH QUERY HOST

A user with MSG OPERATOR alone cannot run administrative CLI actions.

### Create a disk only if needed

Check for an unused address and volume name first. Create one new writable
CMS disk for an existing user using either the live or offline form, once.

    CP MSG OPERATOR CLI NEWDISK HGLABPLH 194 HG0194 32

The offline equivalents are

    sh cli.sh VOLUMES "$HOME/vm-state"
    sh cli.sh DISKS "$HOME/vm-state" HGLABPLH
    sh cli.sh NEWDISK "$HOME/vm-state" HGLABPLH 194 HG0194 32

NEWDISK takes a hexadecimal virtual address, a unique alphanumeric serial
of 1 to 6 characters and optional physical size of 1 to 1024 MiB (default 16).
Two FBA blocks and CMS filesystem overhead reduce usable space. The new
file is hg0194.fba under the state directory. The operation saves a
cp.edn.before-*.bak configuration copy, creates a new file exclusively,
initializes and checks CMS, then publishes the volume and assignment together.
The configuration copy is not a full disk backup. An interruption may leave
an unregistered file. Inspect it before retrying. Do not reformat existing disks.

As HGLABPLH choose a free mode and enter

    ACCESS 194 E
    FILELIST * * E

Live provisioning holds the CP lock and can briefly pause other commands.
Backup, restore, migration, arbitrary host file registration and raw formatting
remain offline. The live handler cannot run shell commands or arbitrary batches.
