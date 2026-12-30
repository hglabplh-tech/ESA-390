/* A stand-alone guest. Copy the first reader card to PUN and PRT.
   Peek at the boot header and use raw EBCDIC 3270 orders. */
int main(void)
{
    int n;
    int rc;
    rc = svc(250, 512, 8192, 640, 0);
    if (rc != 0) return 12;
    if (peek32(8192) != 1163084098) return 16;
    poke32(8192, 0 - 171719687);
    rc = svc(248, 4, 8192);
    if (rc != 0) return 20;
    rc = svc(244, 8192, 16384);
    if (rc != 0) return 24;
    rc = svc(233, 80, 8192, 12, 0, 0);
    if (rc != 0) return rc;
    n = gpr(0);
    rc = svc(233, n, 8192, 13, 0);
    if (rc != 0) return 28;
    rc = svc(233, 0, 0, 13, 1);
    if (rc != 0) return 32;
    rc = svc(233, n, 8192, 14, 0);
    if (rc != 0) return 36;
    return svc(233, 0, 0, 14, 1);
}
