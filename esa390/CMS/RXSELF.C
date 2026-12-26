/* One CMS source can be both registrar and command handler.
 * Start with CRUN RXSELF A and no operands.
 * A callback receives a fresh activation with exactly two arguments.
 */
int main(int argc, char **argv) {
    int rc;
    if (argc == 2) {
        printf("%s: %s\n", argv[0], argv[1]);
        return 7;
    }
    rc = rxenv("REGISTER MYC C RXSELF TRANSIENT");
    if (rc != 0) return rc;
    return rexx("RXTEST Harry");
}
