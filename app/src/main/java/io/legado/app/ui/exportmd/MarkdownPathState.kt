package io.legado.app.ui.exportmd

/**
 * WB333 · Markdown 导出图片路径重写与缺图占位裁决模型（纯数据，零平台依赖）。
 *
 * 为什么存在：导出 Markdown 落盘前，接线层需要一个封闭结论：每条图片引用是外链保留、
 * 本地重写进图片目录、还是缺图落占位；重写映射与占位裁决全部钉成不可变纯数据，
 * 裁决器（[MarkdownPathRewriter]）只读输入、不做 IO、不写文件、不读真图。
 *
 * 口径冻结：
 * - 外链（`scheme://` 形态 URI）原样保留，不套目标目录前缀；
 * - 本地相对路径统一重写为「目标目录 / 落盘名」；同一来源被引用多次只出一条映射；
 * - 缺图条目在无占位模板时整次拒绝；有模板时按模板填出占位文案；
 * - 任何残缺 / 非法输入落封闭拒绝分支，禁 null、禁静默降级、禁空白态。
 */

/**
 * 待裁决的单条图片引用。
 *
 * @property source Markdown 原文里的图片地址（相对路径或外链 URL）。
 * @property present 调用方在导出前完成可用性核查的结果：false 表示该本地图缺失；
 *   裁决器自身不读真图、不查文件系统，可用性由接线层核查后传入。
 */
data class MarkdownImageRef(
    val source: String,
    val present: Boolean,
)

/**
 * 裁决拒绝原因；每个分支对应一类显式边界，禁止用 null 或静默降级兜底。
 */
enum class MarkdownPathRejectReason {
    /** 图片清单为空，无可重写条目。 */
    EMPTY_IMAGE_LIST,

    /** 目标目录为空白（空串 / 纯空白），无法拼相对前缀。 */
    BLANK_TARGET_DIR,

    /** 本地相对路径（或目标目录）含上级穿越段 `..`，拒绝出映射。 */
    TRAVERSAL_PATH,

    /** 存在缺图条目却未给占位模板，无法裁决缺图去向。 */
    MISSING_WITHOUT_PLACEHOLDER,

    /** 清单条目地址为空白，或为越出相对引用范围的本地绝对路径。 */
    MALFORMED_SOURCE,
}

/**
 * 单条图片引用在重写结论中的处置形态；三态互斥。
 */
sealed interface MarkdownImageMapping {

    /** 原始地址（回见 [MarkdownImageRef.source]）。 */
    val source: String

    /** 外链 URI：原样保留，不参与目标目录前缀重写。 */
    data class ExternalRetained(override val source: String) : MarkdownImageMapping

    /**
     * 本地图片已落盘重写。
     *
     * @property storedName 图片在目标目录内的落盘名（同名避让后）。
     * @property rewrittenPath 相对导出 Markdown 的最终引用路径（目标目录前缀 + 落盘名）。
     * @property occurrences 同一来源在原文中的引用次数；重复引用只重写一次。
     */
    data class LocalRewritten(
        override val source: String,
        val storedName: String,
        val rewrittenPath: String,
        val occurrences: Int,
    ) : MarkdownImageMapping

    /**
     * 缺图条目：按占位模板填出占位文案；不计入本地重写映射。
     *
     * @property placeholder 模板令牌替换后的最终占位文案。
     * @property occurrences 同一缺图来源的引用次数。
     */
    data class MissingPlaceholder(
        override val source: String,
        val placeholder: String,
        val occurrences: Int,
    ) : MarkdownImageMapping
}

/**
 * 路径重写裁决封闭结论：成功出映射清单，或五类失败态互斥；禁 null 兜底。
 */
sealed interface MarkdownPathVerdict {

    /**
     * 裁决成功：映射清单按原文首次出现顺序排列。
     *
     * @property targetDir 归一后的目标目录（去首尾空白；尾斜杠由拼接逻辑归一只保一个）。
     * @property mappings 逐条处置形态清单。
     * @property notes 避让 / 去重 / 占位等留痕条目（中文短句，可直接展示核对）。
     */
    data class Rewritten(
        val targetDir: String,
        val mappings: List<MarkdownImageMapping>,
        val notes: List<String>,
    ) : MarkdownPathVerdict

    /** 图片清单为空；上层走空状态提示，不得解释为已规划映射。 */
    data class EmptyImageList(val reason: String) : MarkdownPathVerdict

    /** 目标目录为空白；[reason] 说明缺失类别。 */
    data class BlankTargetDir(val reason: String) : MarkdownPathVerdict

    /** 路径含上级穿越段 `..`；[reason] 给出命中条目类别。 */
    data class TraversalPath(val reason: String) : MarkdownPathVerdict

    /** 缺图但无占位模板；[reason] 说明需要模板的条目类别。 */
    data class MissingWithoutPlaceholder(val reason: String) : MarkdownPathVerdict

    /** 条目地址畸形（空白 / 本地绝对路径）；[reason] 说明畸形类别。 */
    data class MalformedSource(val reason: String) : MarkdownPathVerdict
}
