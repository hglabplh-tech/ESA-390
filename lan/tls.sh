# Source in a launcher. Java reads an owner-only argument file without exposing passwords in ps.
tls_dir=${ESA3270_HOME:-"$HOME/.esa3270"}
for f in identity.p12 peers.p12 store.pass; do
  test -s "$tls_dir/$f" || { echo "Missing $tls_dir/$f" >&2;exit 1; }
done
tls_dir=$(cd "$tls_dir" && pwd -P)
case "$tls_dir" in *'"'*|*'\'*) echo 'Use a plain store path' >&2;exit 2;; esac
tls_pass=$(cat "$tls_dir/store.pass")
case "$tls_pass" in ''|*[!0-9a-f]*) exit 2;; esac
tls_args=$(mktemp "$tls_dir/java.XXXXXX")
trap 'rm -f "$tls_args"' EXIT
for pair in keyStore:identity.p12 trustStore:peers.p12;do
  printf '"-Djavax.net.ssl.%s=%s/%s"\n' "${pair%:*}" "$tls_dir" "${pair#*:}"
  printf '"-Djavax.net.ssl.%sPassword=%s"\n' "${pair%:*}" "$tls_pass"
done >"$tls_args"
echo '-Desa390.tls=true' >>"$tls_args"
unset tls_pass
