* Exercise the interface between guest code and host services.
DEMO CSECT
     USING *,12
     ENTRY MAIN
MAIN LE 0,=E'1.5'
     LD 2,VALUE
     B DONE
     LTORG
VALUE DC D'-2.5'
PTR  DC A(VALUE)
CALL DC V(OTHER)
DONE BR 14
     END MAIN
