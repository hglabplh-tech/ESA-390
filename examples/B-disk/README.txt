Diagnostic copies for HGLABPLH, CMS disk B
===========================================
Use a disposable clone. Transfer the .EXEC and .PANEL members as text
to B using their basenames as FN and extensions as FT. Check that the
new names and BDEMO STREAM B are unused first. No original is replaced
by this archive. BDEMO compiles BDEMO STREAM B each time.

Run these CMS commands with the original LSTTEST and LSTPANEL members on B.
  EXEC BCONCFLS LSTTEST EXEC B LSTPANEL EXEC B
  EXEC BLSTTEST
  EXEC BLSTPNL
  EXEC BDEMO

BCONCFLS reads two files into separate stems. Like the original, it does
not concatenate them to disk. The snapshot returned 23 and 4 records.
In CONCFLS EXEC on 191 each (STEM needs an opening quote. Without it
a quoted string crosses records and the next star becomes arithmetic.
The validation also tested FN twice and omitted FM in each group.

BLSTTEST and BLSTPNL select the original panels on B. BDEMO adds an
OUTPUT named STATUS and avoids the original write to TEMP DATA A.
The normal EXEC search can find TEST EXEC A before TEST EXEC B.
CONCFLS.EXEC uses the original name. Use BCONCFLS if CONCFLS exists on A. Never replace existing members.
