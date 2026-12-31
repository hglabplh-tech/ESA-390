/* ANSI C90 source for the linkable guest library. No host paths are opened. */
#include "libc90.h"
#include <string.h>
#include <strings.h>

static int trim_slashes(char *path) {
    int length;
    length = strlen(path);
    while (length > 1 && path[length - 1] == '/') {
        length--;
        path[length] = 0;
    }
    return length;
}

char *basename(char *path) {
    int n;
    if (!path || !path[0]) return ".";
    n = trim_slashes(path);
    if (n == 1 && path[0] == '/') return path;
    while (n > 0 && path[n - 1] != '/') n--;
    return path + n;
}

char *dirname(char *path) {
    int n;
    if (!path || !path[0]) return ".";
    n = trim_slashes(path);
    while (n > 0 && path[n - 1] != '/') n--;
    if (!n) return ".";
    while (n > 1 && path[n - 1] == '/') n--;
    path[n] = 0;
    return path;
}

size_t strlcpy(char *dst, const char *src, size_t capacity) {
    size_t i;
    i = 0;
    if (capacity > 0) {
        while (i < capacity - 1 && src[i]) {
            dst[i] = src[i];
            i++;
        }
        dst[i] = 0;
    }
    return strlen(src);
}

size_t strlcat(char *dst, const char *src, size_t capacity) {
    size_t n;
    n = strnlen(dst, capacity);
    if (n == capacity) return n + strlen(src);
    return n + strlcpy(dst + n, src, capacity - n);
}

char *strsep(char **cursor, const char *separators) {
    char *start, *p;
    start = *cursor;
    if (!start) return 0;
    p = start;
    while (*p && !strchr(separators, *p)) p++;
    if (*p) {
        *p = 0;
        *cursor = p + 1;
    } else {
        *cursor = 0;
    }
    return start;
}

char *strcasestr(const char *text, const char *needle) {
    size_t length;
    length = strlen(needle);
    if (!length) return (char *)text;
    while (*text) {
        if (!strncasecmp(text, needle, length)) return (char *)text;
        text++;
    }
    return 0;
}
