* File control and queues. See CICS/COMMANDS.md for service IDs.
* R0 function, R1 buffer, R2 byte length, R3 eight byte identifier.
* R4 points at a key for file operations. R14 application return.
SERVICE  ST 14,RETADR
         ST 0,FUNC
         ST 1,BUFFER
         ST 2,LENGTH
         ST 4,KEYPTR
         MVC RESNAME(8),0(3)
         MVC ACCESS(8),RDACC
         CHI 0,1
         BE FILEOP
         CHI 0,3
         BE REMOVE
         CHI 0,5
         BE TSOP
         CHI 0,7
         BE TDOP
         CHI 0,9
         BE AREAOP
         MVC ACCESS(8),WRACC
         CHI 0,10
         BE LOCKOP
         CHI 0,11
         BE LOCKOP
         CHI 0,4
         BE TSOP
         CHI 0,6
         BE TDOP
         CHI 0,8
         BE AREAOP
         B FILEOP
LOCKOP   CLC RESNAME(8),TSTBASE+4
         BE TSOP
         CLC RESNAME(8),DCTBASE+4
         BE TDOP
         CLC RESNAME(8),CWANAME
         BE AREAOP
         B FILEOP
REMOVE   MVC ACCESS(8),DELACC
FILEOP   MVC CLASS(8),FILECL
         CLC RESNAME(8),FCTBASE+4
         BNE INVALID
         L 4,FCTBASE+64
         CHI 4,1
         BNE INVALID
         LHI 6,0
         B PERMIT
TSOP     MVC CLASS(8),TSCL
         CLC RESNAME(8),TSTBASE+4
         BNE INVALID
         L 4,TSTBASE+20
         CHI 4,1
         BNE INVALID
         LHI 6,1
         B PERMIT
TDOP     MVC CLASS(8),TDCL
         CLC RESNAME(8),DCTBASE+4
         BNE INVALID
         L 4,DCTBASE+20
         CHI 4,1
         BNE INVALID
         LHI 6,2
         B PERMIT
AREAOP   MVC CLASS(8),AREACL
         LHI 6,3
PERMIT   BAS 7,AUTH
         CHI 0,14
         BNL SETFILE
         CHI 0,11
         BE UNLOCK
         BAS 14,ACQUIRE
         L 14,RETADR
         CHI 0,10
         BE SUCCESS
         CHI 0,9
         BE GETAREA
         CHI 0,8
         BE PUTAREA
         L 5,LENGTH
         CHI 5,32
         BNE INVALID
         L 1,BUFFER
         CHI 0,4
         BL FILEIO
         CHI 0,12
         BNL FILEIO
         CHI 0,4
         BE APPEND
         CHI 0,6
         BE APPEND
* Queue length, then 15 slots. TS read is non-destructive, TD is FIFO.
         L 4,0(3)
         LTR 4,4
         BZ MISSING
         MVC 0(32,1),4(3)
         CHI 0,5
         BE SUCCESS
         AHI 4,-1
         ST 4,0(3)
         MVC 4(256,3),36(3)
         MVC 260(192,3),292(3)
         B DIRTY
APPEND   L 4,0(3)
         CHI 4,15
         BNL INVALID
         LR 5,4
         SLL 5,5
         LA 5,4(5,3)
         MVC 0(32,5),0(1)
         AHI 4,1
         ST 4,0(3)
         B DIRTY
* 14 slots, occupied fullword followed by 32 bytes including key.
FILEIO   L 4,KEYPTR
         LHI 5,14
         LHI 6,0
SCAN     CLI 3(3),0
         BNE OCCUPY
         LR 6,3
         B MORE
OCCUPY   CLC 4(4,3),0(4)
         BE MATCH
MORE     LA 3,36(3)
         BCT 5,SCAN
         CHI 0,2
         BNE MISSING
         LTR 6,6
         BZ INVALID
         LR 3,6
         MVC 0(4,3),ONE
         B REPLACE
MATCH    CHI 0,1
         BE FETCH
         CHI 0,13
         BE FETCH
         CHI 0,2
         BE DUPKEY
         CHI 0,3
         BNE REPLACE
         XC 0(36,3),0(3)
         B DIRTY
REPLACE  CLC 0(4,1),0(4)
         BNE INVALID
         MVC 4(32,3),0(1)
         B DIRTY
FETCH    MVC 0(32,1),4(3)
         B SUCCESS
PUTAREA  L 1,BUFFER
         L 5,LENGTH
         AHI 5,-1
         EX 5,COPYOUT
         B DIRTY
GETAREA  L 1,BUFFER
         L 5,LENGTH
         AHI 5,-1
         EX 5,COPYIN
         B SUCCESS
COPYOUT  MVC 0(1,3),0(1)
COPYIN   MVC 0(1,1),0(3)
DIRTY    SVC 238
         MVI 8(2),1
         MVC 60(4,13),ONE
         SVC 239
SUCCESS  LHI 15,0
         ST 15,20(11)
         BR 14
MISSING  LHI 15,13
         B CERROR
DUPKEY   LHI 15,14
         B CERROR
INVALID  LHI 15,22
         B CERROR
* A response operand overrides the task-local condition table.
CERROR   ST 15,20(11)
         L 7,ERRBACK
         LTR 7,7
         BCR 7,7
         LR 7,15
         SLL 7,2
         LA 5,ONVEC
         L 7,0(7,5)
         LTR 7,7
         BCR 7,7
         L 7,ONVEC
         LTR 7,7
         BCR 7,7
         B CANCEL
ERRBACK  DS F
ONVEC    DS CL92
* Administrative state is staged until FINISH, under the file lock.
SETFILE  SVC 238
         L 4,696(8)
         LTR 4,4
         BZ SETNEW
         C 4,0(11)
         BNE SETBUSY
         CLI 681(8),1
         BNE SETBUSY
         B SETDO
SETNEW   MVC 672(8,8),RESNAME
         MVC 696(4,8),0(11)
         MVI 681(8),1
         MVI 680(8),1
         MVC 1024(256,9),1024(8)
         MVC 1280(256,9),1280(8)
         MVC FCSTATE(2),20(8)
SETDO    CHI 0,15
         BE FCLOSE
         CHI 0,16
         BE FENABLE
         CHI 0,17
         BE FDISABLE
         CHI 0,18
         BE FBOTH
         CHI 0,14
         BE FOPEN
         MVI FCSTATE+1,1
FCLOSE   MVI FCSTATE,1
         B SETDONE
FBOTH    MVI FCSTATE+1,0
FOPEN    MVI FCSTATE,0
         B SETDONE
FENABLE  MVI FCSTATE+1,0
         B SETDONE
FDISABLE MVI FCSTATE+1,1
SETDONE  SVC 239
         L 14,RETADR
         B SUCCESS
SETBUSY  SVC 239
         LHI 15,16
         B CERROR
FCSTATE  DS CL2
RETADR   DS F
FUNC     DS F
BUFFER   DS F
LENGTH   DS F
KEYPTR   DS F
RDACC    DC CL8'READ'
WRACC    DC CL8'WRITE'
DELACC   DC CL8'DELETE'
FILECL   DC CL8'FILE'
TSCL     DC CL8'TS'
TDCL     DC CL8'TD'
AREACL   DC CL8'AREA'
CWANAME  DC CL8'CWA'
