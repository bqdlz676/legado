package io.legado.app.core.accessibility

/**
 * 关怀模式 / 大字体档位联动内核（PRIV-ACCESS-01，纯 JVM，零平台依赖）。
 *
 * 为什么需要它：适老与大字体必须全界面从同一处取倍率与触达尺寸，禁止各页面自定一套；
 * 本件只做纯函数换算——档位 → 字号倍率、行距倍率、控件最小触达 dp。不碰 UI、不读系统设置、
 * 不引 android.* / androidx.*。
 *
 * 〔回落口径〕档位名解析不出（null / 空串 / 未知词）一律回落 [CareScale.STANDARD]，
 * 不抛异常、不给空白档。
 * 〔不溢出口径〕字号倍率封顶 [MAX_FONT_SCALE]；请求倍率超出封顶时返回限制后的倍率并置
 * [CareStyle.capped]，大字体不把布局撑破。
 */
object CareModeStyle {

    /** 关怀档位：标准 / 大 / 特大。 */
    enum class CareScale { STANDARD, LARGE, EXTRA_LARGE }

    /** 字号倍率硬顶：超过即截断，避免大字体溢出布局。 */
    const val MAX_FONT_SCALE: Float = 1.45f

    /** 标准档触达尺寸下限（dp），低于此值触控不达标。 */
    const val MIN_TOUCH_STANDARD_DP: Int = 44

    /** 关怀档触达尺寸下限（dp），微信 / 美团适老口径 ≥48dp。 */
    const val MIN_TOUCH_CARE_DP: Int = 48

    /**
     * 联动结果（不可变）。
     * @param scale 解析后的档位。
     * @param fontScale 字号倍率（已封顶）。
     * @param lineHeightRatio 行距倍率（相对正文默认行高）。
     * @param minTouchDp 控件最小触达尺寸（dp）。
     * @param capped 字号倍率是否被封顶截断；true 表示请求值超出 [MAX_FONT_SCALE]。
     */
    data class CareStyle(
        val scale: CareScale,
        val fontScale: Float,
        val lineHeightRatio: Float,
        val minTouchDp: Int,
        val capped: Boolean,
    )

    /** 档位名 → 档位枚举；未知词回落标准。 */
    fun parseScale(name: String?): CareScale = when (name?.trim()?.lowercase()) {
        "large", "大", "大字体" -> CareScale.LARGE
        "extra_large", "extralarge", "特大", "特大字体" -> CareScale.EXTRA_LARGE
        else -> CareScale.STANDARD
    }

    /** 按档位取联动样式。 */
    fun resolve(scale: CareScale): CareStyle = when (scale) {
        CareScale.STANDARD -> CareStyle(scale, 1.00f, 1.50f, MIN_TOUCH_STANDARD_DP, capped = false)
        CareScale.LARGE -> CareStyle(scale, 1.18f, 1.65f, MIN_TOUCH_CARE_DP, capped = false)
        CareScale.EXTRA_LARGE -> CareStyle(scale, 1.35f, 1.80f, MIN_TOUCH_CARE_DP, capped = false)
    }

    /** 按档位名取样式，解析不出回落标准。 */
    fun resolve(name: String?): CareStyle = resolve(parseScale(name))

    /**
     * 以请求倍率封顶换算：返回不超过 [MAX_FONT_SCALE] 的倍率；超限置 [CareStyle.capped]。
     * 行距与触达尺寸仍按档位口径取，只截断字号倍率；非正 / 非有限请求回落档位基础值。
     */
    fun resolveRequested(name: String?, requestedFontScale: Float): CareStyle {
        val base = resolve(name)
        if (!requestedFontScale.isFinite() || requestedFontScale <= 0f) return base
        val clamped = minOf(requestedFontScale, MAX_FONT_SCALE)
        return base.copy(fontScale = clamped, capped = requestedFontScale > MAX_FONT_SCALE)
    }
}
