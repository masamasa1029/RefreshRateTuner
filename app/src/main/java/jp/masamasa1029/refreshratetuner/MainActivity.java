package jp.masamasa1029.refreshratetuner;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

import rikka.shizuku.Shizuku;

/**
 * 画面リフレッシュレートの上限と下限を設定するアプリ。
 *
 * 用語ガイド:
 * - peak_refresh_rate: リフレッシュレートの上限 (Hz)
 * - min_refresh_rate: リフレッシュレートの下限 (Hz)
 *
 * 両キーともSystem設定として読まれるが、Settings.System APIでは
 * Secureへ移されたキーとして弾かれるため、特権経由でsettings
 * コマンドから書く。Shizukuの許可が出ていればShizukuを、
 * 無ければrootを使う。
 */
public class MainActivity extends Activity {

    /** 設定キーと表示名の組。 */
    private static final String[][] REFRESH_SETTINGS = {
            {"peak_refresh_rate", "peak_refresh_rate"},
            {"min_refresh_rate", "min_refresh_rate"},
    };

    /** スライダーの最大値 (Hz)。 */
    private static final int SLIDER_MAX = 120;

    private static final int SHIZUKU_PERMISSION_REQUEST_CODE = 1;

    private final SeekBar[] refreshSliders = new SeekBar[REFRESH_SETTINGS.length];
    private final TextView[] refreshLabels = new TextView[REFRESH_SETTINGS.length];
    private TextView privilegeStatusLabel;
    private Button shizukuPermissionButton;

    /** 画面を作り、現在値をスライダーへ反映する。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        int paddingPixels = (int) (24 * getResources().getDisplayMetrics().density);
        // Android 15以降は画面がバーの裏まで広がるため、
        // バーの高さ分を余白へ足す。
        rootLayout.setPadding(
                paddingPixels, paddingPixels, paddingPixels, paddingPixels);
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            rootLayout.setOnApplyWindowInsetsListener((view, windowInsets) -> {
                android.graphics.Insets systemBarInsets =
                        windowInsets.getInsets(
                                android.view.WindowInsets.Type.systemBars());
                view.setPadding(
                        paddingPixels + systemBarInsets.left,
                        paddingPixels + systemBarInsets.top,
                        paddingPixels + systemBarInsets.right,
                        paddingPixels + systemBarInsets.bottom);
                return windowInsets;
            });
        }

        TextView titleLabel = new TextView(this);
        titleLabel.setText("リフレッシュレート (Hz)");
        titleLabel.setTextSize(20);
        rootLayout.addView(titleLabel);

        for (int index = 0; index < REFRESH_SETTINGS.length; index++) {
            final int settingIndex = index;
            refreshLabels[index] = new TextView(this);
            refreshLabels[index].setTextSize(16);
            rootLayout.addView(refreshLabels[index]);

            refreshSliders[index] = new SeekBar(this);
            refreshSliders[index].setMax(SLIDER_MAX);
            refreshSliders[index].setOnSeekBarChangeListener(
                    new SeekBar.OnSeekBarChangeListener() {
                        @Override
                        public void onProgressChanged(SeekBar seekBar, int progress,
                                                      boolean fromUser) {
                            updateLabel(settingIndex);
                        }

                        @Override
                        public void onStartTrackingTouch(SeekBar seekBar) {
                        }

                        @Override
                        public void onStopTrackingTouch(SeekBar seekBar) {
                            applyRefreshRates();
                        }
                    });
            rootLayout.addView(refreshSliders[index]);
        }

        LinearLayout.LayoutParams buttonSpacing = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonSpacing.topMargin = paddingPixels / 2;

        Button fixed60Button = new Button(this);
        fixed60Button.setText("60Hz固定にする");
        fixed60Button.setOnClickListener(view -> setBothRates(60));
        fixed60Button.setLayoutParams(buttonSpacing);
        rootLayout.addView(fixed60Button);

        Button fixed120Button = new Button(this);
        fixed120Button.setText("120Hz固定にする");
        fixed120Button.setOnClickListener(view -> setBothRates(120));
        fixed120Button.setLayoutParams(buttonSpacing);
        rootLayout.addView(fixed120Button);

        Button reloadButton = new Button(this);
        reloadButton.setText("再読み込み");
        reloadButton.setOnClickListener(view -> loadCurrentRates());
        reloadButton.setLayoutParams(buttonSpacing);
        rootLayout.addView(reloadButton);

        privilegeStatusLabel = new TextView(this);
        privilegeStatusLabel.setTextSize(14);
        privilegeStatusLabel.setLayoutParams(buttonSpacing);
        rootLayout.addView(privilegeStatusLabel);

        shizukuPermissionButton = new Button(this);
        shizukuPermissionButton.setText("Shizukuの許可を求める");
        shizukuPermissionButton.setOnClickListener(view ->
                ShizukuWrite.requestPermission(
                        SHIZUKU_PERMISSION_REQUEST_CODE));
        shizukuPermissionButton.setLayoutParams(buttonSpacing);
        shizukuPermissionButton.setVisibility(View.GONE);
        rootLayout.addView(shizukuPermissionButton);

        // Shizukuの許可結果と、起動・停止を画面へ反映する。
        Shizuku.addRequestPermissionResultListener(
                shizukuPermissionResultListener);
        Shizuku.addBinderReceivedListenerSticky(
                shizukuBinderReceivedListener);
        Shizuku.addBinderDeadListener(shizukuBinderDeadListener);

        setContentView(rootLayout);
        loadCurrentRates();
        updatePrivilegeStatus();
    }

    /** Shizukuの許可結果を受け取る。 */
    private final Shizuku.OnRequestPermissionResultListener
            shizukuPermissionResultListener = (requestCode, grantResult) -> {
        if (requestCode != SHIZUKU_PERMISSION_REQUEST_CODE) {
            return;
        }
        runOnUiThread(() -> {
            updatePrivilegeStatus();
            Toast.makeText(this,
                    grantResult == PackageManager.PERMISSION_GRANTED
                            ? "Shizukuの許可が出たよ"
                            : "Shizukuの許可が出なかったよ",
                    Toast.LENGTH_SHORT).show();
        });
    };

