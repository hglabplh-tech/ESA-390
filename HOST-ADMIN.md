# HOST directory administration for ESA/390 0.82.9

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

[Private QUERY HOST, GUI and live disk commands](README-0.82.6.md)

[Private HOST transfers](HOST-GRANTS.md) covers GRANT and REVOKE for UPLOAD, DOWNLOAD, DIR and EXISTS, including BULKXFR examples.

These are ESA/390 teaching-system extensions. They configure the REXX
ADDRESS HOST environment. The desktop file chooser and operator-side
transfer commands are independent.

## Install

Use the complete release or apply the patch to an extracted copy of
ESA828-Full.zip. The extension includes a new JAR and new admin
sources. Stop the previous VM and launch the updated JAR once. No disk
format conversion or installation-time configuration edit is needed.
Keep the JAR, scripts and admin tree together. When upgrading an existing
source checkout, rebuild with `sh build.sh --offline` if an old target
JAR is present. The admin launcher prefers target over the root JAR.

Once installed, CP commands take effect on the running VM and persist
in cp.edn. Do not edit that file while CP owns it.

## Example on macOS

Create real directories with permissions for the JVM account. Use a
dedicated location without symbolic links. The uppercase HGLABPLH
subdirectory is the private inbox for that guest.

```sh
umask 077
mkdir -p "/Volumes/INTENSO/ESA390/upload/HGLABPLH"
mkdir -p "/Volumes/INTENSO/ESA390/download"
```

Sign in as MAIN with its normal OPERATOR delegation or as the protected
OPERATOR account. Run each line separately and check the response.

```text
CP QUERY HOST
CP DEFINE HOST UPLOAD SOURCES /Volumes/INTENSO/ESA390/upload
CP DEFINE HOST DOWNLOAD BACKUP /Volumes/INTENSO/ESA390/download
CP SET HOST UPLOAD DEFAULT SOURCES
CP SET HOST DOWNLOAD DEFAULT BACKUP
CP GRANT HGLABPLH HOST UPLOAD SOURCES
CP QUERY HOST UPLOAD
CP QUERY HOST DOWNLOAD
CP QUERY RIGHTS HGLABPLH
```

The star marks the active administrative default. Directory names are
case-sensitive where the host filesystem is case-sensitive. If Caps Lock
is active, check the path spelling. Enclose spaces in double quotes, for
example `CP DEFINE HOST UPLOAD DEVIN "Local Sources"`. A relative path
starts at the active VM state directory, which you can see with QUERY STATE.
The directory must already exist. A path cannot be the VM state directory
or a parent of it.

## Command syntax

| CP command | Effect |
|---|---|
| DEFINE HOST UPLOAD alias path | Register an existing source directory. |
| DEFINE HOST DOWNLOAD alias path | Register an existing export directory. |
| SET HOST UPLOAD DEFAULT alias | Select the default source for administrative transfers. |
| SET HOST DOWNLOAD DEFAULT alias | Select the default export directory. |
| QUERY HOST | Show enabled status, configured users, both roots, aliases and defaults. |
| QUERY HOST UPLOAD | Show the input configuration only. |
| QUERY HOST DOWNLOAD | Show the output configuration only. |
| GRANT userid HOST UPLOAD alias | Permit explicit selection of this one inbox. |
| REVOKE userid HOST UPLOAD alias | Remove the alias grant and membership. |
| GRANT userid HOST UPLOAD | Retain legacy access to the original inbox and any authorized alias memberships. |
| REVOKE userid HOST UPLOAD | Clear all HOST upload grants and memberships for the user. |
| DELETE HOST UPLOAD alias | Remove the mapping and its associated scoped grants. |
| DELETE HOST DOWNLOAD alias | Remove the export mapping. |

Use the CP prefix to avoid CMS command-name collisions. The protected
MAIN and OPERATOR accounts administer HOST. A generic OPERATOR role on
a different account does not confer this authority. The transfer policy
must also be enabled and list the administrator to perform transfers.
A new alias allows MAIN and OPERATOR subject to that policy. No HOST
administration command changes the enabled or replacement settings.

Aliases are uppercase strings of one to 32 characters, starting with a
letter and followed by letters, digits, hyphens or underscores. DEFAULT
is reserved for the original root. DEFINE can correct a path or mode while retaining existing grants. An unchanged definition is refused.
An active default cannot be deleted. To return to the original roots and
retire the example mappings, run the following.

```text
CP REVOKE HGLABPLH HOST UPLOAD SOURCES
CP SET HOST UPLOAD DEFAULT DEFAULT
CP SET HOST DOWNLOAD DEFAULT DEFAULT
CP DELETE HOST UPLOAD SOURCES
CP DELETE HOST DOWNLOAD BACKUP
```

DELETE removes only configuration. Existing directories and files remain.
REVOKE ALL and DROP USER also remove stale alias memberships. Recreating
an alias or account cannot recover a removed scoped grant.

