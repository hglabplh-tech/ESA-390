/* This registration ends automatically when main returns. */
int main(void) {
    int rc = rxregister("MYC", "C", "RXCHAND", "TRANSIENT");
    if (rc != 0) return rc;
    return rxenv("EXEC RXTEST Harry");
}
