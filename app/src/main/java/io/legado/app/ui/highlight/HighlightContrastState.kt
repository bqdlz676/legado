package io.legado.app.ui.highlight

/**
 * WB128 · 高亮底色 / 正文前景对比度校验与自动降档状态机模型（纯 Kotlin，零平台依赖）。
 *
 * 为什么存在：阅读页选区高亮落档后，正文前景色与高亮底色档是否达到可读对比，需要一处
 * 可单测的中立规则；本件把「算比值 → 达标直出 → 不达标沿色档表逐档降档 → 到底档仍不足
 * 回报不可达与最大可达比值 → 越界 / 空表 / 同色显式拒绝」收敛到 sealed 四态，边界不藏进
 * 可空字段，消费方穷尽分支，禁 null 兜底、禁静默换色。
 *
 * 〔分工〕本件只定义颜色模型、色档表、集中阈值、四态与事件；WCAG 相对亮度公式与逐档降档
 * 编排见 [HighlightContrastChecker]。半透明叠合、token 回查、UI 提示归外层接线，本件不碰。
 */

// ─────────────────────────── 颜色模型 ───────────────────────────

/**
 * ARGB 颜色模型：四个通道各占 8 位，打包整数 [argb] 为对外载体。
 *
 * 通道取值必须落在 [CHANNEL_MIN]..[CHANNEL_MAX]；越界颜色在入口被显式拒绝，不就近夹取。
 * alpha 不参与对比度亮度合成（按不透明底色口径计算，半透明叠合归视觉层另单）。
 */
data class HighlightColor(
    /** Alpha 通道，闭区间 0..255。 */
    val alpha: Int,
    /** 红通道，闭区间 0..255。 */
    val red: Int,
    /** 绿通道，闭区间 0..255。 */
    val green: Int,
    /** 蓝通道，闭区间 0..255。 */
    val blue: Int,
) {
    /** 打包 ARGB 整数：A 居高 8 位，其后依次 R / G / B；同通道值两次打包结果一致。 */
    val argb: Int
        get() = (alpha shl 24) or (red shl 16) or (green shl 8) or blue

    /** 四个通道是否都在 0..255；false 即色值越界，入口拒绝。 */
    fun inChannelRange(): Boolean =
        alpha in CHANNEL_MIN..CHANNEL_MAX &&
            red in CHANNEL_MIN..CHANNEL_MAX &&
            green in CHANNEL_MIN..CHANNEL_MAX &&
            blue in CHANNEL_MIN..CHANNEL_MAX

    companion object {
        /** 通道下界。 */
        const val CHANNEL_MIN: Int = 0

        /** 通道上界（8 位）。 */
        const val CHANNEL_MAX: Int = 255

        /** 由打包 ARGB 整数解包；按位掩码取通道，结果恒在 0..255。 */
        fun fromArgb(argb: Int): HighlightColor = HighlightColor(
            alpha = (argb ushr 24) and 0xFF,
            red = (argb ushr 16) and 0xFF,
            green = (argb ushr 8) and 0xFF,
            blue = argb and 0xFF,
        )
    }
}

/**
 * 高亮底色档：色档键 [key] 只读引用 [HighlightMark.colorToken] 冻结 token 名（不改枚举），
 * 底色打包 ARGB [backgroundArgb] 供对比度计算；表内次序即降档次序。
 */
data class ContrastTier(
    /** 色档键名，须落在冻结 token 表内；本件不自造色值键。 */
    val key: String,
    /** 本档底色打包 ARGB 整数。 */
    val backgroundArgb: Int,
)

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 对比度校验集中阈值：正文对比下限、浮点容差与默认色档表只在此处出现一次，改口径只改本对象。
 */
object HighlightContrastLimits {

    /**
     * 正文对比度下限：4.5:1。
     *
     * W21 锚规格：`docs/落文-规格切片/` 01–27 各切片与 `docs/契约-设计token.json` 均未单列
     * 高亮正文对比度条文；兜底取 WCAG 2.1 SC 1.4.3 正文文本 ≥4.5:1 通行口径，与既有
     * `app/src/main/java/io/legado/app/ui/video/SubtitleStyleState.kt:41` 字幕兜底同口径；
     * 待真机高亮样本复核后可按规格条目回填锚点。
     */
    const val CONTRAST_THRESHOLD: Double = 4.5

    /**
     * 达标判定浮点容差：比值落在阈值尾差区间内不被 4.5000000001 类误差误判；比较口径
     * `ratio >= threshold - EPS`，余量方向与 `core/src/main/java/io/legado/app/core/theme/ContrastAudit.kt:151` 一致。
     */
    const val RATIO_EPSILON: Double = 1e-9

