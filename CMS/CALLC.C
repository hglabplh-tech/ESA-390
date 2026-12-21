/* All three guest targets use the same C and REXX sources. */
int main(void)
{
    int i, total = 0;
    for (i = 0; i < 5; i++)
        total += i;
    if (total != 10)
        return 8;
    return rexx("CMSG");
}
