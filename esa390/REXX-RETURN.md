# ESA/390 0.65.0 · Command output in REXX stems

[Programmable REXX ADDRESS environments](RXENV.md)

See [ADDRESS HOST](HOST.md) for the separate, restricted CMS REXX interface added in 0.82.0.

[Documentation](DOCUMENTATION.md) · [Returns](RETURNS.md) · [CMS/CP/MVS command routing](COMMAND-LINES.md)

Host commands from REXX now always have a numbered result stem, even without OUTTRAP. Each returned line is a string. The count is stem.0, followed by stem.1, stem.2 and so on. The special variable RC remains independent and must be saved before another host command. The new syntax is an ESA/390 REXX extension; it is not a claim that every IBM REXX interpreter supports it.

## One command, one named stem

```rexx
/* REXX */
address cp 'QUERY USERID' with output stem USERDATA.
saved = rc
do i = 1 to userdata.0
  say userdata.i
end
exit saved
```

The suffix is outside the quoted command expression. It selects a literal stem name, optionally quoted, and suppresses the REXX runtime's ordinary echo of the command's returned output. It does not change the default environment or the destination of later commands. It works for CP, CMS, COMMAND, TSO, MVS, ISPF, ISPEXEC and XEDIT in the guests where those environments exist. The same suffix may follow an implicit host command expression.

## Set a persistent result destination

```rexx
/* REXX */
prefix = 'MYDATA.'
address command 'SET RETURN DATA ' || prefix
address cms 'FILELIST A'
saved = rc
say mydata.0 saved
do i = 1 to mydata.0
  say mydata.i
end
address command 'SET RETURN DATA OFF'
exit saved
```

The persistent name belongs to the current EXEC and applies across host command environments. It is an interpreter setting and not a CP or CMS privilege. Each new command replaces that stem's numbered entries rather than appending. A command with no returned lines sets .0 to zero and removes previous numbered entries. An error diagnostic is returned to the stem as a line; RC holds the error code. OFF restores default behavior. The setting itself does not erase the previous captured results.

## Default output and compatibility

If no destination is specified, the last command return is available in CMDRESULT. and the normal screen output is preserved (metadata-only status texts, such as XEDIT messages, remain stem-only). With a named destination or OUTTRAP, returned lines go into the selected stem instead of ordinary echo. SAY and direct device/panel output are not trapped. Individual nested EXECs may already have emitted console lines; their returned output is still collectible.

The pre-existing CMS PIPE CP/CMS command | STEM prefix and one-argument OUTTRAP remain supported. Destination precedence: explicit WITH OUTPUT STEM, existing PIPE STEM, persistent SET RETURN DATA, active OUTTRAP, default CMDRESULT. WITH and PIPE cannot both name a destination on one command. OUTTRAP appends; all other command destinations replace numbered entries. Named stem tails other than numbered result entries are preserved. PANEL., FIELD., MODIFIED. remain reserved for panel metadata. Panel field return is configured independently with ADDRESS PANEL 'SET RETURN DATA prefix.'; see [RETURNS.md](RETURNS.md).

## Packaged examples

- [CMS/CMDSTEM.EXEC](CMS/CMDSTEM.EXEC): run EXEC CMDSTEM after installing missing samples with PANELDEMO.
- [MVS/samples/CMDSTEM.EXEC](MVS/samples/CMDSTEM.EXEC): run EXEC CMDSTEM in TSO. Uses ADDRESS TSO and ADDRESS MVS.
- [tests](test/esa390/extensions_test.clj): default output, one-shot and persistent settings in both environments, no output, invalid target, error RC, stale entries and OUTTRAP accumulation.
