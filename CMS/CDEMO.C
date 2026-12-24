/* Compile with CC CDEMO A. The guest adapter supplies rexx() and svc(). */
int main(void)
{
    int sum = 0;
    int i;
    for (i = 0; i < 5; i++)
        sum += i;
    /* This example returns the loop sum and ignores the EXEC status. */
    rexx("DIAGDEMO");
    return sum;
}
