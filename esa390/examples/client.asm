* Load a named STREAM from CMS before displaying its fields.
         COPY PANEL
CLIENT   CSECT
         USING CLIENT,12
         PLOAD FID,BUFFER,4096
         LTR 15,15
         BNZ DONE
         LA 1,BUFFER
         SVC 248
         PWAIT REPLY,256
         PKEY REPLY,ACTION,255
         LTR 15,15
         BNZ DONE
         CLI ACTION,X'C5'
         BNE DONE
         LHI 5,3
DONE     SVC 246
FID      DC CL9'CLIENT  A'
ACTION   DS CL255
REPLY    DS CL256
BUFFER   DS CL4096
         END CLIENT
