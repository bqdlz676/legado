package io.legado.app.ui.book.read.ink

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
     * 烛光观感三参数裸串（`e1,b600,w500,v500,g250`，见 `CandlelightTuning.encode`）。
     * 缺失 / 认不出回落 `CandlelightTuning.DEFAULT`（= 旧写死常量那一组，观感不跳变）。
     */
    const val CANDLELIGHT_PARAMS = "inkD20.candlelightParams"

    /**
     * 烛光环境光档（`FIXED` / `ADAPTIVE`，见 `CandlelightAmbience`）；缺失 / 认不出回落 FIXED。
     * 环境亮度本身（0..1）**不落盘** —— 它是环境量，每次进阅读页由宿主现读系统亮度重新喂。
     */
    const val CANDLELIGHT_AMBIENCE = "inkD20.candlelightAmbience"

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
