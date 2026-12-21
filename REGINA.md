# REXX syntax review · 0.38.0

Review against [The Regina Rexx Interpreter, chapters 2 and 3](https://ftp.fau.de/aminet/dev/lang/regina-doc.pdf). The tests in test/esa390/rexx_test.clj use the project's interpreter. No Regina executable was installed for differential execution.

| Area | Result |
|---|---|
| Blank, abuttal, explicit concatenation | Separate handling for adjacent string terms, one intervening blank and double bar |
| Hex and binary string suffixes | Added X and B literals, Cp037 on this host |
| Arithmetic | Added integral power with a bounded exponent. Evaluation of equal priorities is left-to-right |
| Comparison | Added strict ordering, reverse inequality and negated relations |
| Logic | Added exclusive OR, caret, tilde and logical NOT variants. Reject nonlogical values in IF and boolean expressions |
| Comments | Nested block comments and unmatched delimiters checked |
| Host environment | DIAG and DIAGRC are CMS extensions. ASCII Regina and EBCDIC CMS produce different C2X values |
| Remaining differences | No complete PROCEDURE/EXPOSE or internal CALL stack, SIGNAL ON traps, SELECT/WHEN, general multiline IF/THEN/ELSE, full loop controls, NUMERIC precision modes, collation, whitespace-sensitive function grammar or complete built-in library |

This is a compatibility subset. The installed CMS scripts and test suite remain the regression baseline.

[Documentation index](DOCUMENTATION.md) · [Source index](SOURCES.md)
