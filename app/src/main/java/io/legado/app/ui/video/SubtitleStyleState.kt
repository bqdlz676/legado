package io.legado.app.ui.video

/**
 * 字幕样式档的纯状态集合（不接播放器实例、不碰字幕解析器与 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把用户的字号 / 衬托 / 颜色选择与屏幕密度、实测对比比翻译成
 * [SubtitleStyleEvent]，「档位组合 × 密度 × 对比比 → 已设样式 / 对比不足（带建议）/ 非法拒绝 /
 * 换算完成」的裁决全部收口在 [SubtitleStyleMachine]；本文件只登记档位枚举、颜色键、样式组合、
 * 状态语义、拒绝原因码、建议结构与集中阈值，视觉 / 播放控制层不得自行改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟、不做 IO；颜色只登记规格色板 token 键名，不在此文件落
 * ARGB 色值（禁自造色值）；sp 为基准字号，像素字号由机器按注入的屏幕密度换算。
 *
 * 〔职责边界〕字幕对轨归 WB12 [SubtitleSyncState]，倍速归 WB26 [PlaybackSpeedState]，
 * 全屏横竖屏归 WB43 [FullscreenState]，续播位置归 WB53 [PlaybackResumeState]；本件只管
 * 「字号档 × 衬托档 × 颜色键」的组合校验、对比比闸口与密度换算，互不重叠。
 */

/**
 * 字幕样式集中阈值表；字号三档锚到规格切片原文，对比比阈值规格无条文，按派单规则兜底（理由见各项 KDoc）。
 */
object SubtitleStylePolicy {

    /**
     * 小档基准字号 sp；锚 `docs/落文-规格切片/切片-25-卡片设计规格.md:30`「标题竖排 14sp 墨色 Bold」。
     */
    const val FONT_SP_SMALL: Int = 14

    /**
     * 中档基准字号 sp；锚 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「字号：18sp」正文档。
     */
    const val FONT_SP_MEDIUM: Int = 18

    /**
     * 大档基准字号 sp；锚 `docs/落文-规格切片/切片-10-书架页.md:8`「竖排书名 22sp 墨色加粗」。
     */
    const val FONT_SP_LARGE: Int = 22

    /**
     * 无衬托（直接压在视频画面上）要求的最小对比比；兜底取值理由：规格切片 01–27 与设计 token
     * 均无字幕对比比条文，按 WCAG 2.1 正文文本 ≥4.5:1 的通行口径兜底；B 段可按真机字幕样本复核。
     */
    const val MIN_CONTRAST_NONE: Double = 4.5

    /**
     * 半透明底色衬托要求的最小对比比；兜底取值理由：垫底半透明底已分担一部分可读性，按 WCAG 2.1
     * 大号 / 衬托文本 ≥3.0:1 的通行口径兜底；B 段按真机样本复核。
     */
    const val MIN_CONTRAST_SEMI: Double = 3.0

    /**
     * 描边衬托要求的最小对比比；兜底取值理由：描边与半透明底同属带衬托方案，共用 ≥3.0:1 兜底口径。
     */
    const val MIN_CONTRAST_OUTLINE: Double = 3.0

    /**
     * 密度下界（不含）：density ≤ 0 判非法；兜底取值理由：密度为 0 或负无法做 sp→px 线性换算，
     * 属输入非法而非可降级档位。
     */
    const val DENSITY_MIN_EXCLUSIVE: Double = 0.0

    /**
     * 密度上界（含）：density > 4 判非法；兜底取值理由：常规 Android 屏幕密度区间约 0.75–4.0，
     * 超出视为注入错误；B 段可按真机面板复核。
     */
    const val DENSITY_MAX_INCLUSIVE: Double = 4.0

    /**
     * 兜底说明登记位：对比比阈值与密度区间规格无条文，为本派单规则下的兜底值，非产品规格原值；
     * 调参只改本对象一处。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无字幕对比比与密度条文；字号三档锚切片-25:30 / 切片-09:7 / 切片-10:8"
}

/**
 * 字幕字号档枚举；`baseSp` 为该档基准 sp，枚举顺序即字号由小到大。
 *
 * 档表：小 14 / 中 18 / 大 22，锚点见 [SubtitleStylePolicy] 各常量 KDoc。
 */
enum class SubtitleFontTier(val baseSp: Int) {

