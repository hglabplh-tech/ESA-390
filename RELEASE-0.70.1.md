# ESA390 0.70.1 — Java build and distribution hotfix

The reported 0.70.0 javac errors concern TcpConnection and F77Format.
Both Java files are present in the original inspected 0.70.0 ZIP; the exact
cause on the reporting machine is unconfirmed. This release guards against
incomplete extraction, incomplete source selection and stale Java packaging.

- Recursively discover all Java sources and compile them in a single javac call.
- Fail early with the exact path if a required TCP/FORTRAN source is absent.
- Stage compiled Java classes separately and check the required class files.
- Package the complete staged Java tree; standalone stage 2 builds Java first.
- Preserve the previous release functionality and bundled offline runtime.

See [BUILD.md](BUILD.md) for clean rebuild and checksum instructions.
