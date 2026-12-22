package io.legado.app.core.font

/**
 * READ-FONT-01 字号七档 + 特大离散预设内核。
 *
 * 规格落点（§6.3 READ-FONT-01）：字号七档+特大；全界面联动（弹窗、Tab、书架标题、卡片、注释）；
 * 切换即时预览并锁滚动锚点；跨设备字体冲突提示；截断/换行规则；kill switch：字号层溢出按截断
 * 规则省略，不裁切按钮。
 *
 * 基线差距：设置页是整数 8..16 连续滑杆（0.8x–1.6x），无离散档位与特大档；本件把档位表、
 * 旧口径映射、锚点锁定与冲突提示收口为纯内核，UI 层按预设出档。
 *
 * 二阶影响：
 *  - 全界面倍率同源：书架标题 / 卡片 / 注释 / 弹窗都读同一倍率，不各写一套缩放；
 *  - 锁锚点：切换字号时保留当前阅读位置，不重建页面滚动位置；
 *  - 冲突提示：跨设备同步回来的倍率与本机档不一致时，提示以本机为准并可选择跟随。
 */
object FontScalePreset {

    /** 一档离散预设：倍率 + 展示名。 */
    data class Preset(
        val index: Int,
        val multiplier: Float,
        val label: String,
    )

    /**
     * 七档 + 特大（共 8 档）。
     * 倍率区间与既有 `AppContextWrapper` 夹取口径一致：0.8 ~ 1.6；特大档取区间上限。
     */
    val PRESETS: List<Preset> = listOf(
        Preset(0, 0.80f, "小"),
        Preset(1, 0.90f, "偏小"),
        Preset(2, 1.00f, "标准"),
        Preset(3, 1.10f, "偏大"),
        Preset(4, 1.22f, "大"),
        Preset(5, 1.35f, "很大"),
        Preset(6, 1.50f, "超大"),
        Preset(7, 1.60f, "特大"),
    )

    /** 倍率夹取下限（与既有配置口径一致）。 */
    const val MIN_MULTIPLIER = 0.80f

    /** 倍率夹取上限（特大档上限）。 */
    const val MAX_MULTIPLIER = 1.60f

    /** 旧口径滑杆下限（legacy int 8..16，单位 0.1x）。 */
    const val LEGACY_MIN = 8

    /** 旧口径滑杆上限。 */
    const val LEGACY_MAX = 16

    /**
     * 旧整数档位（8..16）映射到最近离散预设下标。
     * 旧值 = 倍率 × 10；超出区间先夹取再就近落档。
     */
    fun indexFromLegacy(legacy: Int): Int {
        val clamped = legacy.coerceIn(LEGACY_MIN, LEGACY_MAX)
        val multiplier = clamped / 10f
        return nearestIndex(multiplier)
    }

    /** 倍率就近落档；超出区间夹到最近端点档。 */
    fun nearestIndex(multiplier: Float): Int {
        val clamped = multiplier.coerceIn(MIN_MULTIPLIER, MAX_MULTIPLIER)
        return PRESETS.minByOrNull { kotlin.math.abs(it.multiplier - clamped) }!!.index
    }

    /** 取指定下标预设；越界回落标准档（index 2）。 */
    fun presetAt(index: Int): Preset =
        PRESETS.getOrElse(index) { PRESETS[2] }

    /**
     * 跨设备字体冲突判定：同步倍率与本机当前倍率不一致即提示。
     * @param syncedMultiplier 同步带来的倍率。
     * @param localMultiplier 本机当前倍率。
     * @param tolerance 容差（倍率差小于容差视为一致）。
     */
    fun conflictBetween(syncedMultiplier: Float, localMultiplier: Float, tolerance: Float = 0.02f): Boolean =
        kotlin.math.abs(syncedMultiplier - localMultiplier) > tolerance

    /** 冲突提示文案（跨设备字号不一致时展示）。 */
    const val CONFLICT_HINT = "本设备字体档位与其他设备不一致，可选择跟随本机或同步档位"

    /** 锚点锁定策略标识：切换字号时锁定当前阅读位置，不丢滚动锚点。 */
    const val ANCHOR_LOCK = "lock-current-anchor"

    /** 溢出截断规则：文本超宽省略号收口，按钮不被裁切。 */
    const val OVERFLOW_RULE = "ellipsis-end"
}
