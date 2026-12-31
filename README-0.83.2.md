# ESA/390 0.83.2

Extract ESA832-Full.zip into an empty directory or overlay ESA832-Patch.zip on
a copy of ESA831-Full.zip beside project.clj. Leave the VM state outside the
project. Use JDK 21. Keep runtime/http beside the application JAR. The new
transport providers are separate files and the offline build needs them.

    shasum -a 256 -c SHA256SUMS
    sh cli.sh RELEASE
    sh build.sh --offline

The last step is optional. No VM version migration from 0.83.1 is needed.
The patch may leave the unused 0.83.1 JAR. Use ESA390-0.83.2.jar.

## Guest installation

Read the [CMS build procedure](CMS-BUILD.md) before updating any disk.
On a stopped, backed-up 0.83.1 system with the original 0.83.1 source
installation, use the following command from the project root.

    sh install-compiler.sh --upgrade-831 "$STATE"

The installer permits only the five matching old member hashes recorded in
guest/upgrade831.edn to be replaced on the new disk. It preserves the
original volume and a copy of cp.edn. An edited member with conflicting data
blocks installation. Existing generated modules and intermediate decks are
separate. Check all targets before rebuilding. NEW stops at existing targets.

For a fresh state with MAIN 193 already configured, omit --upgrade-831.
Do not install both the prebuilt and source distributions on the same disk.
The [runtime guide](ALGOL-832.md) explains the new build and its limits.
The [HTTP guide](HTTP.md) describes the optional outbound client.

[Release notes](RELEASE-0.83.2.md) · [All versions](RELEASES.md)
