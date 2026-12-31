# ESA/390 0.83.1 installation

Use JDK 21. Extract ESA831-Full.zip to a new folder or overlay ESA831-Patch.zip
on a copy of the extracted ESA830-Full.zip beside project.clj. The old JAR may
remain unused. Keep VM state outside the project. Verify the release first.

    sh cli.sh RELEASE
    shasum -a 256 -c SHA256SUMS
    sh build.sh --offline

The application build is optional. It builds the emulator only. See the
[CMS rebuild](CMS-BUILD.md) for installing and building the compiler.
The [previous release](README-0.83.0.md) describes the guest boot examples.
No VM version migration from 0.83.0 is required.

[Release notes](RELEASE-0.83.1.md) · [All versions](RELEASES.md)
