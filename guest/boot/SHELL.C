/* A tiny console loop using only the guest-defined SVC 202.
   PF3 returns the raw EBCDIC terminal AID X'F3' (decimal 243). */
int main(void)
{
    int aid;
    int status;
    aid = 0;
    while (aid != 243) {
        status = svc(202, 0, 0);
        if (status != 0) return status;
        aid = svc(202, 1, 0);
    }
    return 0;
}
