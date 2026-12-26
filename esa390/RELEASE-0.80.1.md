# ESA/390 0.80.1 · Installation and language reference

The complete archive includes sources, the executable JAR and an offline
[API reference](api/index.html). Extract to a new directory. Keep an existing
VM state separate until you have a backup. From the extracted esa390 directory
on macOS, verify the files before running the console.

```sh
shasum -a 256 -c SHA256SUMS
./start.sh --text --state-dir "$HOME/esa390-0801-test"
```

For source upgrades start with 0.76.0 on a clean branch. Apply the five
mbox files with git am in ascending order, then run the offline build.
Patches exclude generated archives, checksums and HTML.

```sh
sh build.sh --offline
java -cp 'runtime/clojure.jar:tools' clojure.main -m documentation
```

See [build details](DOCUMENTATION.md). The documentation generator checks
docstrings on top-level defn, defn-, defmacro and deftest forms in its source
roots and runs Javadoc with private members, full doclint and warnings as errors.

## Guest entry points

| Language | MVS batch | DOS/VSE batch | Transaction driver | Examples |
|---|---|---|---|---|
| [C90](CICS-C.md) | CC, CRUN | CC, LNKEDT, EXEC | CICS | [MVS](MVS/CICSMVS.JCL), [VSE](VSE/CICSVSE.JCL) |
| [COBOL](RELEASE-0.77.0.md) | COBOL or IGYCRCTL, COBRUN | COBOL, LNKEDT, EXEC | [CICSCBL](RELEASE-0.78.0.md) | [MVS](CMS/CBTXM.JCL), [VSE](CMS/CBTXV.JCL) |
| [FORTRAN](RELEASE-0.79.0.md) | FORTVS, FORTRUN | FORTVS, LNKEDT, EXEC | [CICSF77](RELEASE-0.80.0.md) | [MVS](CMS/FTTXM.JCL), [VSE](CMS/FTTXV.JCL) |

MVS takes transaction source from SYSIN. DOS/VSE requires an installed CICS
owner and SOURCE=member on the submitting disk. Use the existing guest
interpreters and their supported language subsets. Each job gets an isolated
transaction context. The examples commit and retrieve a 32-byte MESSAGE
queue item, then print it. They do not demonstrate cross-job persistence.

## Repeat the language regression

Run from the extracted directory with a JDK. The tests use temporary volumes.

```sh
java -Djava.awt.headless=true -cp 'test:CICS/test:.:ESA390-0.80.1.jar:src:CICS/src' clojure.main -e "
(require 'esa390.batch-languages-test 'esa390.cobol-test 'esa390.fortran-test)
(System/exit (if (clojure.test/successful? (clojure.test/run-tests
 'esa390.batch-languages-test 'esa390.cobol-test 'esa390.fortran-test)) 0 1))"
```

See [test cases](test/esa390/batch_languages_test.clj), [batch adapters](src/esa390/batch_languages.clj)
and [translation](CICS/src/cics/languages.clj). The focused suite does not
exercise every VM subsystem or certify IBM language compatibility.
