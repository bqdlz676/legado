package io.legado.app.ui.replace

/**
 * 落文 · 替换规则导入格式校验状态机：规则模型、失败原因、sealed 状态与事件、集中阈值（纯 Kotlin，零平台 / 视图依赖）。
 *
 * 为什么存在：既有导入链路（`ui/association/ImportReplaceRuleViewModel`）直接把贴入文本反序列化为
 * `ReplaceRule` 实体，JSON 解析、库内既有规则比对与校验耦合在 ViewModel；本件把「贴入的纯文本行 → 逐行解析 →
 * 必填字段 / 正则可编译性 / 标志位 / 重复去重」抽成中立纯模型与可穷尽状态，校验结论按态携带有效规则、去重数与
 * 带行号失败清单。消费方按分支穷尽，禁 `null` 兜底、禁静默丢弃失败行。
 *
 * 〔分工〕本件只定义模型、状态、事件与阈值；逐行解析与校验归 [ReplaceImportValidator]。
 * JSON / URL 导入与库内既有规则比对归 association 域，本件不引用其符号；规则冲突裁决归 WB35，预览归类归 WB06。
 */

/**
 * 导入规则的纯数据镜像：不挂 Room 实体、JSON 解析器或视图类型。
 *
 * @property name 展示名：本纯文本格式不单列名称段，取匹配串派生（与既有 `rule.name.ifBlank { rule.pattern }` 口径一致）
 * @property pattern 匹配串：字面扫描对象；正则标志下须可编译
 * @property replacement 替换串：规则落地后替换为的文本
 * @property isRegex 是否按正则匹配；`true` 为正则，`false` 为纯字串字面匹配
 * @property lineNumber 来源行号，从 1 起计数，失败定位与稳定排序均回挂此值
 */
data class ReplaceImportRuleEntry(
    val name: String,
    val pattern: String,
    val replacement: String,
    val isRegex: Boolean,
    val lineNumber: Int,
)

/** 单条校验失败原因；每个分支对应一类显式边界，禁止静默跳过或回退默认值。 */
enum class ImportInvalidReason {
    /** 匹配串为空或纯空白：无扫描对象。 */
    EMPTY_PATTERN,

    /** 替换串缺失（段数不足）或为纯空白。 */
    EMPTY_REPLACEMENT,

    /** 第三段标志位不可识别；封闭取值仅 `regex` / `literal`（大小写不敏感）。 */
    INVALID_FLAG,

    /** 正则标志下匹配串编译抛出正则语法异常。 */
    REGEX_SYNTAX,
}

/**
 * 校验未通过的行：必须带原始行号（从 1 起）与原因明细，非法行不丢弃、原样带回供返修。
 *
 * @property lineNumber 失败行号，从 1 开始计数
 * @property reason 失败归类；消费方按码分支给提示，不做笼统报错
 * @property message 人读明细，记录失败时的具体取值
 * @property raw 原始行文本；解析前即可判定的失败也原样带回
 */
data class ReplaceImportInvalidEntry(
    val lineNumber: Int,
    val reason: ImportInvalidReason,
    val message: String,
    val raw: String?,
)

/** 整批拒绝的原因；与 [ReplaceImportState.Rejected] 分支一一对应，不靠匹配字符串猜状态。 */
enum class ImportRejectReason {
    /** 导入文本为空，或剥去注释与空白后没有任何规则行。 */
    EMPTY_FILE,

    /** 原始文本行数超过 [ReplaceImportLimits.MAX_LINES]。 */
    LINES_OVER_LIMIT,

    /** 解析出的候选规则条数超过 [ReplaceImportLimits.MAX_RULES]。 */
    RULES_OVER_LIMIT,
}

