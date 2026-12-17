package io.legado.app.ui.book.read.ink

import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString
import splitties.init.appCtx

/**
 * D20 阅读设置簇本地偏好键（ink 面自留桩口）。
 *
 * 边界：本批不动 `constant/PreferKey` 既有键族；下列键只服务 ink 阅读壳的模式 / 主题 /
 * 计时 / 目标壳层状态，读写经控制器灌入的偏好端口（[D20PrefsPort] / Context 偏好扩展）。
 * 键名前缀 `inkD20.` 与旧面键族隔离，老用户旧偏好不被覆盖。
 */
internal object D20PrefKeys {

    /** 古今排版模式开关：`true` = 现代横排，缺省 / 缺失回落古籍竖排。 */
    const val MODERN_HORIZONTAL_ENABLED = "inkD20.modernHorizontalEnabled"

    /** 阅读主题档位名（[ReaderTheme.label]）；非法值由主题状态回落纸白。 */
    const val MODERN_HORIZONTAL_THEME = "inkD20.modernHorizontalTheme"

    /**
     * 卷轴模式开关（§3.4，可选支线）：`true` = 横向长卷卷轴模式；缺省 / 缺失回落 `false`（竖排）。
     */
    const val SCROLL_MODE_ENABLED = "inkD20.scrollModeEnabled"

    /**
     * 烛光观感三参数裸串（`e1,b600,w500,v500,g250`，见 `CandlelightTuning.encode`）。
     * 缺失 / 认不出回落 `CandlelightTuning.DEFAULT`（= 旧写死常量那一组，观感不跳变）。
     */
    const val CANDLELIGHT_PARAMS = "inkD20.candlelightParams"

    /**
     * 烛光环境光档（`FIXED` / `ADAPTIVE`，见 `CandlelightAmbience`）；缺失 / 认不出回落 FIXED。
     * 环境亮度本身（0..1）**不落盘** —— 它是环境量，每次进阅读页由宿主现读系统亮度重新喂。
     */
    const val CANDLELIGHT_AMBIENCE = "inkD20.candlelightAmbience"

    // ── 阅读底色预设（X63）：四套成体系纸 / 墨 / 金 / 次阶；值为 [D20ThemePreset.id] ──

    /** 阅读底色预设 id；缺失 / 空白 / 未登记值由 [D20ThemePresets.byId] 回落默认预设。 */
    const val THEME_PRESET_ID = "inkD20.themePresetId"

    // ── 阅读计时快照（自然周锚点 / 本周分钟 / 本周天数 / 今日分钟 / 最近阅读日） ──

    const val TIMER_WEEK_START = "inkD20.readTimerWeekStart"
    const val TIMER_WEEK_MINUTES = "inkD20.readTimerWeekMinutes"
    const val TIMER_WEEK_DAYS = "inkD20.readTimerWeekDays"
    const val TIMER_TODAY_MINUTES = "inkD20.readTimerTodayMinutes"
    const val TIMER_LAST_READ_DAY = "inkD20.readTimerLastReadDay"

    // ── 阅读目标：每日分钟数 / 每周达标天数；0 = 未设置 ──

    const val GOAL_DAILY_MINUTES = "inkD20.readGoalDailyMinutes"
    const val GOAL_WEEKLY_DAYS = "inkD20.readGoalWeeklyDays"
}

/**
 * D20 底色预设持久化桩口（X63）：单键字符串读写，对照 [io.legado.app.audio.SfxModePrefStore]
 * 范式（偏好键单源，底栏 / 面板 / 渲染只订阅同一位，不各自缓存第二份）。
 *
 * 边界：本适配器只做持久化读写，不持有 Compose 状态；键缺失 / 空白 / 损坏串不在此抛异常，
 * 由注册表 [D20ThemePresets.byId] 兜底默认预设。
 */
internal object D20PresetPrefStore {

    /** 持久化键位；与既有夜档 / 旧横排背景串各自独立，不共用一个偏好。 */
    const val PREF_KEY: String = D20PrefKeys.THEME_PRESET_ID

    /** 读预设 id；null / 空白回落默认预设 id。 */
    fun readPresetId(): String =
        // 为什么兜 runCatching：截图帧 / 纯 JVM 单测不起 Application 进程，splitties appCtx 未初始化，
        // 直读偏好即 NPE（对照 SfxModePrefStore 同款兜底）；读失败回落默认预设，控制器单例 clinit 不崩。
        // 适用条件：真机 appCtx 恒可用，兜底只在无壳环境生效，生产偏好读取口径不变。
        runCatching {
            appCtx.getPrefString(PREF_KEY, D20ThemePresets.DEFAULT.id)
                .orEmpty()
                .takeIf { it.isNotBlank() }
                ?: D20ThemePresets.DEFAULT.id
        }.getOrDefault(D20ThemePresets.DEFAULT.id)

    /** 落盘预设 id；空串 / 空白不写，保留旧偏好值。 */
    fun writePresetId(id: String) {
        if (id.isBlank()) return
        // 同款兜底：无壳环境写偏好失败静默跳过，不把控制器选择拖成崩溃。
        runCatching { appCtx.putPrefString(PREF_KEY, id) }
    }
}
