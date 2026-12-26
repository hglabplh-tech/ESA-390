/* One allocation per service, even when the caller changes. */
int total = 0;
int main(int argc, char **argv) {
    int *counter;
    int local = 0;
    counter = malloc(4);
    if (!counter) return 28;
    *counter = 0;
    RXREADY();
    *counter = *counter + 1;
    local = local + 1;
    total = total + 1;
    if (*counter != local || total != local) return 99;
    return *counter;
}
