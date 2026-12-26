* Use the VSAM macros to address the sample cluster.
         COPY VSAM
CLIENTS  CSECT
         USING CLIENTS,12
         LA 1,ROW
         LHI 2,32
         VSPUT 1
         LTR 15,15
         JNZ DONE
         LA 1,BUF
         LA 3,ID
         VSGET 1
         LTR 15,15
         JNZ DONE
         CLC BUF(32),ROW
         JE DONE
         LHI 15,8
DONE     SVC 246
ID       DC C'0001'
ROW      DC CL32'0001HARRY GLAB'
BUF      DS CL32
         END CLIENTS
