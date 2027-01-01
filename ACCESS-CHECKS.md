# Access lab verification

Tested binary SHA-256 `0a8b20b6a98909c90707e6cc20d3e96d4e1329baa2255e31836ec04d710a5c06`

* Clean Java 21 build and local examples passed.
* 56 test namespaces, 268 tests, 10996 assertions, 0 failures and 0 errors. Every namespace ran once across three JVMs with independent virtual displays.
* Separate CLI, FILELIST, five-window Robot and repeated login checks passed.
* SQL transaction matrix, 15 guest and language combinations with independent reads on disposable MariaDB. CICS and batch integration passed.
* Compiler, tape and Scheme 48 host integration passed. Scheme 48 host runtime is a separate prerequisite.
* The standalone teaching channel source was tested from the support classpath. The build does not AOT-compile that module.

## Test environment notes

An initial CMS/MVS resource name collision was fixed by placing the TSO member in MVS/TSO. The ECKD channel now queries CP assignments. Two development runs were invalidated when their JAR was replaced during execution. Final results use a separate fixed binary. A preliminary FILELIST teardown emitted a socket diagnostic. See the included final graphical log for the repeat run. Tests used scratch systems on Linux, not production disks or physical mainframe hardware.

See ACCESS-LAB.md for compatibility limits and reproduction instructions.
