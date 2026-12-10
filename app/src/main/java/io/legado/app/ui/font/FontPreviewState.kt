package io.legado.app.ui.font

/**
 * 字体预览采样选择状态机 · 状态 / 事件 / 拒绝原因契约（WB108，纯 Kotlin，平台无关，可在 JVM 单测跑通）。
 *
 * 职责边界：本文件只声明预览请求模型、sealed 状态、事件、语种类别与阈值集中表；
 * 语种归一、类别归类、样例挑选、超长截断与缺字标注的纯规则收口在 [FontPreviewSelector]，
 * 本层不持有可变状态、不接平台类型、不读全局配置。
 *
 * 边界口径：字体 id 空白 / 语种集为空 / 采样上限非正 / 请求语种缺字未覆盖 落 [Rejected]
 * 并携带结构化原因；样例超长落 [Truncated]；正常落 [Sampled]；不存在 null 兜底、不存在静默空白态。
 */

/**
 * 预览采样请求快照（不可变）：描述一枚字体覆盖的语种集，以及上层希望预览的目标语种。
 *
 * @param id 字体稳定标识（路径 / 资产名 / 系统族名），原样带到结果分支；空白落
 *   [PreviewRejectReason.BLANK_FONT_ID]。
 * @param coveredLanguages 字体实际覆盖的语种代码集（BCP-47 风格，如 `zh` / `en` / `ja`）；
 *   空集落 [PreviewRejectReason.EMPTY_LANGUAGE_SET]。
 * @param desiredLanguage 上层希望预览的语种代码；为 `null` 时由选择器按语种优先级在覆盖集内挑。
 *   非空且未被覆盖时落 [PreviewRejectReason.MISSING_GLYPH_COVERAGE] 并带缺字回退标注，不静默顶替。
 */
data class FontPreviewRequest(
    val id: String,
    val coveredLanguages: Set<String>,
    val desiredLanguage: String? = null,
)

/**
 * 样例语种类别：按「含中日韩汉字 > 拉丁 > 混排」的优先级归类，供选择器在覆盖集内定序挑选。
 */
enum class PreviewLanguageClass {

    /** 中日韩汉字类（zh / ja / ko 等），优先级最高。 */
    CJK,

    /** 拉丁字母类（en / fr / de 等），优先级次之。 */
    LATIN,

    /** 汉字与拉丁 / 数字混排类，优先级最低。 */
    MIXED,
}

/**
 * 状态机拒绝原因码：每个非法分支与缺字分支一枚显式码；不存在裸字符串原因、不存在 null 兜底。
 */
enum class PreviewRejectReason {

    /** 字体 id 为空白（空串或纯空白字符）：无法回填预览格，交调用方修正标识。 */
    BLANK_FONT_ID,

    /** 覆盖语种集为空：无任何可归类语种，不默认按拉丁样例兜底。 */
    EMPTY_LANGUAGE_SET,

    /** 采样长度上限 ≤ 0：截断容量无法成立，交调用方修正上限入参。 */
    NON_POSITIVE_SAMPLE_LIMIT,

    /** 请求预览的语种未被字体覆盖：带缺字回退标注，不静默按别的语种顶替。 */
    MISSING_GLYPH_COVERAGE,
}

/**
 * 状态机状态。三态覆盖：已采样 / 已截断 / 拒绝。所有可失败分支都携带原因或明细，不出现静默空白态。
 */
sealed interface FontPreviewState {

    /**
     * 已采样：样例长度在采样上限内，直接带出采样文本与命中语种。
     *
     * @param id 沿用请求 [FontPreviewRequest.id]。
     * @param languageCode 实际命中的语种代码（已归一为小写、去地区后缀）。
     * @param languageClass 对应的语种类别，见 [PreviewLanguageClass]。
     * @param sampleText 挑中的样例文本，原样带出供预览格渲染。
     */
    data class Sampled(
        val id: String,
        val languageCode: String,
        val languageClass: PreviewLanguageClass,
        val sampleText: String,
    ) : FontPreviewState

