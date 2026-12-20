DEMO     EXEC CICS SEND FROM(SCREEN) LENGTH(100) END-EXEC
         XC INPUT(32),INPUT
         EXEC CICS RECEIVE INTO(INPUT) LENGTH(32) END-EXEC
         CLI INPUT,X'F3'
         BE DONE
         CLI INPUT,X'7D'
         BNE DEMO
         MVC ECHO(16),INPUT+6
         B DEMO
DONE     EXEC CICS RETURN END-EXEC
SCREEN   DC X'F5C31DF0'
         DC CL24'CMS   /   PANEL DEMO'
         DC X'11C150'
         DC CL8'NAME:'
         DC X'1D4013'
         DC X'11C1E91DF0'
         DC X'11C260'
         DC CL8'HELLO'
ECHO     DC CL16' '
         DC X'11C3F0'
         DC CL23'ENTER Apply   PF3 Exit'
INPUT    DS CL32
* Send a raw 3270 stream and process ENTER until PF3.
