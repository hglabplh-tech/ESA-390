# ESA/390 0.83.5 cumulative release

This package includes [0.83.4](README-0.83.4.md) plus function pointers, callback tables, separate CMS units, external declarations and CLINK. The [Scheme 48 report](SCHEME48-835.md) describes the source and execution tests. The complete Scheme 48 interpreter still requires a runtime port.

## Install on a Mac

Use JDK 21. Extract ESA835-Full.zip into an empty directory or overlay ESA835-Patch.zip at the project root of a clean **copy** of ESA833-Full.zip. Keep runtime/cpp and runtime/http beside the application JAR. Keep the existing VM state and disk files outside that directory. The patch can leave the old 0.83.3 JAR unused. No VM configuration or disk format change is required.

    shasum -a 256 -c SHA256SUMS
    sh cli.sh RELEASE
    java -jar ESA390-0.83.5.jar --state-dir "$STATE"

Set STATE to your existing VM state directory containing cp.edn. Do not start a second VM against a state that is already running. A source rebuild is optional.

    sh build.sh --offline

## Learn and test

- [Compiler and linking manual](C90-835.md)
- [Verification report](verification/ESA835.txt)
- [Previous list and panel release](README-0.83.3.md)

The CMS examples are plain text. On existing disks upload only the members you need after checking for conflicts. The tests use isolated temporary disks. They never require a production state.

[Release notes](RELEASE-0.83.5.md) · [All versions](RELEASES.md)
