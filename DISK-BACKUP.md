# Offline backup and restore for ESA/390 0.82.7

Use JDK 21 and the admin files supplied with this release. These commands
run outside the VM. They require no disk format change. Before shutting
down, use QUERY STATE to identify the actual state directory. Finish jobs,
save edits, shut down cleanly and close the VM. Stop other writers to any
shared external disks. Run the following in the application folder.

## macOS and Linux

Replace the example state path with the directory shown by QUERY STATE.
Keep the backup on a separate physical device when possible.

```sh
(
  set -eu
  umask 077
  state="$HOME/vm-state"
  mkdir -p "$HOME/ESA390-Backups"
  backup="$HOME/ESA390-Backups/VM-$(date +%Y%m%d-%H%M%S).zip"
  sh cli.sh BACKUP "$state" "$backup"
  sh cli.sh VERIFY "$backup"
  printf 'Saved %s\n' "$backup"
)
```

For a recovery drill, use the actual saved archive name below.
The parent directory must exist. The destination itself must be new.

```sh
(
  set -eu
  archive="$HOME/ESA390-Backups/VM-20261229-120000.zip"
  copy="$HOME/ESA390-Restored-$(date +%Y%m%d-%H%M%S)"
  sh cli.sh RESTORE "$archive" "$copy"
  printf 'Restored state %s\n' "$copy"
)
```

Review startup EXECs, absolute HOST transfer folders and external services
before starting the copy. A cloned configuration retains these settings.
Use the actual printed path in the next command.

```sh
java -jar ESA390-0.82.8.jar --state-dir "$HOME/ESA390-Restored-20261229-121500"
```

Confirm QUERY STATE before POWER ON and IPL 249. Keep the original until
you have checked access, FILELIST and representative files on each disk.
Use RESTORE instead of unzipping manually. The archived cp.edn retains the
original paths. Manual extraction can reconnect the original external disks.

## Windows

Run these commands separately and check the return code after each.

```bat
vm-admin.cmd BACKUP "C:\VM State" "D:\Backups\vm-001.zip"
vm-admin.cmd VERIFY "D:\Backups\vm-001.zip"
vm-admin.cmd RESTORE "D:\Backups\vm-001.zip" "C:\VM Restored"
```

## Command reference

| Command | Operation |
|---|---|
| BACKUP state-directory new.zip | Hold the CP directory lock. Require a stopped state. Write outside the VM directory. Verify the archive before publication. |
| VERIFY archive.zip | Check the manifest, entries, sizes, SHA-256 digests, volume registry and disk assignments without starting CP. |
| RESTORE archive.zip new-directory | Verify first, stage files, reread them, relocate disk references, then publish the new directory. |

Each command reports the generation time, volume count, file count and
uncompressed bytes. RC 0 indicates success. RC 8 indicates refusal or
failure. Neither existing archives nor existing directories are replaced.
The old automatic shutdown.zip and configuration migration ZIPs have
different formats. These commands accept archives created by BACKUP only.

## Coverage and limits

* Every registered volume is copied once by path regardless of filename
  extension or device kind. This includes external FBA, CKD, ECKD, VSE
  and MVS disks. Shared minidisks keep their assignments. An external
  volume becomes external-ID.dasd inside the new state. Private MVS TSO
  images beside the original volume follow the new filename.
* The backup includes cp.edn, state.edn and local IPL, 3390, CICS, VSAM,
  OS, MVS, VSE, HET and AWS images, queue exports and system logs when
  present. It excludes unregistered FBA files, external tapes, host
  transfer directories, previous backup generations, the program JAR,
  open sessions, CPU registers and unsaved buffers.
* Missing registered files, symbolic links at disk entries and ambiguous
  archive names stop the operation. Source metadata must describe the
  selected directory. Each EDN metadata entry is limited to 64 MiB.
* Use a trusted archive and restrict access. Checksums detect accidental
  damage. They do not authenticate the author or encrypt credentials.
  Keep space for the uncompressed restore, including system.3390 if present.
  A cold backup preserves existing damage. It cannot recover files that
  were already deleted before that generation.
* Preserve a matching program release. No migration runs during restore.
  See [state management](STATE.md) and [offline migration](MIGRATION.md).

## Offline regression

```sh
java -cp 'admin:ESA390-0.82.8.jar' clojure.main -m esa390.admin.tests
```

See [README](README.md) for the application overview.