/**
 * 导入校验链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ReplaceImportLimits {

    /**
     * 原始导入文本行数上限（含注释行与空白行，条，含本值）。
     *
     * 兜底说明：规格切片与词库格式文档未给替换规则导入行数上限，此处兜底取 500；贴入文本为有界校验载荷，
     * 超量整批拒绝，避免超大文本拖垮逐行校验与后续留痕。取值覆盖常用分组量级，与高亮规则迁移条目上限
     * （`ui/highlight/HighlightRuleTransferMachine.kt` `MAX_ENTRIES = 200`）同属导入侧有界队列。
     */
    const val MAX_LINES: Int = 500

    /**
     * 解析出的候选规则条数上限（条，含本值）。
     *
     * 兜底说明：规格切片未给替换规则导入规则数上限，此处兜底取 200；候选规则为有界迁入列表，超量整批拒绝，
     * 避免一次贴入成百上千条规则撑大迁入与库内比对面。取值对齐高亮规则迁移条目上限 200；执行侧规则数上限
     * （WB35 `MAX_RULE_COUNT = 50`）属裁决执行队列口径，与本导入侧上限不混用。
     */
    const val MAX_RULES: Int = 200
}

/**
 * 导入校验状态机的全部状态；消费方必须穷尽分支，禁止漏分支后回退默认值。
 *
 * 终态四支：[ImportedComplete]（全合法）/ [PartialFailed]（部分合法）/ [AllFailed]（全失败）/
 * [Rejected]（空文件或超上限整批拒绝）。
 */
sealed interface ReplaceImportState {

    /**
     * 导入完成：规则全部通过校验；有效规则按行号升序稳定排列，去重数随态携带。
     *
     * @property valid 通过校验、可迁入的规则清单，按来源行号升序稳定排列
     * @property validCount 有效规则计数，与 [valid] 长度一致
     * @property dedupCount 同名同串被去重丢弃的规则条数（保留先出现者）
     */
    data class ImportedComplete(
        val valid: List<ReplaceImportRuleEntry>,
        val validCount: Int,
        val dedupCount: Int,
    ) : ReplaceImportState

    /**
     * 部分失败：既有可迁入规则，也有带行号的失败明细；两类清单各自独立计数，失败行不静默丢弃。
     *
     * @property valid 通过校验、可迁入的规则清单，按来源行号升序稳定排列
     * @property invalid 未通过校验的行明细，行号从 1 起，按行号升序排列
     * @property validCount 有效规则计数，与 [valid] 长度一致
     * @property invalidCount 失败行计数，与 [invalid] 长度一致
     * @property dedupCount 同名同串被去重丢弃的规则条数
     */
    data class PartialFailed(
        val valid: List<ReplaceImportRuleEntry>,
        val invalid: List<ReplaceImportInvalidEntry>,
        val validCount: Int,
        val invalidCount: Int,
        val dedupCount: Int,
    ) : ReplaceImportState

    /**
     * 全部失败：收到规则行但无一条通过校验；失败明细逐条带回行号，不空态兜底。
     *
     * @property invalid 未通过校验的行明细，按行号升序排列
     * @property invalidCount 失败行计数，与 [invalid] 长度一致
     */
    data class AllFailed(
        val invalid: List<ReplaceImportInvalidEntry>,
        val invalidCount: Int,
    ) : ReplaceImportState

    /**
     * 拒绝：空文件 / 行数超上限 / 规则数超上限；带原因码、人读明细、收到数量与上限值，不回退默认空态。
     *
     * @property reason 拒绝归类
     * @property message 人读明细，记录拒绝时的具体取值
     * @property receivedCount 实际收到的行数或候选规则条数
     * @property limit 触发拒绝的上限值（取自 [ReplaceImportLimits]）
     */
    data class Rejected(
        val reason: ImportRejectReason,
        val message: String,
        val receivedCount: Int,
        val limit: Int,
    ) : ReplaceImportState
}

/**
 * 状态机事件（sealed 两类）；归约器按 `(state, event)` 纯函数迁移，不持有可变状态。
 */
sealed interface ReplaceImportEvent {

    /**
     * 提交一段待校验的导入纯文本；归约器当场完成逐行解析与校验。
     *
     * @property text 待校验文本（只读入参，归约器绝不回写）
     */
    data class ImportSubmitted(val text: String) : ReplaceImportEvent

    /** 退出校验，回到无上下文基线（空拒绝态），不保留上一批规则。 */
    data object Reset : ReplaceImportEvent
}
