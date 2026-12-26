/* Pass exactly one quoted control request, for example "QUERY MYPLI". */
int main(int argc, char **argv) {
    if (argc != 2) return 16;
    return rxenv(argv[1]);
}
