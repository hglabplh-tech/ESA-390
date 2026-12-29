# Offline configuration administration | ESA/390 0.82.7

[HOST administration](HOST-ADMIN.md) covers live CP and offline directory settings, defaults and scoped grants.

[Offline disk backup, verification and restore](DISK-BACKUP.md)
See [ADDRESS HOST](HOST.md) for the separate, restricted CMS REXX interface added in 0.82.0.

## First start and later upgrades

If an existing, structurally valid cp.edn has no :configuration-version key,
0.81.5 adds the packaged identifier once under directory.lock. No migration
or prompt is needed. A second launch preserves that identifier. A present
but different value (including nil) stops launch before the operator console.
The graphical launcher shows a warning. A text launch prints the reason to
stderr and exits with status 12. The locked CP open also rechecks the ID.
The physical image format still has its own gate. See [VM versions](VM-VERSION.md).

The one-line release input is [native/vm-config.version](native/vm-config.version).
Both launchers read vm-config.version from the built JAR. Keep this value on
compatible releases. An edit in a checkout takes effect after a rebuild.
Never remove a saved key to bypass a required conversion.

## The administration command

Use JDK 21. Run ./vm-admin on macOS/Linux or vm-admin.cmd on Windows
from the project root. If necessary run chmod +x vm-admin. The launcher
prefers target/ESA390-0.82.7.jar to the prebuilt root JAR. The admin/
directory belongs beside the launcher. Its code is excluded from the VM JAR.
No migration runs from a guest, a VM login session or the startup code.

    ./vm-admin HELP
    ./vm-admin VERSION
    ./vm-admin NEW-ID
    ./vm-admin CONSOLE "/VM Lab"
    ./vm-admin FORMAT FBA TEST01 64 "/VM Lab/new.fba"
    ./vm-admin REGISTER "/VM Lab" AUX FBA "/VM Lab/new.fba"

CONSOLE opens the original trusted CP console with FORMAT and REGISTER.
FORMAT creates a new physical file. REGISTER opens CP briefly. These
commands are separate from declarative migrations. Exit the console and
shut down the VM before operating on metadata. Test on a stopped copy first.

## Operator workflow on a version conflict

Use the target release's CLI. Always check the source and destination IDs.

    ./vm-admin SKELETON EXPORT "/VM Lab" old.edn
    cp old.edn new.edn
    ./vm-admin VERSION

Edit new.edn. Set :configuration-version to the ID reported by VERSION.
For a teaching example add :block-size 512 to :templates → :fba → :fields.
Keep all other entries. This adds a metadata option for each FBA entry
that lacks it. Actual guest blocks and the physical driver remain unchanged.

    ./vm-admin SKELETON VALIDATE new.edn
    ./vm-admin SKELETON DIFF old.edn new.edn
    ./vm-admin MIGPLAN old.edn new.edn plan.edn
    ./vm-admin MIGRATE CHECK "/VM Lab" plan.edn
    ./vm-admin MIGRATE APPLY "/VM Lab" plan.edn
    ./vm-admin MIGRATE HISTORY "/VM Lab"

After success restart the VM normally. APPLY never boots CP. Exit status
8 means the CLI refused the operation or encountered an error. Read the
message first. Exports and plans must use new file names. Never save a
skeleton as cp.edn. Use trusted local files and protect the state directory.

## Editing the skeleton

The registry includes machine settings, users and roles, permissions,
CMS/MVS/VSE/CICS definitions, PF keys, disk owners and links, FBA, CKD,
ECKD, JCL, VSAM, and reader, punch and printer queues. Anonymized
:observed paths show every encountered type, including maps, lists, sets,
vectors, UUIDs, nil and mixed collections. The export suppresses instance
IDs and actual values. Credentials, notes, login screen contents and spool
records stay opaque. Review custom field names before sharing an export.