    /**
     * 默认色档表：次序即降档次序（重点 → 金标 → 古铜标签 → 次要 → 淡记），键名与
     * [HighlightMark.entries] 的 `colorToken` 一一对应。ARGB 只读回查冻结 token：
     * text-accent=`ComponentPalette.kt:39`，brand-gold=`:42`，brand-copper=`:45`，
     * text-secondary=`:33`，text-tertiary=`:36`；本件不派生新色，token 调整须同步本表。
     */
    val DEFAULT_TIER_TABLE: List<ContrastTier> = listOf(
        ContrastTier("text-accent", 0xFFC23B2EL.toInt()),
        ContrastTier("brand-gold", 0xFFD4A54AL.toInt()),
        ContrastTier("brand-copper", 0xFF8B6914L.toInt()),
        ContrastTier("text-secondary", 0xFF5C4F3AL.toInt()),
        ContrastTier("text-tertiary", 0xFF9B9687L.toInt()),
    )
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 校验入口拒绝原因码：与 [HighlightContrastState.Rejected] 分支一一对应，供上层按码提示，
 * 不靠匹配字符串猜状态。
 */
enum class ContrastRejectReason {

    /** 前景 / 底色任一通道落在 0..255 之外；不就近夹取到最近通道。 */
    COLOR_OUT_OF_RANGE,

    /** 色档表为空：无候选底色档可校验、可降档。 */
    EMPTY_TIER_TABLE,

    /** 前景与请求档底色打包值完全相同，对比度恒为 1:1。 */
    SAME_COLOR,

    /** 请求档键不在色档表内；不就近取相邻档兜底。 */
    TIER_KEY_NOT_FOUND,
}

// ─────────────────────────── 校验终态 ───────────────────────────

/**
 * 对比度校验状态机四态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。
 *
 * 生命周期：入口校验 → [Satisfied]（请求档达标）/ [Downgraded]（降档后达标）/
 * [Unreachable]（末档仍不足）/ [Rejected]（边界输入留痕）。
 */
sealed interface HighlightContrastState {

    /**
     * 已达标：请求档底色与前景对比 ≥ 下限；[contrastRatio] 为实算对比度比值。
     *
     * @property tierKey 命中的色档键。
     * @property foreground 正文前景色快照。
     * @property background 命中档底色快照。
     * @property contrastRatio 实算 WCAG 对比度比值，闭区间 [1, 21]。
     */
    data class Satisfied(
        val tierKey: String,
        val foreground: HighlightColor,
        val background: HighlightColor,
        val contrastRatio: Double,
    ) : HighlightContrastState

    /**
     * 已降档：请求档不达标，沿色档表逐档下移后首个达标档生效；原档与生效档都留痕，降档不静默。
     *
     * @property originalTierKey 起始请求档键。
     * @property effectiveTierKey 实际生效档键。
     * @property downgradeSteps 下移档数：生效档表内下标 − 原档下标，恒 ≥1。
     * @property foreground 正文前景色快照。
     * @property background 生效档底色快照。
     * @property contrastRatio 生效档实算对比度比值。
     */
    data class Downgraded(
        val originalTierKey: String,
        val effectiveTierKey: String,
        val downgradeSteps: Int,
        val foreground: HighlightColor,
        val background: HighlightColor,
        val contrastRatio: Double,
    ) : HighlightContrastState

    /**
     * 不可达：沿色档表走到末档仍低于下限；回报全候选中最大可达比值与最佳档，不留静默兜底色。
     *
     * @property originalTierKey 起始请求档键。
     * @property maxReachableRatio 全部候选档中的最高对比度比值。
     * @property bestTierKey 最高比值对应档键；并列时取表内先出现者（确定序）。
     * @property triedTierKeys 已试档键清单，按表内次序排列。
     */
    data class Unreachable(
        val originalTierKey: String,
        val maxReachableRatio: Double,
        val bestTierKey: String,
        val triedTierKeys: List<String>,
    ) : HighlightContrastState

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认色 / 默认档。
     */
    data class Rejected(
        val reason: ContrastRejectReason,
        val message: String,
    ) : HighlightContrastState
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 校验事件；本状态机无内存态，事件只携带本次校验输入，不携带上一态快照。
 */
sealed interface HighlightContrastEvent {

    /**
     * 发起一次对比度校验：前景色 [foreground]、请求档键 [requestedTierKey]、候选色档表 [tiers]。
     *
     * @property foreground 正文前景色；通道越界由校验器显式拒绝。
     * @property requestedTierKey 起始高亮档键。
     * @property tiers 候选底色档表，次序即降档次序；默认取 [HighlightContrastLimits.DEFAULT_TIER_TABLE]。
     */
    data class Check(
        val foreground: HighlightColor,
        val requestedTierKey: String,
        val tiers: List<ContrastTier> = HighlightContrastLimits.DEFAULT_TIER_TABLE,
    ) : HighlightContrastEvent
}
