* Access the sample data one record at a time.
         LHI 0,0
         LHI 1,256
         SVC 240
         LTR 15,15
         JNZ 3
         SVC 241
         SVC 14
