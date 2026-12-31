# REXX built-in functions in ESA/390 0.82.4

[REXX list built-ins](REXX-LISTS.md) — ListInit, ListColumn, ListStyle, ListDisplay, ListUp, ListDown, ListCursor and ListSelect support colors, underlining, PF7/PF8, multiple selections and mixed file-based panels.
[ListControl and ListHeading](REXX-LISTS.md#file-defined-list-control-and-equivalent-exec) support an explicit REXX-enabled control or a layout built entirely by an EXEC.


[Home](README.md) · [Control structures](REXX-CONTROL.md) · [Command results](REXX-RETURN.md) · [IBM REXX/VM Reference, chapter 3](https://www.ibm.com/support/pages/zvm/library/730pdfs/73631401.pdf)

The CMS and MVS interpreters share the implementation. The examples below use
the single-byte Cp037 guest character set. In a function call, leave optional
slots empty with commas. A quoted empty string is a supplied argument.
Character and word positions start at 1. INSERT counts preceding characters
and defaults to zero. A missing search result is zero.

## Text and words

| Syntax | Result |
|---|---|
| ABBREV(long,short[,minimum]) | Prefix match with minimum abbreviation length |
| CENTER(text,n[,pad]), CENTRE(text,n[,pad]) | Center or crop to width |
| COMPARE(a,b[,pad]) | First differing character, zero if equal after padding |
| COPIES(text,n) | Repeat n times |
| DELSTR(text,start[,length]) | Remove characters |
| DELWORD(text,start[,count]) | Remove words and following blanks |
| FIND(text,phrase), WORDPOS(phrase,text[,start]) | First matching word number |
| INDEX(text,needle[,start]), POS(needle,text[,start]) | Forward search |
| LASTPOS(needle,text[,start]) | Backward search |
| INSERT(new,old[,position[,length[,pad]]]) | Insert a fixed or natural width |
| OVERLAY(new,old[,start[,length[,pad]]]) | Replace from start, default 1 |
| JUSTIFY(text,n[,pad]) | Spread padding between words |
| LEFT(text,n[,pad]), RIGHT(text,n[,pad]) | Fit to width |
| LENGTH(text), REVERSE(text) | Length or reversed string |
| SPACE(text[,n[,pad]]) | Normalize word gaps |
| STRIP(text[,option[,char]]) | Remove leading, trailing or both ends (L/T/B) |
| SUBSTR(text,start[,length[,pad]]) | Extract characters |
| SUBWORD(text,start[,count]) | Extract words preserving internal spaces |
| TRANSLATE(text[,out[,in[,pad]]]) | Uppercase or table substitution |
| VERIFY(text,reference[,option[,start]]) | First nonmember (N) or member (M) |
| WORD(text,n), WORDINDEX(text,n), WORDLENGTH(text,n), WORDS(text) | Word, position, length or count |
| XRANGE([first[,last]]) | Inclusive EBCDIC byte range with wraparound |

UPPER and LOWER remain available as local extensions.

## Bytes and conversions

BITAND, BITOR and BITXOR accept (first[,second[,pad]]). Without a pad
the longer operand keeps its unmatched bytes. C2X, X2C, B2X and X2B take
one argument. C2D and D2C take an optional byte width. X2D and D2X take
a hexadecimal digit width. Supplying width to C2D or X2D selects signed
interpretation. Negative decimal inputs require an explicit width.

## Numeric controls

ABS(x), SIGN(x), MAX(x,...), MIN(x,...), TRUNC(x[,places]),
FORMAT(x[,before[,after[,exponentWidth[,trigger]]]]) and RANDOM([min[,max[,seed]]]).
RANDOM(n) selects 0 through n. A seed restarts a JVM sequence inside the EXEC.
It does not reproduce an IBM generator's exact sequence.

DIGITS(), FUZZ(), FORM() and PARSE NUMERIC report the active settings.
Use NUMERIC DIGITS n, NUMERIC FUZZ n and NUMERIC FORM ENGINEERING or
SCIENTIFIC. Internal calls inherit and restore these settings. Defaults are
9, 0 and SCIENTIFIC. Precision is capped at 10000. Computations use Java
decimal arithmetic. Extreme exponents, rounding and output notation can
differ from IBM. FORMAT supports explicit exponential notation.

## Variables and context

DATATYPE(text[,option]) supports A B C D L M N S U W X. The C and D
checks inspect shift delimiters and byte pairs only. Full DBCS processing
is outside this single-byte emulator.
SOURCELINE([n]) provides source text or line count, USERID() the guest
account when supplied by CMS or TSO, and LINESIZE() the 80-column width.

VALUE(name[,newValue[,selector]]) returns the old value. In CMS the selector
is GLOBAL, SESSION or LASTING optionally followed by a group. GLOBAL shares
the in-memory table with GLOBALV in the default group. SESSION and LASTING
also write SESSION GLOBALV A or LASTING GLOBALV A, using an emulator-specific
file format. Only LASTING is restored at fresh login before PROFILE EXEC.
Existing files with incompatible headers are refused. The selectors require
a CMS context. The caller needs write access to A for file updates.

#### SYMBOL — test a variable name

Use `SYMBOL('MYVAR')` or `SYMBOL("MYVAR")` to test MYVAR itself. Without
quotes, `SYMBOL(myvar)` evaluates MYVAR first and tests its contents as a
name. Use that form only for intentional indirect lookup.

| Result | Meaning in this release |
| --- | --- |
| `LIT` | Valid variable name with no assigned value, including after DROP. |
| `VAR` | Assigned variable, including an empty string. |
| `BAD` | Invalid variable name according to the guest assignment grammar, such as `123ABC`. |

~~~rexx
/* REXX */
drop myvar
say symbol('MYVAR')    /* LIT */
myvar = ""
say symbol("MYVAR")    /* VAR */
myvar = 'OTHER'
drop other
say symbol(myvar)      /* LIT because OTHER is unassigned */
say symbol('MYVAR')    /* VAR */
drop myvar
say symbol('MYVAR')    /* LIT */
say symbol('123ABC')   /* BAD */
~~~

Run [SYMBOL EXEC](CMS/SYMBOL.EXEC) in CMS to try both forms.

## Try it in CMS

Create DEMOBIF EXEC A in XEDIT, save with FILE and run EXEC DEMOBIF.

```rexx
/* REXX */
say center('CMS',9,'-')
say insert('X','AB',1)
say wordpos('two three','one two three')
say c2x(bitxor('F0'x,'CC'x))
say format('12345.73',,,2,2)
numeric digits 12
say 1/3
say userid()
exit 0
```

The first six results are ---CMS---, AXB, 2, 3C, 1.234573E+04 and
0.333333333333. The last line identifies the signed-on account.

See [REXX condition handling and compiler inclusion](REXX-CONDITIONS.md).
