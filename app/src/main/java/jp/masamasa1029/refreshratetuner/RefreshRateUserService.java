package jp.masamasa1029.refreshratetuner;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Shizukuが起動する特権プロセス側で動く処理。
 *
 * このクラスのコードはアプリ本体ではなく、Shizukuが用意した
 * shellまたはroot権限のプロセスで実行される。そのため、
 * 通常アプリでは弾かれる settings コマンドでの書き込みが通る。
 * 画面や通常のAndroid APIはここでは使わない。
 */
public class RefreshRateUserService extends IRefreshRateService.Stub {

    /** Shizukuの作法で、Contextを受け取るコンストラクタが要る。 */
    public RefreshRateUserService(Context context) {
    }

    /** 上限と下限をsettingsコマンドで書き込み、終了コードを返す。 */
    @Override
    public int setRefreshRates(float peakRate, float minRate) {
        int peakExitCode = putSystemSetting("peak_refresh_rate", peakRate);
        if (peakExitCode != 0) {
            return peakExitCode;
        }
        return putSystemSetting("min_refresh_rate", minRate);
    }

    /** settings put system を1件実行して、終了コードを返す。 */
    private int putSystemSetting(String settingKey, float rate) {
        try {
            Process process = new ProcessBuilder(
                    "settings", "put", "system", settingKey,
                    String.format(Locale.US, "%s", rate))
                    .redirectErrorStream(true)
                    .start();
            // 出力を読み切らないと、コマンド側が詰まることがある。
            try (InputStream inputStream = process.getInputStream()) {
                ByteArrayOutputStream outputBuffer =
                        new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int readLength;
                while ((readLength = inputStream.read(chunk)) != -1) {
                    outputBuffer.write(chunk, 0, readLength);
                }
                outputBuffer.toString(StandardCharsets.UTF_8.name());
            }
            return process.waitFor();
        } catch (Exception exception) {
            return -1;
        }
    }

    /** Shizukuから切り離されたら、プロセスごと終わる。 */
    @Override
    public void destroy() {
        System.exit(0);
    }
}
