/* Service 42 enters with an integer in R0. Service 43 doubles it.
   SVC 236 returns its value in R0 to the interrupted program. */
int main(void)
{
    int n;
    n = gpr(0);
    svc(43, n, 0);
    n = gpr(0);
    svc(236, n, 0);
    return 16;
}
