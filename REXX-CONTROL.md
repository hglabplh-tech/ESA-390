# REXX conditional blocks and loops

[Home](README.md) · [Command results](REXX-RETURN.md) · [IBM REXX/VSE Reference](https://publibfp.dhe.ibm.com/epubs/pdf/iesrre31.pdf)

## Check the return code

```rexx
/* REXX */
ADDRESS CMS 'EXECIO * DISKW MYFILE DATA A (STEM DATA. FINIS'
IF RC = 0 THEN DO
    SAY 'File written successfully'
    SAY 'Processing continues'
END
ELSE DO
    SAY 'Error writing file'
    SAY 'RC =' RC
END
```

Set DATA.0 and DATA.1 through DATA.n before running this example.
ELSE attaches to the closest unmatched IF. Use a newline or semicolon
between END and ELSE. A plain DO groups statements once.

## Loops

```rexx
i = 1
DO WHILE i <= 3
    SAY i
    i = i + 1
END

DO i = 10 TO 1 BY -1 FOR 5
    IF i = 8 THEN ITERATE
    SAY i
END i

DO i = 1 FOR 3
    SAY i
END

DO 2
    SAY 'Twice'
END

i = 0
DO UNTIL i = 2
    i = i + 1
END
```

WHILE tests before entry. UNTIL tests after each pass. Conditions must
yield 0 or 1. TO sets an inclusive bound, BY sets the increment and FOR
limits iterations. Use DO i = 1 FOR n for a controlled loop or DO n for
a count alone. LEAVE exits a repetitive loop and ITERATE skips to its
next test. Either can name an enclosing control variable. DO FOREVER
still runs under the guest interpreter instruction limit.
