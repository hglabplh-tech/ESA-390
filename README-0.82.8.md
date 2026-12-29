# ESA/390 0.82.8

Extract ESA828-Full.zip into an empty application folder or overlay ESA828-Patch.zip
on a copy of ESA827-Full.zip beside project.clj. The old JAR can remain unused.
Keep VM state outside this folder and back it up separately. Stop the old runtime
before opening the same state. Substitute your own state path.

    sh cli.sh RELEASE
    java -jar ESA390-0.82.8.jar --state-dir "$HOME/vm-state"

No new disk format or configuration version is required. The macro processor
changes are described in [MACRO-828.md](MACRO-828.md). Review unresolved
OS macros before using historical assemblies. [Regression](verification/ESA828.txt)
