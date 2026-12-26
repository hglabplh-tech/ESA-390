/* argv[1] contains the entire command, including embedded blanks. */
int main(int argc, char **argv) {
    if (argc != 2) return 16;
    printf("%s: %s\n", argv[0], argv[1]);
    return 7;
}
