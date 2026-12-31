# ESA/390 0.83.3

Extract the Full ZIP into a fresh directory or overlay the Patch ZIP at the root of a clean copy of ESA832-Full.zip. Keep your VM state separate. Use JDK 21. Keep runtime/http beside the application JAR. No disk conversion or new version stamp is required. The old 0.83.2 JAR may remain unused after an overlay.

    shasum -a 256 -c SHA256SUMS
    sh cli.sh RELEASE
    sh build.sh --offline

The build is optional. The supplied JAR is ready. Upload only the desired CMS examples as text after checking for name conflicts. Existing minidisks are not updated automatically.

- [Prefix reference](PREFIX-833.md)
- [Complete panel handbook](ESA833-3270-Handbook.md)
- [Scheme 48 port assessment](SCHEME48-833.md)
- [Verification](verification/ESA833.txt)

[Release notes](RELEASE-0.83.3.md) · [All versions](RELEASES.md)