## Offline CLI

Use this route only after clean shutdown. The OS account must have write
access to the state and is trusted as the offline administrator. The CLI
takes the CP directory lock and rejects an active VM. Pass the same
command after HOST and the state directory, omitting the CP prefix.
Change the state path below to the one shown by QUERY STATE. Use either
the live example or the offline example. Running both will encounter
duplicate names.

```sh
state="$HOME/vm-state"
sh cli.sh HOST "$state" QUERY HOST
sh cli.sh HOST "$state" DEFINE HOST UPLOAD SOURCES "/Volumes/INTENSO/ESA390/upload"
sh cli.sh HOST "$state" DEFINE HOST DOWNLOAD BACKUP "/Volumes/INTENSO/ESA390/download"
sh cli.sh HOST "$state" SET HOST UPLOAD DEFAULT SOURCES
sh cli.sh HOST "$state" SET HOST DOWNLOAD DEFAULT BACKUP
sh cli.sh HOST "$state" GRANT HGLABPLH HOST UPLOAD SOURCES
sh cli.sh HOST "$state" QUERY HOST UPLOAD
sh cli.sh HOST "$state" QUERY HOST DOWNLOAD
```

Offline removal uses the same safeguards.

```sh
sh cli.sh HOST "$state" REVOKE HGLABPLH HOST UPLOAD SOURCES
sh cli.sh HOST "$state" SET HOST UPLOAD DEFAULT DEFAULT
sh cli.sh HOST "$state" SET HOST DOWNLOAD DEFAULT DEFAULT
sh cli.sh HOST "$state" DELETE HOST UPLOAD SOURCES
sh cli.sh HOST "$state" DELETE HOST DOWNLOAD BACKUP
```

On Windows use vm-admin.cmd in place of sh cli.sh. The offline CLI
returns zero on success or 8 on failure. Start a newly created state once
before offline configuration so that the HOST policy exists.

## Using the aliases in REXX

MAIN and OPERATOR use the selected administrative defaults unless an EXEC
chooses another alias. USE affects only that invocation. USE UPLOAD DEFAULT
and USE DOWNLOAD DEFAULT explicitly select the original roots. A failed
USE leaves the previous selection active. Always stop on a failed switch.

Place an input file named DEMO.EXEC in the administrator's upload folder.
The [bulk transfer EXEC](examples/host/BULKXFR.EXEC) also follows the new
administrative defaults. Transfer it as BULKXFR EXEC A in TEXT mode.
For example, `BULKXFR DOWN * EXEC B TEXT` exports EXEC members on B.
Existing destinations are skipped by the script. File transfers do not
replace a [physical backup](DISK-BACKUP.md).

For HGLABPLH, stage DEMO.EXEC under upload/HGLABPLH. The following
example assumes an owned writable B disk. Check that the alias exists
and the account has the scoped grant before executing.

```rexx
/* REXX */
address HOST
'USE UPLOAD SOURCES'
if rc <> 0 then exit rc
'UPLOAD DEMO EXEC B TEXT DEMO.EXEC'
exit rc
```

A scoped UPLOAD grant requires explicit USE. It does not open the default inbox,
another alias, a linked disk, DIR, EXISTS, DOWNLOAD or REPLACE. For BULKXFR,
grant DIR and UPLOAD for input or DOWNLOAD for export. Pass the alias after the format.
A separate legacy unscoped grant remains effective until revoked.
Guest transfer RC 4 means an existing destination, 8 means a missing
file or directory, 12 means access denied or an unknown alias, and 16
means malformed syntax.

## Persistence and backup

The original :upload-root and :download-root strings stay intact.
:upload-dirs and :download-dirs contain alias maps with :path and :users.
Optional :upload-default and :download-default hold selected aliases.
A scoped rule is stored in the user's :grants. An explicit selection
and the actual transfer both check current permissions. Configuration
updates use the existing atomic state writer. Backups preserve the policy
and grants, while external transfer files stay on the host. Review absolute
paths before starting a clone.

See [HOST transfers](HOST.md), [command guide](COMMANDS.md) and
[project overview](README.md).

## Repeating the integration check

Run this from the extracted project directory on macOS or Linux with
JDK 21. The test creates a temporary lab, changes the policy while
logged in, and verifies that a prior selection loses access immediately
after revocation. It also assembles the bulk EXEC, removes its two
temporary source members, runs the TEXT program and compares content
after repeat uploads and downloads. It never uses the operator's state.

```sh
java -cp 'ESA390-0.82.9.jar:test:CICS/test' clojure.main verification/host-scenario.clj
java -cp 'admin:ESA390-0.82.9.jar' clojure.main -m esa390.admin.tests
HEADLESS=false sh tools/test-release.sh
```

The graphical tests need an unlocked graphical desktop. They control
keyboard focus and use synthetic files. Close other interactive programs
before running Robot. Check the report for the exact JAR hash and results.
