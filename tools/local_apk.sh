#!/usr/bin/env bash
# Builds and signs the APK without Google's SDK, from Maven Central and Ubuntu packages (aapt, dalvik-exchange, zipalign, apksigner).
# The resource packer knows Android 6's names, so the few newer manifest attributes are dropped here.
# Usage: local_apk.sh LIBS_DIR OUT.apk BUILD_NUMBER [debug]   Signing: SIGN_DIR holds star-ripper.jks and passphrase.txt
set -euo pipefail
L=$1; OUT=$2; N=$3; DEBUG=${4:-}; ROOT=$(cd "$(dirname "$0")/.." && pwd); T=$(mktemp -d)
V=$(sed -n 's/gdxVersion=//p' "$ROOT/gradle.properties"); C=~/.gradle/caches/modules-2/files-2.1; KV=2.2.21
jar() { find "$C/$1/$2" -name "$2-$3.jar" | head -1; }
ALL=$(ls "$L"/android-all-*.jar); BACK=$L/aar-$V/classes.jar
GDX=$(jar com.badlogicgames.gdx gdx "$V"); FT=$(jar com.badlogicgames.gdx gdx-freetype "$V"); STD=$(jar org.jetbrains.kotlin kotlin-stdlib $KV)
JNI=$(find "$C/com.badlogicgames.gdx/gdx-jnigen-loader" -name '*.jar' ! -name '*sources*' | head -1)
KC=$(find "$C/org.jetbrains.kotlin" "$C/org.jetbrains.kotlinx" "$C/org.jetbrains" -name '*.jar' 2>/dev/null | grep -E "kotlin-compiler-embeddable-$KV|kotlin-stdlib-$KV|kotlin-script-runtime-$KV|kotlin-reflect|kotlin-daemon-embeddable-$KV|kotlinx-coroutines-core-jvm|trove4j|annotations-13" | tr '\n' ':')
PKG=com.uruj.starripper; [ -n "$DEBUG" ] && ID=$PKG.debug || ID=$PKG
mkdir -p "$T"/{gen,cls,apk/lib,assets}
cat > "$T/gen/BuildConfig.kt" <<K
package $PKG
object BuildConfig { const val DEBUG = $([ -n "$DEBUG" ] && echo true || echo false); const val VERSION_NAME = "0.1.$N" }
K
cp "$BACK" "$T/back.jar"; zip -qd "$T/back.jar" "com/badlogic/gdx/backends/android/keyboardheight/AndroidXKeyboardHeightProvider*" "com/badlogic/gdx/backends/android/AndroidFragmentApplication*"; BACK=$T/back.jar
java -Xmx2g -cp "$KC" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -Xjdk-release=8 -jvm-target 1.8 -Xlambdas=class -Xsam-conversions=class -Xstring-concat=inline -nowarn \
  -cp "$STD:$GDX:$FT:$BACK:$ALL" -d "$T/cls" "$ROOT/core/src/main/kotlin" "$ROOT/android/src/main/kotlin" "$ROOT/tools/no_androidx" "$T/gen" 2>&1 | grep -v "JAVA_TOOL" || true
[ -f "$T/cls/com/uruj/starripper/android/MainActivity.class" ]
cp "$STD" "$T/std.jar"; zip -qd "$T/std.jar" "META-INF/*"
dalvik-exchange --dex --min-sdk-version=26 --output="$T/apk/classes.dex" "$T/cls" "$T/std.jar" "$GDX" "$FT" "$BACK" $JNI 2>&1 | grep -vE "JAVA_TOOL|^$" || true
[ -f "$T/apk/classes.dex" ]
sed -e '/android:appCategory/d' -e 's/|density"/"/' -e "s/\${applicationId}/$ID/g" -e "s/android:name=\"\.android/android:name=\"$PKG.android/g" -e "s#<manifest #<manifest package=\"$ID\" android:versionCode=\"$N\" android:versionName=\"0.1.$N\" #" \
    -e "s#<application#<uses-sdk android:minSdkVersion=\"26\" android:targetSdkVersion=\"35\" />\n    <application android:extractNativeLibs=\"true\" $([ -n "$DEBUG" ] && echo 'android:debuggable=\"true\"')#" "$ROOT/android/src/main/AndroidManifest.xml" > "$T/AndroidManifest.xml"
aapt package -f -M "$T/AndroidManifest.xml" -S "$ROOT/android/src/main/res" -A "$ROOT/assets" -I "${FRAMEWORK:-/usr/lib/android-sdk/platforms/android-23/android.jar}" -F "$T/base.apk" -0 sra -0 ttf -0 arsc
for a in arm64-v8a armeabi-v7a x86_64; do mkdir -p "$T/apk/lib/$a"; for j in gdx-platform gdx-freetype-platform; do unzip -qoj "$L/$j-$V-natives-$a.jar" '*.so' -d "$T/apk/lib/$a"; done; done
(cd "$T/apk" && zip -qr "$T/base.apk" classes.dex lib)
zipalign -f 4 "$T/base.apk" "$T/aligned.apk"
apksigner sign --ks "$SIGN_DIR/star-ripper.jks" --ks-key-alias starripper --ks-pass "file:$SIGN_DIR/passphrase.txt" --min-sdk-version 26 --out "$OUT" "$T/aligned.apk" 2>&1 | grep -v JAVA_TOOL || true
apksigner verify --min-sdk-version 26 --print-certs "$OUT" 2>/dev/null | grep -E "SHA-256|Verif" || true
ls -la "$OUT"; rm -r "$T"
