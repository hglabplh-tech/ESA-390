# Per-user PF profiles (0.65.0)

**0.82.4 correction** — [FILELIST keys and deletion confirmation](FILELIST.md) · [Local first login and password confirmation](INSTALL.md)

[FILELIST](FILELIST.md) · [XEDIT](XEDIT.md) · [State](STATE.md) · [Release](RELEASE-0.65.0.md)

Each authenticated CMS account stores two separate maps in the existing
durable CP directory (`cp.edn`, user entry `:pf-profiles`): `:filelist`
and `:xedit`. No new login or disk format is necessary. A successful
explicit SET persists the complete effective map atomically using CP's
existing directory commit and is immediately reflected in the buffer and
PF footer. Profiles are restored when opening an application, returning
from the editor ring, or relogging after shutdown/restart. Accounts with
no saved map retain existing initial defaults and PROFILE.XEDIT behavior.
An existing profile is applied *after* PROFILE.XEDIT, so the profile
macro cannot replace saved key bindings at startup. Other profile macro
options still take effect. Explicit SET commands from a user macro also
persist; automatic PROFILE.XEDIT initialisation alone does not.

## Syntax and examples

Enter these commands on the FILELIST/XEDIT command line (Home or PF4):

```text
SET 'PF7' TYPE
SET PF5 XEDIT
SET PF 9 COPYFILE COPY DATA A
SET PF24 OFF
QUERY PF 7
QUERY PF
OUTPUT
```

In FILELIST, TYPE and XEDIT operate on the selected row. The same key
in XEDIT can perform a different action:

```text
SET PF7 TOP
SET F5 RCHANGE
SET PF9 MSG Saved key
SET 'PF6' SAVE
QUERY PF 9
```

PF/F names are case-insensitive, valid numbers are 1–24, and commands
retain their case. OFF, NONE or an empty command removes the association.
Use F1–F12 and Shift+F1–F12 for PF13–PF24. If a command exceeds the footer
width, query a specific key for the full binding (up to 240 characters).
QUERY PF plus OUTPUT lists assignments line by line; in XEDIT REXX use
`EXTRACT /PF/` to retrieve all 24 display strings. Saved settings are
independent of file contents, and no data file is modified by changing a PF.
PRESERVE/RESTORE only affects the buffer; explicit SET remains persistent.
To return to built-in bindings, explicitly assign the desired defaults
in each application (see FILELIST.md and XEDIT.md).

Do not put passwords or other sensitive values into persistent commands.
Ordinary CP and CMS authorization still applies when a PF command runs.

## REXX example

Save the following as KEYSET XEDIT A (or use [KEYSET.XEDIT](CMS/KEYSET.XEDIT)).
Run MACRO KEYSET from XEDIT.

```rexx
/* REXX */
address XEDIT
'SET PF7 TOP'
'SET PF9 MSG Personal key'
'EXTRACT /PF/'
say pf.0 pf.7 pf.9
exit rc
```

[Integration test](test/esa390/release65_test.clj) checks persistence through
application/ring transitions, logoff, CP reopen, independent user profiles,
unbinding, invalid PF numbers and actual screen legends.
