/* Pass two signed fullwords to PLUS PLI A. */
int main(void) {
    int a[2];
    int result = 0;
    a[0] = 15;
    a[1] = 27;
    if (pli_call("PLUS", a, 2, &result)) return 8;
    printf("%d\n", result);
    return 0;
}
