# ESA/390 0.83.7 — CMS linking and Scheme 48 integration

Includes [0.83.6](README-0.83.6.md). Start with a new directory for the Full ZIP or a clean copy of 0.83.5 for the cumulative patch. The patch can leave the older JAR unused. Keep VM state and disk files outside that directory. Do not start a second VM on a live state.

    shasum -a 256 -c SHA256SUMS
    sh cli.sh RELEASE
    java -jar ESA390-0.83.7.jar --state-dir "$STATE"

Use your actual state path for STATE. No state schema or disk format change is part of this release. The test scripts create temporary states. They do not update a user's minidisk. The root JAR is ready to run. To rebuild use sh build.sh --offline with JDK 21.

## What to try

1. Read the [C90 and ABI guide](C90-837.md). Run sh verification/c837.sh.
2. Follow the [Scheme 48 procedure](SCHEME48-837.md). Source checks and CMS builds are separate from the Linux bootstrap reference.
3. Review the [test report](verification/ESA837.txt). The experimental port has unresolved OS dependencies. A successful CORE command only confirms compilation of selected objects.

The existing checked runtime uses SVC 254. Link input may include actual guest assembler routines using the fullword convention. This is a limited ABI. It does not provide a complete native C compiler or an IBM object-deck binder.

## Cumulative installation

Use [INSTALL-837.md](INSTALL-837.md) for a fresh VM or an existing offline state copy. See the [baseline inventory](verification/BASELINE837.txt), [compiler handbook](C90-HANDBOOK.md), [Scheme workshop](SCHEME48-DEVELOPMENT.md) and [porting diagnostics](SCHEME48-PORT.md).

The final build protects startup reads of LASTING GLOBALV with the existing CP monitor. Concurrent ACCESS operations can otherwise attempt a second lock on the same backing volume. PROFILE execution stays outside this critical section. No disk format change is involved. The graphical tests now select the named CLI window and include three repeated concurrent MAIN and OPERATOR login checks.

[Release notes](RELEASE-0.83.7.md) · [All versions](RELEASES.md)
