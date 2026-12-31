# ESA/390 0.83.6 — C declarations and runtime

This milestone ships in the [0.83.7 cumulative package](README-0.83.7.md).

- Grouped prototypes, block extern declarations, local typedefs and persistent static locals.
- Separate int and long identities at four bytes each. The floating formats remain IBM hexadecimal.
- Recursive explicit initializer lists for arrays, structure members and unions. Remaining members receive zero.
- Guest variadic calls with stdarg macros. Active block checkpoints for setjmp and longjmp.
- Header mappings and command-line macro definitions read from a CMS member.
- Additional character classification and conversion functions.

See [C90-837.md](C90-837.md) for examples and the exact implementation limits.

[Release notes](RELEASE-0.83.6.md) · [All versions](RELEASES.md)