    /** Shizukuが起動したら状態表示を更新する。 */
    private final Shizuku.OnBinderReceivedListener
            shizukuBinderReceivedListener =
            () -> runOnUiThread(this::updatePrivilegeStatus);

    /** Shizukuが止まったら状態表示を更新する。 */
    private final Shizuku.OnBinderDeadListener shizukuBinderDeadListener =
            () -> runOnUiThread(this::updatePrivilegeStatus);

    /** 画面を閉じるときにShizukuのリスナーを外す。 */
    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(
                shizukuPermissionResultListener);
        Shizuku.removeBinderReceivedListener(
                shizukuBinderReceivedListener);
        Shizuku.removeBinderDeadListener(shizukuBinderDeadListener);
        super.onDestroy();
    }

    /** rootとShizukuのどちらで書き込むかを表示する。 */
    private void updatePrivilegeStatus() {
        if (privilegeStatusLabel == null) {
            return;
        }
        if (ShizukuWrite.isGranted()) {
            privilegeStatusLabel.setText("書き込み方法: Shizuku（許可済み）");
            shizukuPermissionButton.setVisibility(View.GONE);
        } else if (ShizukuWrite.isAvailable()) {
            privilegeStatusLabel.setText(
                    "書き込み方法: root（Shizukuは未許可）");
            shizukuPermissionButton.setVisibility(View.VISIBLE);
        } else {
            privilegeStatusLabel.setText(
                    "書き込み方法: root（Shizukuは起動していない）");
            shizukuPermissionButton.setVisibility(View.GONE);
        }
    }

    /** 画面へ戻るたびに現在値を読み直す。 */
    @Override
    protected void onResume() {
        super.onResume();
        if (refreshSliders[0] != null) {
            loadCurrentRates();
            updatePrivilegeStatus();
        }
    }

    /** 現在の設定値を読み、スライダーとラベルへ反映する。 */
    private void loadCurrentRates() {
        for (int index = 0; index < REFRESH_SETTINGS.length; index++) {
            float currentRate = Settings.System.getFloat(
                    getContentResolver(), REFRESH_SETTINGS[index][0], 60.0f);
            int progress = Math.round(currentRate);
            refreshSliders[index].setProgress(
                    Math.max(0, Math.min(SLIDER_MAX, progress)));
            updateLabel(index);
        }
    }

    /** ラベルへ現在のスライダー値を表示する。 */
    private void updateLabel(int settingIndex) {
        refreshLabels[settingIndex].setText(
                REFRESH_SETTINGS[settingIndex][1] + ": "
                        + refreshSliders[settingIndex].getProgress() + "Hz");
    }

    /** 上限と下限を同じ値に揃えて固定する。 */
    private void setBothRates(int rateHz) {
        for (int index = 0; index < REFRESH_SETTINGS.length; index++) {
            refreshSliders[index].setProgress(rateHz);
        }
        applyRefreshRates();
    }

    /** スライダーの値を特権経由でSystem設定へ書き込む。 */
    private void applyRefreshRates() {
        float peakRate = refreshSliders[0].getProgress();
        float minRate = refreshSliders[1].getProgress();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Exception failure = null;
            boolean shizukuGranted = ShizukuWrite.isGranted();
            if (shizukuGranted) {
                try {
                    ShizukuWrite.setRefreshRates(this, peakRate, minRate);
                } catch (Exception exception) {
                    failure = exception;
                }
            }
            if (failure != null || !shizukuGranted) {
                try {
                    writeViaRoot(peakRate, minRate);
                    failure = null;
                } catch (Exception exception) {
                    if (failure == null) {
                        failure = exception;
                    }
                }
            }
            if (failure != null) {
                mainHandler.post(() -> Toast.makeText(this,
                        "書き込めなかったよ。rootかShizukuの許可を確認してね",
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    /** root経由で上限と下限を書き込む。 */
    private void writeViaRoot(float peakRate, float minRate)
            throws Exception {
        String command = String.format(Locale.US,
                "settings put system peak_refresh_rate %s"
                        + " && settings put system min_refresh_rate %s",
                peakRate, minRate);
        Process process = Runtime.getRuntime().exec(
                new String[]{"su", "-c", command});
        if (process.waitFor() != 0) {
            throw new SecurityException("su settings failed");
        }
    }
}
