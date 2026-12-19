package jp.masamasa1029.refreshratetuner;

import android.app.Activity;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 画面リフレッシュレートの上限と下限を設定するアプリ。
 *
 * 用語ガイド:
 * - peak_refresh_rate: リフレッシュレートの上限 (Hz)
 * - min_refresh_rate: リフレッシュレートの下限 (Hz)
 *
 * 両キーともSystem設定として読まれるが、Settings.System APIでは
 * Secureへ移されたキーとして弾かれるため、root経由でsettings
 * コマンドから書く。初回にroot許可が必要。
 */
public class MainActivity extends Activity {

    /** 設定キーと表示名の組。 */
    private static final String[][] REFRESH_SETTINGS = {
            {"peak_refresh_rate", "peak_refresh_rate"},
            {"min_refresh_rate", "min_refresh_rate"},
    };

    /** スライダーの最大値 (Hz)。 */
    private static final int SLIDER_MAX = 120;

    private final SeekBar[] refreshSliders = new SeekBar[REFRESH_SETTINGS.length];
    private final TextView[] refreshLabels = new TextView[REFRESH_SETTINGS.length];

    /** 画面を作り、現在値をスライダーへ反映する。 */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        // Android 17のedge-to-edge表示で先頭項目が隠れないようにする。
        rootLayout.setFitsSystemWindows(true);
        int paddingPixels = (int) (24 * getResources().getDisplayMetrics().density);
        rootLayout.setPadding(paddingPixels, paddingPixels, paddingPixels, paddingPixels);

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
                            applyRefreshRate(settingIndex);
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

        setContentView(rootLayout);
        loadCurrentRates();
    }

    /** 画面へ戻るたびに現在値を読み直す。 */
    @Override
    protected void onResume() {
        super.onResume();
        if (refreshSliders[0] != null) {
            loadCurrentRates();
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
            applyRefreshRate(index);
        }
    }

    /** スライダーの値をroot経由でSystem設定へ書き込む。 */
    private void applyRefreshRate(int settingIndex) {
        float rate = refreshSliders[settingIndex].getProgress();
        try {
            Process process = Runtime.getRuntime().exec(new String[]{
                    "su", "-c",
                    "settings put system " + REFRESH_SETTINGS[settingIndex][0]
                            + " " + rate});
            if (process.waitFor() != 0) {
                throw new SecurityException("su settings failed");
            }
        } catch (Exception exception) {
            Toast.makeText(this,
                    "root許可が必要だよ",
                    Toast.LENGTH_LONG).show();
        }
    }
}
