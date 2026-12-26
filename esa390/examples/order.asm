* Use VSAM services to access order records.
         COPY VSAM
ORDER    CSECT
         USING ORDER,12
         LHI 3,7
         LA 1,DATA
         LHI 2,8
         VSPUT 1
         LTR 15,15
         JNZ DONE
         LA 1,BUF
         VSGET 1
         LTR 15,15
         JNZ DONE
         CLC BUF(8),DATA
         JE DONE
         LHI 15,8
DONE     SVC 246
DATA     DC C'ORDER007'
BUF      DS CL8
         END ORDER
