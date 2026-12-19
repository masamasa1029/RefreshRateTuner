# RefreshRateTuner

画面リフレッシュレートの上限 `peak_refresh_rate` と下限
`min_refresh_rate` を、スライダーで設定する小さなアプリ。
60Hz固定、120Hz固定のボタン付き。

両キーともSystem設定として読まれるが、Settings.System APIでは
Secureへ移されたキーとして弾かれるため、root経由でsettings
コマンドから書く。初回にroot許可が必要。

## ビルド

依存ライブラリなしのJava単一画面アプリ。Gradleを使わず、
Android SDKツールだけでAPKを作る `build-manual.sh` を使う。
署名鍵は環境変数 `SIGNING_KEYSTORE` と
`SIGNING_KEYSTORE_PASSWORD_FILE` で渡す。

GitHub Actionsでもビルドできる。Actionsタブ →「Build」→
「Run workflow」で、署名済みAPKがReleasesへ添付される
(署名鍵はリポジトリのSecretsから復元する)。
