# ESA/390 0.68.0 — CMS Pipelines

Cumulative release based on 0.67.0, which was derived from the supplied 0.66.1 archive.

* Expanded CMS PIPE with linear record filters, sources and sinks; optional separator and protected operands.
* CP/CMS command stages use ordinary session authorization. Their RC is independent of the processed output.
* REXX stems and scalar variables, CMS files, input stack and console are supported.
* PIPEDEMO EXEC and extended CMS integration tests.
* See [PIPE.md](PIPE.md) for all operands, examples and the explicit multi-stream compatibility limits.

Build with `sh build.sh --offline`. The distributable JAR and SHA256SUMS are regenerated.
