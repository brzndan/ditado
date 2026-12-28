set -e
cd "$(dirname "$0")"
J=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf out; mkdir -p out/classes out/gen
aapt2 compile --dir res -o out/res.zip
aapt2 link -o out/base.apk -I $J --manifest AndroidManifest.xml out/res.zip
javac -nowarn --release 8 -encoding UTF-8 -cp $J -d out/classes src/br/daniel/ditado/*.java
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
(cd out && zip -q base.apk classes.dex)
zipalign -f 4 out/base.apk out/aligned.apk
KS="${DITADO_KS:-$HOME/.ditado/release.keystore}"
[ -f "$KS" ] || { echo "Falta a chave de assinatura em $KS" >&2; exit 1; }
: "${DITADO_PASS:?defina DITADO_PASS com a senha da chave}"
apksigner sign --ks "$KS" --ks-pass env:DITADO_PASS --out out/Ditado.apk out/aligned.apk
apksigner verify --min-sdk-version 26 out/Ditado.apk
