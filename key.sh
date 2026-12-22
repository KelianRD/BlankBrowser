set -eu
umask 077
dir="$HOME/.blank"
mkdir -p "$dir"
if [ ! -e "$dir/update.p12" ]; then
 openssl rand -hex 32 > "$dir/password"
 keytool -genkeypair -alias blank -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=Blank Browser" -keystore "$dir/update.p12" -storepass:file "$dir/password"
fi
