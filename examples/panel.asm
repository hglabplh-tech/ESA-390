* Demonstrate the panel macros and terminal I/O.
         COPY PANEL
PANDEMO  CSECT
         USING PANDEMO,12
AGAIN    PWRITE SCREEN,100
         XC INPUT(32),INPUT
         PWAIT INPUT,32
         CLI INPUT,X'F3'
         BE DONE
         CLI INPUT,X'7D'
         BNE AGAIN
         MVC ECHO(16),INPUT+6
         B AGAIN
DONE     SVC 246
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
         END PANDEMO
