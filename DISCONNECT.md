# CP DISCONNECT

At the CMS, DOS/VSE or MVS guest command line enter

    CP DISCONNECT

The 3270 connection returns to the logon panel on the same socket. Sign in
with the same user ID and password on this or another terminal. RECONNECTED
means the previous VM was reclaimed. CP does not rerun PROFILE EXEC, boot
the guest, or reset storage. Another user can use the released terminal.

DISCONNECT, DISC and intermediate abbreviations are accepted. DISCONNECT
HOLD has the same effect on this 3270 display. Use CP explicitly to avoid
guest command collisions. This command requires no operator grant for your
own console. To detach someone else, use the existing FORCE authorization.

    CP FORCE MVSG DISCONNECT

Plain FORCE userid ends the guest. LOGOFF ends your own session. Closing a
window while attached retains the previous close behavior. To leave a guest
running, disconnect first and wait for the logon panel before closing it.

## Examples

* MVS — issue IPL 250 if 250 is your configured address. After MVS READY,
  enter CP DISC. Submit work from an authorized CMS user. After signing
  back in, D IPLINFO shows the previous IPL.
* DOS/VSE — enter CP DISC at the VSE console. Authorized CMS users may
  continue to submit jobs to that VSE guest.
* CMS EPROP — enable SMSG with Z SMSG ON and enter CP DISC. Authorized
  SMSG EPROP requests still use the existing 191/A and grants. A direct
  terminal MSG requires an attached display.

A disconnected user is still in CP QUERY NAMES. The CP host must remain
running. The project keeps guests running automatically. It does not emulate
IBM RUN OFF, BEGIN, idle logoff timers, or physical TTY line handling.
This is a live session, not a checkpoint across CP shutdown.

See [IBM console disconnection](https://www.ibm.com/docs/en/zvm/7.4.0?topic=machines-disconnecting-your-virtual-machine-operators-console),
[IBM FORCE](https://www.ibm.com/docs/en/zvm/7.4.0?topic=commands-force),
[EPROP](EPROP.md) and [regression tests](test/esa390/disconnect_test.clj).

## CP QUERY NAMES

    MAIN     - 2000
    MVSG     - DSC
    VSE      - 2001

Each attached user has a four-digit hexadecimal logical terminal address,
allocated from 2000. It is independent of the TCP port. DSC means that the
guest remains logged on without a console. Reconnecting displays the current
console address. LOGOFF removes the entry. See [aliases](FILELIST.md) and
[IBM QUERY NAMES](https://www.ibm.com/docs/en/zvm/7.2.0?topic=commands-query-names).
