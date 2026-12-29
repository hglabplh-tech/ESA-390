# ESA/390 0.82.7

Use ESA827-Full.zip in a new application folder or overlay ESA827-Patch.zip
on a copy of ESA826-Full.zip beside project.clj. Keep VM state outside
the application and retain an independent backup. The patch leaves the
unused older JAR in place. Stop the old runtime before starting the new one.

    sh cli.sh RELEASE
    java -jar ESA390-0.82.7.jar --state-dir "$HOME/vm-state"

Replace the example state path. No new configuration identifier or disk
format is required. Existing named folders remain private by default.
Select sharing only for aliases whose existing grants you have reviewed.

[Directory modes and examples](HOST-MODES.md) · [Regression](verification/ESA827.txt) · [History](RELEASES.md)