    /**
     * 已截断：样例长度超过采样上限，按字数截断后回报截断位与剩余字数；截断是显式分支，
     * 不静默把超长样例塞进预览格。
     *
     * @param id 沿用请求 [FontPreviewRequest.id]。
     * @param languageCode 实际命中的语种代码（已归一）。
     * @param languageClass 对应的语种类别。
     * @param sampleText 截断后保留的样例文本（取前 [keptChars] 字）。
     * @param truncationIndex 截断位（保留区右开下标，等于采样上限）。
     * @param keptChars 截断后保留字数，等于采样上限。
     * @param remainingChars 被截去的剩余字数 = 原始长度 − 保留字数。
     * @param originalLength 截断前样例原始字数。
     */
    data class Truncated(
        val id: String,
        val languageCode: String,
        val languageClass: PreviewLanguageClass,
        val sampleText: String,
        val truncationIndex: Int,
        val keptChars: Int,
        val remainingChars: Int,
        val originalLength: Int,
    ) : FontPreviewState

    /**
     * 拒绝：入参非法或缺字未覆盖，[reason] 为结构化原因码，[detail] 带回触发分支的关键数值。
     *
     * @param reason 拒绝原因码，见 [PreviewRejectReason]。
     * @param detail 可读说明，带回触发分支的关键数值，便于上层定位入参问题。
     * @param id 原样回传的字体 id（空白时保留原值）。
     * @param coveredLanguages 原样回传的覆盖语种集。
     * @param fallbackAnnotation 缺字回退标注；仅 [PreviewRejectReason.MISSING_GLYPH_COVERAGE] 分支非空，
     *   其他分支为 `null`，标注文案集中在 [FontPreviewSpec.MISSING_GLYPH_FALLBACK]。
     */
    data class Rejected(
        val reason: PreviewRejectReason,
        val detail: String,
        val id: String,
        val coveredLanguages: Set<String>,
        val fallbackAnnotation: String? = null,
    ) : FontPreviewState
}

/**
 * 状态机事件。单枚采样与批量采样分别由两类事件带入；本层不直接读注册表 / 视图框架。
 */
sealed interface FontPreviewEvent {

    /**
     * 请求为一枚字体挑选预览样例；首次进入或单枚刷新时发出。
     *
     * @param request 预览采样请求，见 [FontPreviewRequest]。
     * @param sampleLimit 采样长度上限；≤0 落 [PreviewRejectReason.NON_POSITIVE_SAMPLE_LIMIT]，
     *   默认取 [FontPreviewSpec.MAX_SAMPLE_CHARS]。
     */
    data class PreviewRequested(
        val request: FontPreviewRequest,
        val sampleLimit: Int = FontPreviewSpec.MAX_SAMPLE_CHARS,
    ) : FontPreviewEvent

    /**
     * 请求为一批字体依次挑选预览样例；结果按输入顺序给出，不依赖哈希迭代序。
     *
     * @param requests 预览采样请求列表；空列表产出空结果，不拒绝。
     * @param sampleLimit 采样长度上限，口径同 [PreviewRequested.sampleLimit]。
     */
    data class BatchPreviewRequested(
        val requests: List<FontPreviewRequest>,
        val sampleLimit: Int = FontPreviewSpec.MAX_SAMPLE_CHARS,
    ) : FontPreviewEvent
}

/**
 * 预览采样阈值与样例表集中表：数值、回退文案、各类别样例短句只收在本件，规则不在实现里散落魔法数。
 */
object FontPreviewSpec {

    /**
     * 采样长度上限（兜底：规格未给字体预览样文长度）。
     *
     * 规格核对：`docs/落文-规格切片/切片-14-字体系统.md:7` 只载子集体积 ≤200KB 与字号档，
     * `docs/落文-设计规格.md:476` 同口径，均无预览样文字数条目。取值 20：预览格一行需容纳
     * 一条拉丁常用短句（含空格）与一条汉字短句，20 字符既足以看清字形结构，又不撑破预览格。
     */
    const val MAX_SAMPLE_CHARS: Int = 20

    /**
     * 缺字回退标注文案：请求预览的语种未被字体覆盖时随拒绝分支带出，不静默按别的语种顶替。
     */
    const val MISSING_GLYPH_FALLBACK: String = "缺字：该字体未覆盖此语种，样例不可预览"

    /** 中日韩样例短句（兜底：规格未给预览样例句），覆盖横竖笔画与常用结构，不含生僻字。 */
    val CJK_SAMPLE: String = "永字八法山水清音"

    /** 拉丁样例短句（兜底），覆盖大小写与常用字母结构。 */
    val LATIN_SAMPLE: String = "The quick brown fox"

    /** 混排样例短句（兜底），汉字与拉丁 / 字母混排。 */
    val MIXED_SAMPLE: String = "阅读 Note 字体 ABC"
}
