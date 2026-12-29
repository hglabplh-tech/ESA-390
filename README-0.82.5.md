# ESA/390 0.82.5 upgrade

Extract ESA825-Full.zip in a new application directory. Alternatively,
copy the ESA824-HOST-Admin-Full.zip installation to a fresh directory
and unpack ESA825-Patch.zip there beside project.clj. The patch leaves
the older JAR unused. Keep VM state and disk images outside the application.
Back up the stopped system before upgrading. No new disk format or
configuration identifier is required for this step.

Run `sh cli.sh RELEASE` and expect 0.82.5. Check the [regression report](verification/HOST-GRANTS.txt).
Start with Java 21 and your existing state path.

```sh
java -jar ESA390-0.82.5.jar --state-dir "$HOME/vm-state"
```

Review [private transfers](HOST-GRANTS.md) before granting rights.
Update the guest copy of BULKXFR after preserving local edits.
See [batch and GUI](CLI.md) and [release history](RELEASES.md).
