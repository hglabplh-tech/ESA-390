# ESA/390 0.67.0 — FORTRAN 77

Base: the user-supplied ESA390-CMS-661.zip (0.66.1). Prior CMS, CP, 3270, XEDIT, IPC and panel sources are preserved.

* Alternate subroutine and function ENTRY names, with their own dummy lists.
* Direct formatted and unformatted records, sequential unformatted records, typed transfer, REC, RECL, IOSTAT, END and ERR.
* FORMAT parser: repeat counts, nested groups and reversion, Hollerith and quoted literals, positioning, sign, scale, blank control, colon, slash and numeric/logical/character descriptors.
* Examples ENTRY77, IO77 and FMT77 installed by PANELDEMO.
* New tests for entry dispatch, CMS disk reopening, record access, format positioning and controls.

See [FORTRAN.md](FORTRAN.md) for examples and compatibility boundaries. Unformatted storage is a portable ESA390 record representation in a CMS member, not the native IBM binary dataset format. This interpreter is not certified ANSI FORTRAN 77; see the documented remaining restrictions.

Build: `sh build.sh --offline`. Run the regression suite in `test/esa390/fortran_test.clj`. The distributable JAR is rebuilt; SHA256SUMS covers the release files.
