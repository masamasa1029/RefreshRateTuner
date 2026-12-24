# RefreshRateTuner v1.1.0

画面リフレッシュレートの上限 `peak_refresh_rate` と下限
`min_refresh_rate` を、スライダーで設定する小さな Android アプリ。
広告なし、ネットワーク通信なし。**root または Shizuku が必要**です。

- パッケージ名: `jp.masamasa1029.refreshratetuner`
- 言語: Java のみ (Kotlin 不使用)、依存は Shizuku API ライブラリのみ
- minSdk 28 (Android 9)、targetSdk / compileSdk 35 (Android 15)

## 使い方

1. アプリを開くと、上限・下限それぞれのスライダー (0〜120Hz) が出ます。
   スライダーを離した時点で設定が書き込まれます。
2. 「60Hz固定にする」「120Hz固定にする」ボタンで、上限と下限を
   同じ値にそろえることもできます。
3. Shizuku を使う場合は、Shizuku を起動した状態でアプリを開き、
   「Shizukuの許可を求める」から許可します。root を使う場合は、
   初回に root 許可の確認が出ます。どちらも無いと設定を書き込めません。

両キーとも System 設定として読まれますが、`Settings.System` API では
Secure へ移されたキーとして弾かれるため、特権経由で `settings`
コマンドから書いています。Shizuku の許可が出ていれば Shizuku を、
無ければ root を使います。

## インストール手順

APK は [Releases](https://github.com/masamasa1029/RefreshRateTuner/releases)
からダウンロードできます。固定の署名鍵で署名されているため、
更新インストールできます。Play ストア経由ではないので、
サイドロードで入れます。

1. Releases から `RefreshRateTuner_v1.1.0.apk` をダウンロードして
   端末にコピーする。
2. 端末で APK を開いてインストールする。
   初回は「不明なアプリのインストール」を許可する必要がある。

## 注意事項

- root も Shizuku も使えない端末では使えません。
- 設定キーの効き方は端末や ROM によって異なります。書き込めても
  実際のリフレッシュレートに反映されない場合があります。
- 上限を低く固定すると、スクロールの滑らかさと引き換えに
  消費電力を抑えられます。逆に下限を上げると常時高リフレッシュレートに
  なり、電池の減りが速くなります。
- Releases の APK は作者の固定鍵で署名されています。Play ストア経由の
  配布ではないため、インストール時に警告が出る場合があります。
  自分でビルドして配布する場合は、自分の署名鍵を使ってください
  (署名が違う APK は更新インストールできません)。

## ビルド方法

Java 単一画面アプリで、依存は Shizuku API ライブラリだけです。
Gradle を使わず、Android SDK ツールだけで APK を作る
`build-manual.sh` を使います (ライブラリは Maven Central から
取得して SHA-256 を照合します)。
署名鍵は環境変数 `SIGNING_KEYSTORE` と
`SIGNING_KEYSTORE_PASSWORD_FILE` で渡します。

GitHub Actions でもビルドできます。Actions タブ →「Build」→
「Run workflow」で、署名済み APK が Releases へ添付されます
(署名鍵はリポジトリの Secrets から復元します)。

## ライセンス

MIT License です。詳細は [LICENSE](LICENSE) を参照してください。
