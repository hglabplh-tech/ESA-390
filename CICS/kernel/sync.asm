* Shared ownership, commit and rollback. See CICS/COMMANDS.md.
* Four coarse exclusive UOW locks. R6 = resource index.
* R2 = lock entry, R3 = task page, R4 = committed page.
PAGE     LR 2,6
         SLL 2,5
         LA 2,672(2,8)
         LR 3,6
         SLL 3,9
         LA 4,1024(3,8)
         LA 3,1024(3,9)
         BR 5
ACQUIRE  SVC 238
         BAS 5,PAGE
* Shared bytes 20 and 21 mean closed and disabled. Zero starts open.
         LTR 6,6
         BNZ LOCKCHK
         CLC 696(4,8),0(11)
         BNE CHECKOLD
         CLI 681(8),1
         BNE CHECKOLD
         CLI FCSTATE,0
         BNE NOTOPEN
         CLI FCSTATE+1,0
         BNE NOTOPEN
         B OWNED
CHECKOLD CLI 20(8),0
         BNE NOTOPEN
         CLI 21(8),0
         BNE NOTOPEN
LOCKCHK  L 7,24(2)
         LTR 7,7
         BZ NEWLOCK
         C 7,0(11)
         BE OWNED
* A read may copy committed data while another task owns a dirty page.
         CLI 8(2),1
         BNE CONFLICT
         CHI 0,1
         BE OLDREAD
         CHI 0,5
         BE OLDREAD
         CHI 0,9
         BNE CONFLICT
OLDREAD  MVC 0(256,3),0(4)
         MVC 256(256,3),256(4)
         B OWNED
CONFLICT SVC 239
         LHI 15,16
         B CERROR
NOTOPEN  SVC 239
         LHI 15,19
         B CERROR
NEWLOCK  MVC 0(8,2),RESNAME
         MVC 24(4,2),0(11)
         MVC 0(256,3),0(4)
         MVC 256(256,3),256(4)
OWNED    SVC 239
         BR 14
* DEQ only releases an explicit, still clean reservation.
UNLOCK   SVC 238
         BAS 5,PAGE
         CLC 24(4,2),0(11)
         BNE BADDEQ
         CLI 8(2),0
         BNE BADDEQ
         XC 0(32,2),0(2)
         SVC 239
         B SUCCESS
BADDEQ   SVC 239
         B INVALID
* R15 status, R0 0=continue 1=finish, R1 0=rollback 1=commit
RETURN   LHI 15,0
         LHI 1,1
         LHI 0,1
         B FINISH
ABORT    LHI 15,12
CANCEL   LHI 1,0
         LHI 0,1
         B FINISH
COMMIT   LHI 1,1
         B SYNC
BACKOUT  LHI 1,0
SYNC     LHI 15,0
         LHI 0,0
FINISH   LTR 1,1
         BZ RESTAREA
         MVC 3072(256,9),128(9)
         MVC 3328(256,9),384(9)
         MVC 3584(4,9),28(9)
         B FINLOCK
RESTAREA MVC 128(256,9),3072(9)
         MVC 384(256,9),3328(9)
         MVC 28(4,9),3584(9)
FINLOCK  SVC 238
         LHI 6,0
RELLOOP  BAS 5,PAGE
         CLC 24(4,2),0(11)
         BNE RELNEXT
         LTR 1,1
         BZ RELEASE
         LTR 6,6
         BNZ COPYRES
         CLI 9(2),1
         BNE COPYRES
         MVC 20(2,8),FCSTATE
COPYRES  MVC 0(256,4),0(3)
         MVC 256(256,4),256(3)
RELEASE  XC 0(32,2),0(2)
RELNEXT  AHI 6,1
         CHI 6,4
         BL RELLOOP
         L 4,8(8)
         AHI 4,1
         ST 4,8(8)
* Seven journal entries, newest first.
         MVC 640(192,9),800(8)
         MVC 832(192,8),640(9)
         ST 4,800(8)
         MVC 804(8,8),0(11)
         MVC 812(8,8),12(11)
         ST 15,828(8)
         LTR 1,1
         BZ COUNTBAD
         MVC 820(8,8),COMMITED
         L 4,12(8)
         AHI 4,1
         ST 4,12(8)
         B ENDUNIT
COUNTBAD MVC 820(8,8),ROLLEDB
         L 4,16(8)
         AHI 4,1
         ST 4,16(8)
ENDUNIT  LTR 0,0
         BZ NEXTUNIT
         XC 0(80,13),0(13)
         L 4,0(8)
         AHI 4,-1
         ST 4,0(8)
         SVC 239
         ST 15,20(11)
         SVC 246
NEXTUNIT L 4,40(13)
         AHI 4,1
         ST 4,40(13)
         ST 4,48(13)
         MVC 56(4,13),8(8)
         XC 60(4,13),60(13)
         SVC 239
         B SUCCESS
COMMITED DC CL8'COMMIT'
ROLLEDB  DC CL8'ROLLBACK'
