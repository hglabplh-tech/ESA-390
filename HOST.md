# ADDRESS HOST in ESA/390 0.82.7

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

[Private QUERY HOST, GUI and live disk commands](README-0.82.6.md)

[Private HOST transfers](HOST-GRANTS.md) covers GRANT and REVOKE for UPLOAD, DOWNLOAD, DIR and EXISTS, including BULKXFR examples.

[HOST administration](HOST-ADMIN.md) covers live CP and offline directory settings, defaults and scoped grants.

[0.82.4 command guide](README-0.82.4.md) · [DATEMIG wrapper](CMS/DATEMIG.EXEC)

A CMS REXX EXEC can exchange individual files with dedicated host directories.
HOST is an explicit command environment. It never invokes a shell. Administrative settings use the CP HOST commands.
Transfers run inside a CMS EXEC. The local operator
console retains the independent [trusted transfer commands](TRANSFER.md).

## First start with an existing VM

Stop the old release cleanly and keep a backup. Start 0.82.4 with the same
state directory. Under the CP directory lock, a successful open adds the
following top-level key to cp.edn only when it is absent.

```clojure
:host-transfer
{:enabled true
 :users #{"MAIN" "OPERATOR"}
 :upload-root "host-upload"
 :download-root "host-download"
 :allow-replace false}
```

This compatible addition preserves the configuration UUID, physical format
and existing disks. A prior version conflict still requires the normal
[migration procedure](MIGRATION.md). An existing policy, including a disabled
one, survives restart. To disable HOST, set :enabled to false while CP is
stopped. Removing the whole key restores defaults at the next start.

Both paths resolve relative to the selected VM state. Absolute paths are
also supported. The operator creates the directories and controls their OS
permissions. For the default policy, run these commands from the extracted
project on macOS or Linux, adjusting the state path as needed.

```sh
state="$HOME/vm-state"
mkdir -p "$state/host-upload" "$state/host-download"
cp -n CMS/*.PLI "$state/host-upload/"
```

Use dedicated directories owned by the operator. Keep their parent paths
stable, free of symlinks, and inaccessible to untrusted local writers.
Never stage hard links, credentials, device images or private files. Treat
every EXEC and PROFILE run as MAIN or OPERATOR as trusted code. All such
programs can read the shared inbox and export accessible CMS files. These
staging directories are separate from the shutdown archive.

## Try it on MAIN

[HOSTPLI EXEC](CMS/HOSTPLI.EXEC) is included in new lab installations. For
an existing A disk use the desktop UPLOAD button once to copy CMS/HOSTPLI.EXEC
as HOSTPLI EXEC A in TEXT mode. Then issue EXEC HOSTPLI. The EXEC imports
matching PL/I sources and skips existing members. It does not import JCL,
panels or other dependencies. A user must have a CMS disk and an EXEC to
run HOST. A privilege alone does not provision storage.

```rexx
/* REXX */
address HOST
'DIR *.PLI (STEM FILES.'
if rc <> 0 then exit rc
do i = 1 to files.0
  say files.i
end
'EXISTS PLPROC.PLI'
if rc <> 0 then exit rc
'UPLOAD PLPROC PLI A TEXT PLPROC.PLI'
if rc <> 0 & rc <> 4 then exit rc
'DOWNLOAD PLPROC PLI A TEXT saved.pli'
exit rc
```

## Command reference

