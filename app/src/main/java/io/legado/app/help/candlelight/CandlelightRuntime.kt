package io.legado.app.help.candlelight

/**
 * 烛光渐变运行时状态镜像（纯 Kotlin，零 Android / Compose 依赖，可单测手推）。
 *
 * 口径（patch188 生命周期 / 主题接线）：
 * - 有效开关 = 主题档位允许（纸白 / 护眼）且用户手动开关开启；暗色 / 纯黑强制关闭；
 * - 强度档位百分制 0..100；越界 / 坏值回落 [CandlelightGradient.DEFAULT_INTENSITY_PERCENT]；
 * - 前后台标记随进程级监听同步；烛光为纯渲染层，后台不释放资产，仅记录标记；
 * - 未同步前的缺省口径：主题允许、手动关、缺省强度档。
 */
object CandlelightRuntime {

    @Volatile
    private var manualSwitch = false

    @Volatile
    private var themeAllows = true

    @Volatile
    private var intensityPercent = CandlelightGradient.DEFAULT_INTENSITY_PERCENT

    @Volatile
    private var foreground = true

    /** 有效烛光开关：主题允许且手动开启。 */
    val effectiveEnabled: Boolean get() = themeAllows && manualSwitch

    /** 强度档位（百分制 0..100，已钳制 / 回落缺省）。 */
    val intensityPercent: Int get() = intensityPercent

    /** 当前是否处于前台。 */
    val isForeground: Boolean get() = foreground

    /** 主题档位是否允许烛光（纸白 / 护眼 true，暗色 / 纯黑 false）。 */
    val themeAllowsCandlelight: Boolean get() = themeAllows

    /**
     * 同步运行时状态。
     * @param manualSwitch 用户手动开关（SP `candlelightEnabled`）。
     * @param themeAllows 当前主题档位是否允许烛光（`ReaderTheme.candlelight`）。
     * @param intensityPercent 强度档位百分制；越界回落缺省 60。
     */
    fun sync(manualSwitch: Boolean, themeAllows: Boolean, intensityPercent: Int) {
        this.manualSwitch = manualSwitch
        this.themeAllows = themeAllows
        this.intensityPercent = normalizeIntensity(intensityPercent)
    }

    /** 生命周期：进入前台。 */
    fun onForeground() {
        foreground = true
    }

    /** 生命周期：退到后台。 */
    fun onBackground() {
        foreground = false
    }

    /** 测试 / 桥接复位：回到缺省口径。 */
    fun reset() {
        manualSwitch = false
        themeAllows = true
        intensityPercent = CandlelightGradient.DEFAULT_INTENSITY_PERCENT
        foreground = true
    }

    private fun normalizeIntensity(raw: Int): Int =
        if (raw in 0..100) raw else CandlelightGradient.DEFAULT_INTENSITY_PERCENT
}
