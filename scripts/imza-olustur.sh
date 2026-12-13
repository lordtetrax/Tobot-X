#!/usr/bin/env bash
# Bir KEZ çalıştır:  bash scripts/imza-olustur.sh
# Dosyalar depo dışında (~/x-imza) oluşur; depoya asla eklenmez.
set -euo pipefail
DIR="$HOME/x-imza"
if [ -e "$DIR/x.p12" ]; then
  echo "İmza anahtarı zaten var: $DIR (üzerine yazılmadı)"
  exit 0
fi
mkdir -p "$DIR"
chmod 700 "$DIR"
PASS="$(openssl rand -hex 24)"
X_PASS="$PASS" keytool -genkeypair -keystore "$DIR/x.p12" -storetype PKCS12 \
  -alias x -keyalg RSA -keysize 3072 -validity 10000 \
  -storepass:env X_PASS -keypass:env X_PASS -dname "CN=X"
base64 -w0 "$DIR/x.p12" > "$DIR/KEYSTORE_BASE64.txt"
printf '%s' "$PASS" > "$DIR/KEYSTORE_PASSWORD.txt"
echo
echo "Hazır. Bu iki dosyanın içeriğini GitHub secret olarak ekle (adları aynen böyle):"
echo "  KEYSTORE_BASE64   <-  $DIR/KEYSTORE_BASE64.txt"
echo "  KEYSTORE_PASSWORD <-  $DIR/KEYSTORE_PASSWORD.txt"
echo "Üç dosyanın (x.p12 dahil) güvenli bir yedeğini al. Kimseyle paylaşma."
