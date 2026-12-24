#!/bin/sh
# Gradleを使わず、Android SDKツールだけでAPKを作るスクリプト。
#
# 用語ガイド:
# - aapt2: マニフェストをAPK用にリンクするSDKツール。
# - d8: Javaの.classファイルをAndroid用のclasses.dexへ変換するツール。
# - zipalign: APK内のファイル配置を揃えるツール。
# - apksigner: APKへ署名するツール。
#
# 前提:
# - Android SDK (platforms;android-35、build-tools;35.0.0) が
#   $ANDROID_HOME (既定 ~/Android/sdk) にあること。
# - JDK 17 が JAVA_HOME か ~/tools/jdk17 か PATH で使えること。
# - curl と unzip があること (Shizuku APIライブラリの取得に使う)。
# - 署名鍵を環境変数で渡すこと:
#     SIGNING_KEYSTORE: keystoreファイルのパス
#     SIGNING_KEYSTORE_PASSWORD_FILE: パスワードを書いたファイルのパス

set -eu

version_name="1.1.0"
version_code="6"
shizuku_version="13.1.5"
min_sdk_version="28"
target_sdk_version="35"

project_dir=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
android_home="${ANDROID_HOME:-$HOME/Android/sdk}"
build_tools_dir="$android_home/build-tools/35.0.0"
android_jar="$android_home/platforms/android-35/android.jar"
work_dir="$project_dir/build/manual"
output_apk="$project_dir/RefreshRateTuner_v${version_name}.apk"
package_path="jp/masamasa1029/refreshratetuner"

if [ -n "${JAVA_HOME:-}" ]; then
    java_bin_dir="$JAVA_HOME/bin"
elif [ -x "$HOME/tools/jdk17/bin/javac" ]; then
    java_bin_dir="$HOME/tools/jdk17/bin"
else
    java_bin_dir=""
fi
javac_command="${java_bin_dir:+$java_bin_dir/}javac"
if [ -n "$java_bin_dir" ]; then
    JAVA_HOME=$(dirname -- "$java_bin_dir")
    export JAVA_HOME
    PATH="$java_bin_dir:$PATH"
    export PATH
fi

# Shizuku APIライブラリをMaven Centralから取得し、SHA-256を照合する。
# 取得済みのものは build/libs に置いて再利用する。
libs_dir="$project_dir/build/libs"
mkdir -p "$libs_dir"
fetch_shizuku_aar() {
    artifact_name="$1"
    expected_sha256="$2"
    aar_file="$libs_dir/${artifact_name}-${shizuku_version}.aar"
    if [ ! -f "$aar_file" ]; then
        echo "Shizuku ${artifact_name} ${shizuku_version} を取得しています..."
        curl -fL --max-time 300 -o "$aar_file" \
            "https://repo1.maven.org/maven2/dev/rikka/shizuku/${artifact_name}/${shizuku_version}/${artifact_name}-${shizuku_version}.aar"
    fi
    echo "${expected_sha256}  ${aar_file}" | sha256sum -c - >/dev/null
}
fetch_shizuku_aar api \
    4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b
fetch_shizuku_aar provider \
    b0f18cd9812464ec171c53cac93a819fe411718a3965c311f01eb4de265381b3
fetch_shizuku_aar aidl \
    33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963
fetch_shizuku_aar shared \
    4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635

# 前回の生成物が残っていると古いクラスが混ざるため、毎回作り直す。
rm -rf "$work_dir"
mkdir -p "$work_dir/classes" "$work_dir/dex" "$work_dir/gen" \
    "$work_dir/shizuku"

# AARの中のclasses.jarだけを取り出して使う。
shizuku_jars=""
for artifact_name in api provider aidl shared; do
    jar_file="$work_dir/shizuku/${artifact_name}.jar"
    unzip -p "$libs_dir/${artifact_name}-${shizuku_version}.aar" \
        classes.jar > "$jar_file"
    shizuku_jars="${shizuku_jars:+$shizuku_jars:}$jar_file"
done

# ソースのマニフェストにはpackage属性が無いため、一時コピーへ足す。
sed 's|<manifest |<manifest package="jp.masamasa1029.refreshratetuner" |' \
    "$project_dir/app/src/main/AndroidManifest.xml" \
    > "$work_dir/AndroidManifest.xml"

mkdir -p "$work_dir/res-compiled"
"$build_tools_dir/aapt2" compile \
    --dir "$project_dir/app/src/main/res" \
    -o "$work_dir/res-compiled"

"$build_tools_dir/aapt2" link \
    -o "$work_dir/unsigned.apk" \
    -I "$android_jar" \
    "$work_dir"/res-compiled/*.flat \
    --manifest "$work_dir/AndroidManifest.xml" \
    --min-sdk-version "$min_sdk_version" \
    --target-sdk-version "$target_sdk_version" \
    --version-code "$version_code" \
    --version-name "$version_name"

# ShizukuのUserServiceとの窓口 (AIDL) からJavaコードを生成する。
"$build_tools_dir/aidl" \
    -I"$project_dir/app/src/main/aidl" \
    -o"$work_dir/gen" \
    "$project_dir/app/src/main/aidl/$package_path/IRefreshRateService.aidl"

"$javac_command" -encoding UTF-8 -source 17 -target 17 \
    -cp "$android_jar:$shizuku_jars" \
    -d "$work_dir/classes" \
    "$project_dir"/app/src/main/java/$package_path/*.java \
    "$work_dir/gen/$package_path/IRefreshRateService.java"

# shellcheck disable=SC2046
"$build_tools_dir/d8" --lib "$android_jar" \
    --output "$work_dir/dex" \
    $(find "$work_dir/classes" -name '*.class') \
    "$work_dir"/shizuku/*.jar

(cd "$work_dir" && zip -j unsigned.apk dex/classes.dex >/dev/null)

"$build_tools_dir/zipalign" -f 4 \
    "$work_dir/unsigned.apk" "$work_dir/aligned.apk"

"$build_tools_dir/apksigner" sign \
    --ks "$SIGNING_KEYSTORE" \
    --ks-pass "file:$SIGNING_KEYSTORE_PASSWORD_FILE" \
    --out "$output_apk" \
    "$work_dir/aligned.apk"

echo "作成しました: $output_apk"
