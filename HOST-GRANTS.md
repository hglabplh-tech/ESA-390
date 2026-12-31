# Private HOST transfers on ESA/390 0.82.7

[0.83.8 Scheme 48 trust](SCHEME48-TRUST.md) covers GRANT userid HOST SCHEME48, REVOKE userid HOST SCHEME48 and QUERY HOST SCHEME48 userid. These use host interpreter privileges independently of transfer grants.

[PRIVATE and SHARED directories](HOST-MODES.md) — DEFINE corrects existing paths and modes. SET changes the mode alone. Examples without a mode assume PRIVATE for new aliases.

[Private QUERY HOST, GUI and live disk commands](README-0.82.6.md)

Use the updated JAR, offline admin tree and [BULKXFR.EXEC](examples/host/BULKXFR.EXEC)
together. Install in a new application folder. Start the new JAR once
with the intended VM state. No disk conversion or new default grant is
performed. Subsequent CP grants and revocations apply immediately.

## Set up HGLABPLH

Choose dedicated host folders. In this example the state is under
$HOME/vm-state. Replace it with the path shown by QUERY STATE. Run on
the Mac as the account that runs the JVM.

```sh
state="$HOME/vm-state"
umask 077
mkdir -p "$state/Incoming/HGLABPLH" "$state/Outgoing/HGLABPLH"
```

As MAIN or OPERATOR, define the parent folders once. If SOURCES and
BACKUP already exist, check CP QUERY HOST and use the actual paths.
Do not append the user ID to the definition. The VM adds it for guests.

```text
CP DEFINE HOST UPLOAD SOURCES Incoming
CP DEFINE HOST DOWNLOAD BACKUP Outgoing
CP GRANT HGLABPLH HOST UPLOAD SOURCES
CP GRANT HGLABPLH HOST DIR SOURCES
CP GRANT HGLABPLH HOST DOWNLOAD BACKUP
CP GRANT HGLABPLH HOST EXISTS UPLOAD SOURCES
CP GRANT HGLABPLH HOST EXISTS DOWNLOAD BACKUP
CP QUERY RIGHTS HGLABPLH
```

These settings leave the administrative defaults untouched. Inspect
QUERY RIGHTS for older grants. Grants are additive. If you need to
remove older grants, review the revocation examples below before
granting the desired access. No account is automatically authorized.

## Run the bulk EXEC

Transfer examples/host/BULKXFR.EXEC as TEXT to an owned, writable CMS
disk. Check for an older BULKXFR EXEC on A first. Preserve it and avoid
an earlier copy in the CMS search order. Updating the JAR does not
replace a guest's EXEC. Stage input files such as DEMO.EXEC in
Incoming/HGLABPLH on the host.

```text
EXEC BULKXFR UP * EXEC B TEXT SOURCES
EXEC BULKXFR DOWN * EXEC B TEXT BACKUP
EXEC BULKXFR DOWN * * B AUTO BACKUP
```

The format is `BULKXFR UP|DOWN fn ft fm [format [alias]]`.
Specify a format such as AUTO when using an alias. An explicit alias
selects a directory only for that EXEC. A failed USE stops the script.
A download uses LISTFILE on the specified CMS disk and creates FN.FT in
Outgoing/HGLABPLH. UP requires DIR and UPLOAD. DOWN requires DOWNLOAD.
Neither direction requires EXISTS. Existing destinations are skipped
with per-file RC 4. Check the summary for skipped or failed files.
This is a file transfer, not a physical disk backup.

## Permissions

| CP syntax after GRANT userid HOST | Capability |
|---|---|
| UPLOAD alias | Import a file from the private upload folder to an owned writable disk. |
| DIR alias | List regular files in the private upload folder. |
| DOWNLOAD alias | Export an owned disk member to a new file in the private download folder. |
| EXISTS UPLOAD alias | Test a filename in the private upload folder. |
| EXISTS DOWNLOAD alias | Test a filename in the private download folder. |
| EXISTS alias | Infer the side only for a unique named alias. |

