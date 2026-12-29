# HOST directories in ESA/390 0.82.7

## Change the existing SOURCES alias while CP is running

From MAIN with OPERATOR delegation, inspect the mappings first. All aliases
are per direction. Confirm that the mapped directory contains only files
intended for everyone with the applicable grants. Then enter

    CP MSG OPERATOR QUERY HOST
    CP MSG OPERATOR SET HOST UPLOAD SOURCES SHARED
    CP MSG OPERATOR QUERY HOST UPLOAD

If the path is also wrong, use DEFINE with the same alias. This example
assigns the upload folder under the active VM state. The directory must exist.

    CP MSG OPERATOR DEFINE HOST UPLOAD SOURCES upload SHARED
    CP MSG OPERATOR DEFINE HOST DOWNLOAD BACKUP download PRIVATE

A changed definition takes effect on the next transfer and persists in cp.edn.
An identical definition reports that the alias already has that configuration.
An invalid destination leaves the prior mapping intact. Directory changes do
not copy, move or remove files. They preserve grants and the administrative
default selection. Explicitly revoke any unwanted grants before repointing
an alias. A directory can be shared with several users. Existing grants
will apply to the new path.

## Access rules

| Mode | Guest sees | MAIN and OPERATOR see |
| --- | --- | --- |
| PRIVATE | Directory plus uppercase user ID | Configured directory |
| SHARED | Configured directory directly | Configured directory |

New aliases default to PRIVATE. Old entries without a mode are PRIVATE.
Redefining a path without a mode retains the existing mode. Specify the mode
explicitly when correcting both. The reserved DEFAULT root remains private
for guests. SET HOST UPLOAD DEFAULT SOURCES retains its older meaning of
choosing the administrative default. Modes are for named aliases.

The commands below illustrate individual permissions. Run only those needed.

    CP MSG OPERATOR GRANT HGLABPLH HOST UPLOAD SOURCES
    CP MSG OPERATOR GRANT HGLABPLH HOST DIR SOURCES
    CP MSG OPERATOR GRANT HGLABPLH HOST EXISTS UPLOAD SOURCES
    CP MSG OPERATOR GRANT HGLABPLH HOST DOWNLOAD BACKUP
    CP MSG OPERATOR GRANT HGLABPLH HOST EXISTS DOWNLOAD BACKUP
    CP MSG OPERATOR GRANT HGLABPLH QUERY HOST

To withdraw one permission use CP MSG OPERATOR REVOKE HGLABPLH HOST DIR SOURCES,
for example. The guest query shows SHARED on shared entries and omits the
marker on private entries for compatibility. It does not disclose host paths.

SHARED permits access to the common directory only for granted operations.
It grants no new command. Guest transfers still require an owned disk.
UPLOAD needs a writable disk. No guest replacement or traversal is allowed.
SHARED DOWNLOAD creates files in a common namespace. The first writer wins,
and another write to that filename gets RC 4. EXISTS DOWNLOAD can disclose
whether a shared filename is taken. DIR lists only the upload side.
Use separate input and output roots to prevent accidental redistribution.

## Guest test

Run this as HGLABPLH. The selection applies to the current EXEC.

    /* REXX */
    address HOST
    'USE UPLOAD SOURCES'
    if rc <> 0 then exit rc
    'DIR * (STEM OUTPUT.'
    if rc <> 0 then exit rc
    say output.0 'files'
    do i = 1 to output.0
      say output.i
    end
    exit 0

To switch back, ensure upload/HGLABPLH exists and run

    CP MSG OPERATOR SET HOST UPLOAD SOURCES PRIVATE

## Offline CLI and GUI

Use the following only after shutdown. Choose the statements relevant
to your setup. Replace the example state with the correct path.

    state="$HOME/vm-state"
    sh cli.sh HOST "$state" SET HOST UPLOAD SOURCES SHARED
    sh cli.sh HOST "$state" SET HOST DOWNLOAD BACKUP PRIVATE
    sh cli.sh HOST "$state" DEFINE HOST UPLOAD SOURCES "New Input" SHARED
    sh cli.sh HOST "$state" DEFINE HOST DOWNLOAD BACKUP "New Output" PRIVATE
    sh cli.sh HOST "$state" QUERY HOST

The final unquoted PRIVATE or SHARED is a mode word. Quote paths containing
spaces and specify an explicit mode for a directory ending in a mode word.
Use sh cli-gui.sh and select State folder, direction, alias and mode. Append
SET changes only the mode. Append DEFINE also uses the Directory field.
Review all commands before Run. No command starts the VM.

See [HOST grants](HOST-GRANTS.md) and [the command reference](COMMANDS.md).
