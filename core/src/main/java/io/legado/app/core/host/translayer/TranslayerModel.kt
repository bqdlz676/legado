package io.legado.app.core.host.translayer

/**
 * 整段翻译浮层布局模型（纯 JVM 纯数据：只有字符串与整数，不持有任何 UI / 平台类型；
 * 本包独立声明自己的行、行映射与回执，不引用其他 host 包）。
 */

/**
 * 一行对一行的段落映射记录：原文段下标与译文段下标对齐，各自折算成行数；
 * 缺译段以 [missing] 标记，译文多出的段以 sourceIndex 为 -1 表示。
 *
 * @property sourceIndex 原文段下标；译文多出、无原文可配时为 -1。
 * @property targetIndex 译文段下标；原文缺译、无译文可配时为 -1。
 * @property sourceLines 原文段折算后的行数。
 * @property targetLines 译文段折算后的行数。
 * @property height 本行占用的竖向高度（整数像素），含行间距。
 * @property missing true 表示该原文段没有对应译文，需要给缺译标记。
 */
data class LayerRow(
    val sourceIndex: Int,
    val targetIndex: Int,
    val sourceLines: Int,
    val targetLines: Int,
    val height: Int,
    val missing: Boolean,
)

/**
 * 一次布局的只读结果：逐行映射清单、总高度与缺译 / 溢出统计。
 *
 * @property rowCount 映射行总数（原文段与译文段较多者的段数）。
 * @property totalHeight 浮层整体竖向高度（整数像素，各行高度求和）。
 * @property missingCount 缺译段数量（有原文无译文）。
 * @property extraCount 溢出段数量（有译文无原文）。
 * @property rows 逐行映射清单，按下标顺序排列。
 */
data class LayerLayout(
    val rowCount: Int,
    val totalHeight: Int,
    val missingCount: Int,
    val extraCount: Int,
    val rows: List<LayerRow>,
)

/** 布局判定标记：OK 段数对齐且全部映射；MISSING 存在缺译段；EXTRA 译文段溢出；INVALID 输入非法。 */
enum class LayerMark {

    OK,
    MISSING,
    EXTRA,
    INVALID,
}

/**
 * 一次布局回执：布局结果 + 标记 + 可读原因；非法时布局归零位，原因非空。
 *
 * @property layout 计算出的布局快照。
 * @property mark 判定标记。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class LayerReport(
    val layout: LayerLayout,
    val mark: LayerMark,
    val reason: String,
)

/**
 * 布局状态机输入事件封闭集合。
 *
 * 视觉层只把「原文段清单 + 译文段清单 + 排版参数」翻译成这些事件；
 * 行数折算与高度规则全部收口在 [TranslayerHost]，外部不得就地改行映射。
 */
sealed interface LayerEvent {

    /** 喂入一次原文段、译文段与排版参数，请求布局。 */
    data class Layout(
        val source: List<String>,
        val target: List<String>,
        val lineHeight: Int,
        val wrapChars: Int,
        val gap: Int,
    ) : LayerEvent

    /** 复位：回到无段落的初始态；累计统计不清零。 */
    data object Reset : LayerEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class LayerStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
