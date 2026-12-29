# ESA/390 0.82.9 installation

Use ESA829-Full.zip in a new application directory. Alternatively extract
ESA829-Patch.zip over a copy of the ESA828-Full.zip application beside
project.clj. The old JAR may remain unused. Keep VM state outside the project.
Back it up independently and stop the old runtime before opening the same state.

    sh cli.sh RELEASE
    java -jar ESA390-0.82.9.jar --state-dir "$HOME/ESA-Extended"

Replace the example path. No new disk format or state version is required.
Previously assembled decks keep their existing bytes. Reassemble programs
that use the new macros.

[OS services and ALGOL F](OS-829.md) · [Regression](verification/ESA829.txt) · [Release history](RELEASES.md)
