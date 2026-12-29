# ESA/390 0.81.1 — EXECIO record and spool I/O plus C90 guest commands

## Verification exercise

Read a short file into a stem and compare its count with the input records.

[Reference](EXECIO.md) · [History](RELEASES.md)

## Archive evidence

Reviewed `ESA811-Patch.zip`. The following current test files correspond to tests in that package. Their contents may have evolved.

- [core_test.clj](test/esa390/core_test.clj)
- [execio_test.clj](test/esa390/execio_test.clj)
- [extensions_test.clj](test/esa390/extensions_test.clj)
