package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * D20 阅读主题 · 壳层状态（交付 2 接线）。
 *
 * 持有当前主题档位 [ReaderTheme]；偏好持久化由宿主灌入 [onPersist] 回调，本类不碰
 * SharedPreferences。色板 / 烛光 / 暗角开关口径全部在基线 [ReaderTheme] 枚举内，
 * 状态层不另造色值。
 *
 * 兜底：档位名缺失 / 非法由 [ReaderTheme.byLabel] 回落纸白；状态层不另造色值。
 */
class D20ThemeState(
    initial: ReaderTheme,
    private val onPersist: (ReaderTheme) -> Unit = {},
) {
    var kind by mutableStateOf(initial)
        private set

    /** 当前主题实例（基线枚举自带色板与光影开关口径）。 */
    val theme: ReaderTheme get() = kind

    /** 切换档位并通知宿主落偏好。 */
    fun select(theme: ReaderTheme) {
        kind = theme
        onPersist(theme)
    }

    /** 由偏好裸串切换；非法值回落纸白，不抛异常。 */
    fun selectName(raw: String?) {
        select(ReaderTheme.byLabel(raw?.trim().orEmpty()))
    }
}
