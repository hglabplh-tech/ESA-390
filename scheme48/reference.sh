#!/bin/sh
# Run only in a fresh extraction. Never modify the caller's source tree.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
archive=$1
out=$2
test "$(shasum -a 256 "$archive" | cut -d' ' -f1)" = 6ef5a9f3fca14110b0f831b45801d11f9bdfb6799d976aa12e4f8809daf3904c
mkdir "$out"
tar xzf "$archive" -C "$out" --strip-components=1
cd "$out"
./configure CFLAGS=-O0
make vm
make image
sh "$here/rebuild.sh"
