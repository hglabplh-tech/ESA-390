# Offline administration on Java 21

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

In the application folder, run any of the following commands. Use the
launcher alongside its matching vm-admin, admin directory and JAR.

```sh
sh cli.sh RELEASE
sh cli.sh --help
sh cli.sh --gui
sh cli.sh --batch examples/host/check.batch
```

RELEASE prints the software version. VERSION prints the configuration
identifier. The graphical editor starts with RELEASE and HELP. Replace
the text with one command per line and press Run. Results appear below.
Run executes the whole editor each time. The editor waits for completion
before allowing another run or closing. For the interactive machine
console use `sh cli.sh --console "$HOME/vm-state"` instead.

## Batch input

Stop the VM before offline administration. For live changes use CP as
described in [HOST grants](HOST-GRANTS.md). These example commands assume
the account and the two directories have already been configured.

```sh
state="$HOME/vm-state"
sh cli.sh --batch - <<END
HOST "$state" GRANT HGLABPLH HOST UPLOAD SOURCES
HOST "$state" GRANT HGLABPLH HOST DIR SOURCES
HOST "$state" GRANT HGLABPLH HOST DOWNLOAD BACKUP
HOST "$state" GRANT HGLABPLH HOST EXISTS UPLOAD SOURCES
HOST "$state" GRANT HGLABPLH HOST EXISTS DOWNLOAD BACKUP
END
```

A UTF-8 batch file uses the same lines as the editor. Use absolute paths.
Quote a whole operand with single or double quotes to preserve spaces.
Blank lines and lines beginning with # are ignored. The editor and file
reader do no shell expansion or escaping. The shell expands $state in the
unquoted here-document above. Nested GUI, BATCH and CONSOLE calls are rejected.

Quoting is checked before execution. Commands then run in order, acquiring
their usual locks separately. An error stops the batch with exit code 8
and a line number. Earlier successful changes persist. Check them before
retrying. Success returns 0. Use only trusted input, since offline commands
have the privileges of the local administrator.

See [disk backup](DISK-BACKUP.md) and [migration](MIGRATION.md).

## Release 0.82.6

Launch the graphical editor with sh cli-gui.sh or sh cli.sh --gui.
Choose State folder, enter the user, select a template and click Append.
For New CMS disk, enter device, serial and optional MiB in the operands
field. For Backup or Verify archive enter a ZIP path. Open batch loads
a UTF-8 file for review. Clear removes the editor text. Run executes all
lines, including previously appended commands. Clear completed commands
before preparing a different operation. The GUI is a local offline tool.
Use MAIN for [live OPERATOR commands](README-0.82.6.md).

    HOST "STATE_DIR" GRANT userid QUERY HOST
    HOST "STATE_DIR" REVOKE userid QUERY HOST
    VOLUMES "STATE_DIR"
    DISKS "STATE_DIR" userid
    NEWDISK "STATE_DIR" userid vdev serial [MiB]
