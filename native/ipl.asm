* Load the initial execution state from the startup volume.
* EC-mode 24-bit start at X'400'. Private supervisor service opens CP.
IPL2     CSECT
         LA 1,585
         LA 2,370
         SVC 243
         END IPL2
