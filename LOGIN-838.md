# ESA/390 0.83.8 — VM/ESA login panels

The original Retro edition followed ESA837-Scheme48-Run-Full.zip. The GuestIO cumulative patch requires the Retro 0.83.8 baseline. Extract it into a new directory. Keep the existing VM state separate. Run sh cli.sh RELEASE to check the installation. See [installation](INSTALL-837.md) for startup and [the console guide](CMS-GRID.md) for access controls.

The application uses VMLOGIN when there is no saved site override. All four 80 by 24 panels and their previews are in CMS/panels. The JAR carries them under panels/ because CMS is a resource root. No user disks or existing site settings are overwritten.

| Design | Panel source | Emulator preview |
|---|---|---|
| Retro VM and CP/CMS (default) | [VMLOGIN.PANEL](CMS/panels/VMLOGIN.PANEL) | [VMLOGIN.png](CMS/panels/VMLOGIN.png) |
| Identical retro copy | [VMRETRO.PANEL](CMS/panels/VMRETRO.PANEL) | [VMRETRO.png](CMS/panels/VMRETRO.png) |
| Christmas tree | [XMASTREE.PANEL](CMS/panels/XMASTREE.PANEL) | [XMASTREE.png](CMS/panels/XMASTREE.png) |
| New Year dog | [NEWYEAR.PANEL](CMS/panels/NEWYEAR.PANEL) | [NEWYEAR.png](CMS/panels/NEWYEAR.png) |

To preview a seasonal panel from MAIN, substitute the absolute source path and choose an unused member name.

    UPLOAD NEWYEAR PANEL A UTF8 "/absolute/project/CMS/panels/NEWYEAR.PANEL"
    LOGINPANEL PREVIEW NEWYEAR A1

After reviewing the preview, MAIN with operator delegation can publish it for new windows.

    MSG OPERATOR SET LOGIN SCREEN TO NEWYEAR PANEL A1

To return to the bundled VM logo, retain a copy of any custom site source first, then issue

    MSG OPERATOR SET LOGIN SCREEN TO DEFAULT

Open a new guest window to verify the result. Existing windows keep their current screens. No rebuild is needed to switch the saved panel.

## Host clock

Add `OPT ACTDATE` on a separate line in a PANEL source. The VM reads the host JVM's local date, time and time zone. The reverse-green
clock shows YYYY-MM-DD HH:MM:SS on row 1 in columns 60–78. The two surrounding
attribute cells reserve columns 59 and 79. The terminal receives EBCDIC digits
from the server, so a remote workstation's time zone does not change the clock.
The PNGs capture a single instant. An open terminal refreshes on its existing
poll cycle, with no keyboard input required.

Login panels enable this automatically if the space is free. Older saved layouts
keep their existing content when that area is occupied. Explicit `OPT ACTDATE`
reports an overlap at compile time. Put `OPT NOACTDATE` in a login source to opt out.
The VMLOGIN and VMRETRO sources and previews are byte-identical.