    /** 小档 14sp。 */
    SMALL(SubtitleStylePolicy.FONT_SP_SMALL),

    /** 中档 18sp，默认观感档。 */
    MEDIUM(SubtitleStylePolicy.FONT_SP_MEDIUM),

    /** 大档 22sp。 */
    LARGE(SubtitleStylePolicy.FONT_SP_LARGE);

    companion object {

        /** 按字号升序排列的档表副本；顺序稳定，供升降档与测试对账。 */
        val ordered: List<SubtitleFontTier> = entries.toList()

        /** 按档名查表；忽略大小写；表内未命中返回 null（交机器判非法档拒绝）。 */
        fun byName(name: String?): SubtitleFontTier? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }

        /** 取比入参大一档的档位；已是大档返回 null（无上一档可升）。 */
        fun nextLarger(tier: SubtitleFontTier): SubtitleFontTier? {
            val index = ordered.indexOf(tier)
            return if (index >= 0 && index < ordered.lastIndex) ordered[index + 1] else null
        }
    }
}

/**
 * 字幕衬托档枚举；决定文字与视频画面之间的衬底方式，也决定该档要求的最小对比比。
 */
enum class SubtitleBackdropTier {

    /** 无衬托：文字直接压在画面上，对比比要求最高（≥4.5）。 */
    NONE,

    /** 半透明底色衬托：垫底半透明底块，对比比要求 ≥3.0。 */
    SEMI_TRANSPARENT,

    /** 描边衬托：文字外缘描边，对比比要求 ≥3.0。 */
    OUTLINE;

