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

## Internal functions and subroutines (0.80.8)

Save this example as FACT EXEC A and enter EXEC FACT in CMS.

```rexx
/* REXX */
calls = 0
DO i = 1 TO 5
    SAY i factorial(i)
END
SAY 'Total calls' calls
EXIT 0

factorial: PROCEDURE EXPOSE calls
    ARG n
    calls = calls + 1
    IF n <= 1 THEN RETURN 1
    RETURN n * factorial(n - 1)
```

The last pair is 5 120 and the counter reaches 15. Each invocation suspends
its caller's expression and loop position. RETURN resumes that caller.
ITERATE advances a loop within the current routine. EXIT leaves the entire EXEC.
Put EXIT before your labels to prevent execution from falling into a routine.

A function must return a value. A subroutine invoked by CALL places its
return value in RESULT. A bare RETURN drops RESULT.

```rexx
/* REXX */
CALL add 7, 5
SAY RESULT
EXIT

add: PROCEDURE
    ARG x, y
    RETURN x + y
```

Use PARSE ARG for mixed case. ARG() counts arguments. ARG(2,'O') tests
for an omitted argument and ARG(2,'E') for a supplied argument.

Without PROCEDURE the routine uses the caller's variables. PROCEDURE must
come first and creates private variables. PROCEDURE EXPOSE total rows.
shares a scalar and the entire stem with the immediate caller. Repeat EXPOSE
at each level that should share them. EXPOSE j z.j resolves j first.
EXPOSE (names) exposes names and the variables listed in its value.
The external queue is shared. ADDRESS and argument settings are restored
on return. Internal calls are limited to 64 nested invocations per EXEC
and share a budget of one million internal instruction dispatches.

See the [IBM REXX/VM Reference](https://www.ibm.com/support/pages/zvm/library/730pdfs/73631401.pdf)
under CALL, PROCEDURE and RETURN.

See [REXX condition handling and compiler inclusion](REXX-CONDITIONS.md).
