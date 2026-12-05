package io.legado.app.core.host.texttransform

/**
 * 文本变换面板状态机模型（包 C · texttransform）。
 *
 * 解决什么：把原文、当前文本与已应用变换栈收口成一份不可变快照；Host 只做纯字符串
 * 变换（繁简、全半角、大小写），映射表自包含写在本包内，不引外部数据、不读系统时钟。
 * 本件只声明数据契约、事件封闭集合、状态枚举与 20 条常用字映射。
 *
 * 口径（对齐派单判据）：
 * - 繁简只做 20 个常用字映射表，未命中字符原样保留（判据①）；
 * - 同 kind 二次应用幂等，结果不变不计 applied（判据②）；
 * - `Undo` 按 applied 栈回退一步，空栈 rejected（判据③）；
 * - 全角 / 半角只影响 ASCII 与全角标点区间（判据④）；
 * - `Load` 清空 applied 栈（判据⑤）；
 * - 宿主四态：Ready / Degraded（有未命中字符）/ Empty（原文为空）/ Failed（判据⑥）。
 */

/**
 * 变换种类。
 */
enum class TransformKind {
    /** 繁体 → 简体。 */
    SIMPLIFIED,

    /** 简体 → 繁体。 */
    TRADITIONAL,

    /** 半角 → 全角。 */
    FULLWIDTH,

    /** 全角 → 半角。 */
    HALFWIDTH,

    /** 转大写。 */
    UPPER,

    /** 转小写。 */
    LOWER,
}

/**
 * 文本变换快照（不可变，外部只读）。
 *
 * @property original 载入的原文。
 * @property current 当前变换结果。
 * @property applied 已生效变换种类栈（按应用顺序）。
 */
data class TransformState(
    val original: String,
    val current: String,
    val applied: List<TransformKind>,
)

/** 文本变换事件封闭集合：迁移规则收口在 [TextTransformHost]。 */
sealed interface TextTransformEvent {

    /** 载入原文：清空已应用变换栈。 */
    data class Load(val text: String) : TextTransformEvent

    /** 应用一种变换。 */
    data class Apply(val kind: TransformKind) : TextTransformEvent

    /** 回退上一步变换。 */
    data object Undo : TextTransformEvent

    /** 清空原文与全部变换状态。 */
    data object Reset : TextTransformEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class TextTransformMark {
    /** 常规处置。 */
    PLAIN,

    /** 空栈回退 / 找不到可回退步骤。 */
    REJECTED,

    /** 二次应用同种类，结果未变（幂等）。 */
    IDEMPOTENT,

    /** 繁简变换遇到映射表未覆盖的汉字。 */
    MISS,
}

/**
 * 宿主显式状态。
 * [Ready] 常规；[Degraded] 有未命中字符；[Empty] 原文为空；[Failed] 输入非法。
 */
enum class TextTransformStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 常用字繁简对照（20 条）：第一字简体，第二字繁体。映射表自包含，不引外部数据。 */
private val SIMP_TRAD_PAIRS: List<Pair<Char, Char>> = listOf(
    '们' to '們',
    '时' to '時',
    '见' to '見',
    '说' to '說',
    '读' to '讀',
    '书' to '書',
    '画' to '畫',
    '门' to '門',
    '关' to '關',
    '开' to '開',
    '马' to '馬',
    '鸟' to '鳥',
    '鱼' to '魚',
    '龙' to '龍',
    '风' to '風',
    '云' to '雲',
    '虫' to '蟲',
    '头' to '頭',
    '东' to '東',
    '车' to '車',
)

/** 简体 → 繁体查表。 */
val SIMP_TO_TRAD: Map<Char, Char> = SIMP_TRAD_PAIRS.associate { it.first to it.second }

/** 繁体 → 简体查表。 */
val TRAD_TO_SIMP: Map<Char, Char> = SIMP_TRAD_PAIRS.associate { it.second to it.first }