    companion object {

        /** 档表副本；顺序稳定，供测试对账。 */
        val ordered: List<SubtitleBackdropTier> = entries.toList()

        /** 按档名查表；忽略大小写；表内未命中返回 null。 */
        fun byName(name: String?): SubtitleBackdropTier? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

/**
 * 字幕颜色键枚举；`tokenName` 与 `docs/契约-设计token.json` 登记的规格色板键名逐字对应。
 *
 * 本枚举只持有键名，不持有 ARGB 色值：真正取色由接线层按键名去 ComponentPalette / 令牌层取，
 * 状态机内禁自造色值、禁裸写十六进制色号。
 */
enum class SubtitleColorKey(val tokenName: String) {

    /** 正文墨色 `text-primary`。 */
    TEXT_PRIMARY("text-primary"),

    /** 副文茶褐 `text-secondary`。 */
    TEXT_SECONDARY("text-secondary"),

    /** 辅助 / 占位灰褐 `text-tertiary`。 */
    TEXT_TERTIARY("text-tertiary"),

    /** 朱砂强调 `text-accent`。 */
    TEXT_ACCENT("text-accent"),

    /** 暖金 `brand-gold`。 */
    BRAND_GOLD("brand-gold"),

    /** 古铜 `brand-copper`。 */
    BRAND_COPPER("brand-copper"),

    /** 链接朱砂 `color-link`。 */
    COLOR_LINK("color-link"),

    /** 石青 `stone-blue`。 */
    STONE_BLUE("stone-blue"),

    /** 阅读页纸白 `bg-page`。 */
    BG_PAGE("bg-page"),

    /** 绢帛微黄 `bg-surface`。 */
    BG_SURFACE("bg-surface"),

    /** 茶玻遮罩 `bg-overlay`。 */
    BG_OVERLAY("bg-overlay"),

    /** 暖金辉光 `color-glow`。 */
    COLOR_GLOW("color-glow"),

    /** 细分隔线 `color-divider`。 */
    COLOR_DIVIDER("color-divider");

    companion object {

        /** 规格色板全部键名副本；供机检 / 接线层对账，不另立一份自造色表。 */
        val tokenNames: List<String> = entries.map { it.tokenName }

        /** 按规格 token 键名查表；未登记的键返回 null（交机器判非法颜色键拒绝）。 */
        fun byToken(token: String?): SubtitleColorKey? =
            entries.firstOrNull { it.tokenName == token }
    }
}

/**
 * 一条已通过校验的字幕样式组合：字号档 + 衬托档 + 颜色键。
 *
 * @param font 字号档
 * @param backdrop 衬托档
 * @param color 规格色板颜色键
 */
data class SubtitleStyle(
    val font: SubtitleFontTier,
    val backdrop: SubtitleBackdropTier,
    val color: SubtitleColorKey,
)

/**
 * 对比不足时给出的建议方案；建议只供接线层提示用户，不静默替换既有样式。
 *
 * @param backdrop 建议改用的衬托档；无需改衬托时为 null
 * @param font 建议改用的更大字号档；已是大档无需再升时为 null
 * @param note 可读建议说明，禁止留空串
 */
data class ContrastSuggestion(
    val backdrop: SubtitleBackdropTier?,
    val font: SubtitleFontTier?,
    val note: String,
)

/**
 * 字幕样式裁决的封闭状态集合；四个分支覆盖「已设样式 / 对比不足 / 非法拒绝 / 换算完成」。
 *
 * 〔共同口径〕对比不足态显式携带实测比、要求比与建议，不静默应用；拒绝态保留拒绝前组合；
 * 边界一律走显式分支，不用 null / 默认值静默兜底。
 */
sealed class SubtitleStyleState {

    /**
     * 已设样式：组合通过校验且对比比达标；`contrastRatio` 为实测对比比，`pixelSizePx` 为按密度换算后的像素字号。
     */
    data class StyleApplied(
        val style: SubtitleStyle,
        val contrastRatio: Double,
        val pixelSizePx: Int,
    ) : SubtitleStyleState()

    /**
     * 对比不足：实测比低于该衬托档要求；携带 `measuredRatio` 实测比、`requiredRatio` 要求比与
     * `suggestion` 建议方案；本态不把该组合当作生效样式。
     */
    data class InsufficientContrast(
        val style: SubtitleStyle,
        val measuredRatio: Double,
        val requiredRatio: Double,
        val suggestion: ContrastSuggestion,
    ) : SubtitleStyleState()

    /**
     * 非法拒绝：档位 / 颜色键 / 密度 / 对比比非法；`previous` 为拒绝前生效组合（首屏无既有组合时为 null）。
     */
    data class Rejected(
        val reason: StyleRejectReason,
        val previous: SubtitleStyle?,
    ) : SubtitleStyleState()

    /**
     * 换算完成：字号档按注入密度换算出像素字号；`pixelSizePx` 为 sp × 密度四舍五入后的整数像素。
     */
    data class Converted(
        val font: SubtitleFontTier,
        val pixelSizePx: Int,
    ) : SubtitleStyleState()
}

/**
 * 拒绝 / 非法输入原因码封闭集合；边界用显式分支带可读细节，不用 null 兜底。
 */
sealed class StyleRejectReason {

    /** 请求字号档不在档表内；`requested` 为被拒档名。 */
    data class UnknownFontTier(val requested: String) : StyleRejectReason()

    /** 请求衬托档不在档表内；`requested` 为被拒档名。 */
    data class UnknownBackdropTier(val requested: String) : StyleRejectReason()

    /** 注入密度非法（≤0、>4 或非有限值）；`attempted` 为被拒密度，`detail` 说明方向。 */
    data class IllegalDensity(val attempted: Double, val detail: String) : StyleRejectReason()

    /** 请求颜色键不在规格色板内；`requested` 为被拒键名。 */
    data class IllegalColorKey(val requested: String) : StyleRejectReason()

    /** 实测对比比非有限值或为负；`attempted` 为被拒比值，`detail` 说明方向。 */
    data class NonFiniteContrast(val attempted: Double, val detail: String) : StyleRejectReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把控件回调 / 注入值翻译成这里的对象，迁移规则全部归
 * [SubtitleStyleMachine]。
 */
sealed class SubtitleStyleEvent {

    /**
     * 配置样式：`fontName` / `backdropName` 为档名（查表失败判非法档拒绝），`colorToken` 为规格
     * 色板键名，`density` 为屏幕密度（注入值），`measuredContrast` 为接线层实测的文字 / 底色对比比。
     */
    data class Configure(
        val fontName: String?,
        val backdropName: String?,
        val colorToken: String?,
        val density: Double,
        val measuredContrast: Double,
    ) : SubtitleStyleEvent()

    /** 仅字号换算：`font` 为字号档，`density` 为屏幕密度；不做对比比闸口。 */
    data class ConvertFontSize(
        val font: SubtitleFontTier,
        val density: Double,
    ) : SubtitleStyleEvent()
}