An omitted alias on GRANT targets the original private default directory,
not the administrative default alias. Bare EXISTS targets the upload side.
Use EXISTS DOWNLOAD DEFAULT for the original private download directory.
The legacy unscoped UPLOAD grant also works with pre-existing upload
memberships. Named grants require USE. A new DIR or EXISTS grant cannot
expand an existing UPLOAD grant. QUERY HOST shows configured aliases and
membership. Use QUERY RIGHTS userid to inspect operation-specific grants.

For non-administrators the selected folder is always root/USERID.
The JVM account must be able to access it. Use dedicated, non-linked
folders, never stage hard links, and empty private folders before reusing a
user ID. Parent and sibling files cannot be selected through a guest path.
Delegation cannot enable REPLACE, linked disks, MIGRATE DATES or policy
administration. Normal CMS read permissions still govern CMS LISTFILE.
The HOST service checks disk ownership for each transfer.

## REXX existence check

```rexx
/* REXX */
address HOST
'USE UPLOAD SOURCES'
if rc <> 0 then exit rc
'EXISTS UPLOAD DEMO.EXEC'
say 'Input RC' rc
'USE DOWNLOAD BACKUP'
if rc <> 0 then exit rc
'EXISTS DOWNLOAD DEMO.EXEC'
say 'Output RC' rc
exit rc
```

RC 0 means present, 8 means missing, 12 means access denied or unsafe
path and 16 means malformed operands. A USE may succeed with only
one authorized operation. Each subsequent command checks its own grant.

## Revoke or remove a mapping

```text
CP REVOKE HGLABPLH HOST DIR SOURCES
CP REVOKE HGLABPLH HOST UPLOAD SOURCES
CP REVOKE HGLABPLH HOST DOWNLOAD BACKUP
CP REVOKE HGLABPLH HOST EXISTS UPLOAD SOURCES
CP REVOKE HGLABPLH HOST EXISTS DOWNLOAD BACKUP
```

REVOKE without an alias removes all grants for that operation.
REVOKE userid HOST EXISTS removes both directions. Use DEFAULT to
target a default grant only. Deleting a mapping clears its scoped
grants without deleting files. Recreating it does not restore access.

## Offline alternative

Stop CP before using the CLI. Use the same state and parent folders.
The example assumes that the two aliases are already defined. All
DEFINE, QUERY, SET, DELETE and REVOKE commands follow the same convention.

```sh
sh cli.sh HOST "$state" GRANT HGLABPLH HOST UPLOAD SOURCES
sh cli.sh HOST "$state" GRANT HGLABPLH HOST DIR SOURCES
sh cli.sh HOST "$state" GRANT HGLABPLH HOST DOWNLOAD BACKUP
sh cli.sh HOST "$state" GRANT HGLABPLH HOST EXISTS UPLOAD SOURCES
sh cli.sh HOST "$state" GRANT HGLABPLH HOST EXISTS DOWNLOAD BACKUP
```

See [administration](HOST-ADMIN.md), [HOST](HOST.md) and [disk backup](DISK-BACKUP.md).

## If you already use the original host-upload and host-download roots

The following alternative grants use the original private roots. Skip
this section if HGLABPLH should have access only to named aliases.
Create host-upload/HGLABPLH and host-download/HGLABPLH under the state
directory first, unless your root paths are customized.

```text
CP GRANT HGLABPLH HOST UPLOAD DEFAULT
CP GRANT HGLABPLH HOST DIR DEFAULT
CP GRANT HGLABPLH HOST DOWNLOAD DEFAULT
CP GRANT HGLABPLH HOST EXISTS UPLOAD DEFAULT
CP GRANT HGLABPLH HOST EXISTS DOWNLOAD DEFAULT
```

With those grants the existing five-argument calls use the private
original roots.

```text
EXEC BULKXFR UP * EXEC B TEXT
EXEC BULKXFR DOWN * EXEC B TEXT
```

## Verification

Run `sh verification/granted-bulk.sh` from the extracted project with
JDK 21. It creates a temporary lab and account, applies the named grants
in separate offline processes, opens CMS, runs both directions and checks
the bytes. It does not use your active VM. See the [HOST regression
tests](test/esa390/host_transfer_test.clj) for denial and revocation tests.
