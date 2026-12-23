//DOT JOB
//C EXEC PGM=FORTVS
//SYSIN DD *
C     Compute an inner product through an array argument.
      PROGRAM DOT77
      INTEGER N
      PARAMETER (N=3)
      REAL A(N), B(N), R
      DATA A /1.5, 2.0, -3.0/
      DATA B /4.0, 5.0, 2.0/
      CALL DOT(N,A,B,R)
      WRITE(6,100) R
  100 FORMAT('DOT = ',F6.2)
      END
      SUBROUTINE DOT(N,A,B,R)
      INTEGER I,N
      REAL A(N),B(N),R
      R = 0.0
      DO 10 I=1,N
      R = R+A(I)*B(I)
   10 CONTINUE
      RETURN
      END
/*
//GO EXEC PGM=FORTRUN
