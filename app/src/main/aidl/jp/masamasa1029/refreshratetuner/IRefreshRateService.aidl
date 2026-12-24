// Shizuku経由で特権プロセス側に実行させる処理の窓口。
// 実体は RefreshRateUserService で、shellまたはrootの権限で動く。
package jp.masamasa1029.refreshratetuner;

interface IRefreshRateService {
    // 上限と下限を書き込んで、コマンドの終了コードを返す。
    int setRefreshRates(float peakRate, float minRate) = 1;

    // Shizukuの作法で、プロセス終了用にこの番号で宣言する。
    void destroy() = 16777114;
}