The :observed inventory is read-only. Edit :fields within a template.
A new concrete field becomes :default. Replacing a type placeholder with
a concrete value becomes :set for every matching record. Dummy tokens
never become live values. Do not remove template fields to delete data.
Leave them in place and use :operations for explicit structural changes.
An unchanged placeholder preserves the original value. A change to a
template only affects existing matching maps. Empty optional groups
remain absent. Custom templates may define a path and a selector for
additional maps. The registry cannot infer absent third-party fields.

## Plans

A plan contains :migration-version 1, :from-version, :to-version and a
vector of :operations. Use EDN only. Templates are expanded before the
explicit operations. Use a keyword :* to select map entries. A :where map
filters the parent record. Use :selector/assignment with :owned or :linked
for minidisks. An absolute destination vector must resolve to an existing
parent. For example, an explicit operation can be

    {:op :replace :path [:users :* :language] :old "D" :new "DE"
     :where {:system :cms}}

| Operation | Arguments and effect |
|---|---|
| :default | :value only if absent, including preservation of false and nil |
| :add | :value, rejects collision unless :if-missing true |
| :set | :value overwrites or inserts |
| :replace | :old and :new, replaces matching values only |
| :remove | Deletes an existing key |
| :rename, :move, :copy | :to sibling key or absolute path, no overwrite |
| :merge | :value map, shallow merge |
| :convert | :type string, keyword, integer, boolean, vector, list or set as a keyword |
| :assert, :validate | :value, :type or :one-of precondition |
| :preserve | No change |

Protected values, physical paths, volume sizes, image stamps and disk
extents cannot be rewritten by a configuration plan. Operation targets
are map entries. Collections are preserved as values or converted explicitly.
The validator checks references, bounds, disk sharing, overlapping extents,
queue consistency, code page and basic account structure. Review application
semantics separately. An unknown device kind needs driver support.

A directory of reviewed .edn plans can replace plan.edn in CHECK or APPLY.
The default directory is admin/plans. The engine follows exactly one
successor per source ID until it reaches the JAR ID. Cycles, gaps and
ambiguous successors fail. Intermediate configurations are checked in
memory. Only the final cp.edn is published. If the ID already matches,
APPLY reports :current and makes no backup. The example under admin/examples
uses synthetic IDs and is never applied automatically.

## Backup and rollback

CHECK and APPLY run the same transformation while holding directory.lock.
CHECK does not write configuration or backup files. APPLY creates and
verifies migration/backup/UUID.zip before a forced atomic replacement of
cp.edn. Each ZIP holds cp.edn, state.edn, plans.edn and manifest.edn.
The manifest stores SHA-256 checksums, target digest and operation counts.
The history is in migration/history.edn. No physical image is included.
The ZIP contains sensitive configuration and is unencrypted. Keep it private.
Checksums detect accidental corruption. Only restore trusted local backups.

    ./vm-admin MIGRATE ROLLBACK "/VM Lab" "/VM Lab/migration/backup/UUID.zip"

Rollback requires a matching directory and exact post-migration cp.edn.
Any intervening CP change blocks restoration. It backs up the current
configuration and restores the original cp.edn bytes. The checkpoint
state.edn was never changed by APPLY and is not rewound. A restored older
configuration needs its matching older JAR. Atomicity applies to cp.edn.
After a power loss between publication and history update consult the
verified backup manifest. Preserve a separate offline copy of the whole VM.

## Release engineering

Generate a new ID with NEW-ID only when an incompatible change is planned.
Commit that one line in native/vm-config.version and include the reviewed
plan under admin/plans. Rebuild with sh build.sh --offline or java Build.java
--offline. Run sh tools/test-release.sh and the independent tests below.
On Windows replace the classpath separator with a semicolon.

    java -cp "admin:target/ESA390-0.82.7.jar" clojure.main -m esa390.admin.tests

The previous executable fallback is reserved for physical image transitions.
See [VM versions](VM-VERSION.md). It is never executed by a data plan.