| Command | Result |
| --- | --- |
| MIGRATE DATES mode CHECK | Count missing dates and check capacity on one writable CMS disk. |
| MIGRATE DATES mode APPLY | Fill missing dates with marked UTC estimates. MAIN or OPERATOR only. |
| DIR [pattern] (STEM name. | Sorted regular filenames, with count in name.0. Omit the pattern to list all eligible files. |
| EXISTS [UPLOAD or DOWNLOAD] filename | RC 0 if a regular file exists, 8 if absent. Defaults to the upload directory. |
| UPLOAD fn ft fm [format] [REPLACE] filename | Read host bytes into one CMS member. |
| DOWNLOAD fn ft fm [format] filename | Publish a new file from a CMS member. Existing host files are always protected. |

Use one-shot ADDRESS HOST 'DIR *.PLI' WITH OUTPUT STEM LIST. or read
CMDRESULT. after a plain DIR. Choose only one explicit stem per command.
Use * and ? in patterns. Matching follows the local filesystem. At most
three stars, 128 pattern characters and 4,096 results are accepted. Each
name is a direct child with at most 200 characters. Quote names containing
spaces with double quotes. Absolute filenames must refer directly to the
selected root. Hidden files, nested directories, traversal and symbolic
links are excluded. There is no shell expansion.

AUTO is the default. TEXT converts UTF-8 to CP037 on upload. TEXT273,
UTF8, UTF-8, ASCII, ASCII273, BINARY and DECK use the existing transfer
codecs. RAW is download-only. The upload limit is 4 MiB before encoding.
Disk capacity may be lower. REPLACE requires both administrator access
and :allow-replace true and applies only to uploads.

## Delegation

MAIN and OPERATOR named in the policy have all four commands by default.
Removing one from :users disables that account's default access. Other
accounts need explicit grants for each operation. A generic role or an entry
in :users alone is insufficient. From MAIN, for an existing DEV account,
issue the following commands as needed.

    CP MSG OPERATOR GRANT DEV HOST UPLOAD
    CP MSG OPERATOR QUERY RIGHTS DEV
    CP MSG OPERATOR REVOKE DEV HOST UPLOAD

The local operator can issue GRANT DEV HOST UPLOAD or REVOKE DEV HOST UPLOAD
directly. The grant belongs to the account, survives restart and is checked
on every command. There is no VIA route for it. To stage a DEV input file
the operator places it in host-upload/DEV (uppercase user ID). For example

    mkdir -p "$HOME/vm-state/host-upload/DEV"
    cp -n CMS/PLLOOP.PLI "$HOME/vm-state/host-upload/DEV/"

DEV runs the following inside a CMS EXEC.

```rexx
/* REXX */
address HOST 'UPLOAD PLLOOP PLI A TEXT PLLOOP.PLI'
exit rc
```

The target must be DEV's own writable minidisk. With UPLOAD alone the guest cannot name a
different owner, use a linked disk, replace an existing member, enumerate
or probe host files with DIR or EXISTS, or export data. Clear the private
inbox before reusing a user ID. Revoke stops subsequent requests.

## Return codes

| RC | Meaning |
| ---: | --- |
| 0 | Success |
| 4 | Target already exists |
| 8 | Source or configured directory missing |
| 12 | Permission, path, disk or policy restriction |
| 16 | Unknown operation or invalid arguments |
| 20 | Encoding or data format error |
| 24 | Other I/O failure |
| 28 | Insufficient capacity or transfer/list limit |

See the [integration tests](test/esa390/host_transfer_test.clj) for examples
of running REXX with live grants, custom directories and restart checks.

## Backfill CMS file timestamps (0.82.4)

This HOST command operates on guest CPFS metadata. No host paths are involved.
Back up the VM state with CP stopped before applying the change. Sign on as
MAIN or OPERATOR with HOST enabled. A HOST UPLOAD grant alone is insufficient.

    address HOST 'MIGRATE DATES A CHECK'
    address HOST 'MIGRATE DATES A APPLY'

Use one accessed writable CMS disk per command. CHECK counts affected files
and checks available capacity without writing. APPLY rescans under the CP
monitor and writes one new generation only if dates are missing. CHECK
and APPLY are separate operations. Each returns a summary line. RC 0
includes an empty migration. RC 12 indicates denied access, RC 16 invalid
syntax and RC 28 insufficient space. No wildcard is accepted.

An old file receives the UTC migration time for each unknown value.
A tilde marks each estimate in LISTFILES and FILELIST with (ALLDATES.
An estimated creation date can be later than a known update. A subsequent
save clears only the estimated update marker. Renames preserve both.
Existing dates, contents and file encoding are retained. The utility
does not change VM version stamps, MVS, VSE or physical disk formats.

For a ready-made wrapper, transfer [DATEMIG.EXEC](CMS/DATEMIG.EXEC)
to DATEMIG EXEC A using TEXT. EXEC DATEMIG A defaults to CHECK.
Use EXEC DATEMIG A APPLY to write and LISTFILES * * A (ALLDATES to inspect.

## Named directories in ADDRESS HOST

The first open of an older state adds empty :upload-dirs and :download-dirs maps to an existing policy. Existing keys including :enabled, :allow-replace, roots and the version stamp are preserved. Missing policies still receive the original defaults. No disk conversion, new grant or host directory creation is performed.

Use CP DEFINE HOST or the offline CLI as described in [HOST administration](HOST-ADMIN.md). The following example illustrates the persisted policy on macOS.

```clojure
:host-transfer
{:enabled true
 :users #{"MAIN" "OPERATOR"}
 :upload-root "host-upload"
 :download-root "host-download"
 :allow-replace false
 :upload-dirs {"SOURCES" {:path "/Volumes/INTENSO/ESA390-Transfer/sources"
                          :users #{"MAIN" "OPERATOR" "DEV"}}}
 :download-dirs {"BACKUP" {:path "exports/backup"
                           :users #{"MAIN" "OPERATOR"}}}}
```

Create the directories with appropriate host permissions before starting CP. Relative paths start at the VM state directory. Keep the two original roots available. Alias keys are uppercase strings, starting with a letter, then letters, digits, hyphens or underscores, up to 32 characters. DEFAULT is reserved. Commands ignore alias case. Root path rules, file limits and replacement rules above apply unchanged.

```rexx
/* REXX */
address HOST
'USE UPLOAD SOURCES'
if rc <> 0 then exit rc
'USE DOWNLOAD BACKUP'
if rc <> 0 then exit rc
'UPLOAD DEMO PLI A TEXT DEMO.PLI'
if rc <> 0 then exit rc
'DOWNLOAD DEMO PLI A TEXT DEMO.PLI'
if rc <> 0 then exit rc
'USE UPLOAD DEFAULT'
if rc <> 0 then exit rc
'USE DOWNLOAD DEFAULT'
exit rc
```

UPLOAD, DIR and EXISTS UPLOAD use the selected input. DOWNLOAD and EXISTS DOWNLOAD use the selected output. A failed USE leaves the previous selection active. Always check RC. RC 8 indicates a missing directory, 12 unknown or denied alias, 16 malformed syntax. Selections belong to one EXEC invocation, including its internal procedures. New administrative EXEC invocations use the configured alias defaults. USE DEFAULT explicitly selects the original root. See [HOSTUSE.EXEC](CMS/HOSTUSE.EXEC) for a batch example using simple CMS-compatible .PLI filenames. Copy it to A as text and run EXEC HOSTUSE.

Membership in an alias's :users is required for administrative access and delegated UPLOAD. MAIN and OPERATOR must also be enabled in the top-level policy. GRANT DEV HOST UPLOAD SOURCES supplies both the scoped grant and membership in SOURCES. For PRIVATE put the files for DEV inside SOURCES/DEV (the DEV subdirectory of the configured path). UPLOAD alone allows writing to an owned writable disk. DIR, DOWNLOAD and EXISTS require independent grants. Delegated REPLACE is prohibited. The legacy unscoped grant also permits the original inbox. A scoped grant alone requires USE for its alias. No free host path is accepted by USE.
