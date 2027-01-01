* Insert a customer row using the VSAM service.
         COPY VSAM
AVSAM  CSECT
         USING AVSAM,12
         LA 1,ROW
         LHI 2,80
         VSPUT 1
         LTR 15,15
         JNZ DONE
         LA 1,BUF
         LA 3,ID
         VSGET 1
         LTR 15,15
         JNZ DONE
         CLC BUF(80),ROW
         JE DONE
         LHI 15,8
DONE     SVC 3
ID       DC C'0188'
ROW      DC CL80'0188HARRY GLAB'
BUF      DS CL80
         END AVSAM
