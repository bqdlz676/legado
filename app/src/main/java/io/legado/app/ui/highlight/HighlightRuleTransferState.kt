package io.legado.app.ui.highlight

/**
 * 待迁移的一条高亮规则：导入导出校验状态机的纯模型，不挂 JSON 解析器与 Room 实体。
 *
 * 为什么存在：既有导入链路直接把贴入文本反序列化为 [io.legado.app.data.entities.HighlightRule]，
 * 解析与校验耦合在 ViewModel 里（C2R3 导出口令未接、C2R4 导入不可编辑）；本模型把
 * 规则条目抽成可被纯函数逐条校验的中立结构，供导入校验与导出令牌两条链路共用。
 *
 * @property name 规则名；空白视为非法，不做默认兜底。
 * @property pattern 匹配正则表达式文本；是否可编译由状态机逐条校验。
 * @property markTier 五档标记档位下标，取值 0 直到 [HighlightMark.MARK_COUNT] - 1，
 * 顺序与 [HighlightMark.entries] 一一对应；越界视为非法。
 * @property enabled 启用位；false 表示规则暂不生效，仍可迁入。
 */
data class HighlightRuleTransferEntry(
    val name: String,
    val pattern: String,
    val markTier: Int,
    val enabled: Boolean,
)

/** 单条校验失败的原因；每个分支对应一类显式边界，禁止静默跳过或回退默认值。 */
enum class TransferInvalidReason {
    /** 规则名为空或纯空白。 */
    EMPTY_NAME,

    /** 正则文本为空，或编译抛出正则语法异常。 */
    REGEX_SYNTAX,

    /** 标记档位下标落在五档范围之外。 */
    TIER_OUT_OF_RANGE,

    /** 规则名与已保留条目重名；按合并策略只保留先出现的一条。 */
    DUPLICATE_NAME,
}

/**
 * 校验未通过的条目：必须带原始行号（从 1 起）与原因，便于定位回贴入的原文位置。
 *
 * @property lineNumber 条目在导入批次中的行号，从 1 开始计数。
 * @property reason 失败归类；消费方按分支给提示，不做笼统报错。
 * @property message 人读明细，记录失败时的具体取值。
 * @property raw 原始条目；非法条目不丢弃，原样带回供编辑返修，null 仅用于结构本身无法解析的场景。
 */
data class HighlightRuleInvalidEntry(
    val lineNumber: Int,
    val reason: TransferInvalidReason,
    val message: String,
    val raw: HighlightRuleTransferEntry?,
)

/** 失败态的归类；与逐条非法原因分开，描述整批 / 令牌链路层面的边界。 */
enum class TransferFailureReason {
    /** 导入批次为空，没有任何条目可校验。 */
    EMPTY_INPUT,

    /** 复核令牌与按条目重算的摘要不一致。 */
    TOKEN_MISMATCH,

    /** 复核时声明的条目数与实际条目数不一致。 */
    COUNT_MISMATCH,
}

/**
 * 规则迁移校验状态机的全部状态；消费方必须穷尽分支，禁止漏分支后回退默认值。
 *
 * 生命周期：[Idle] → [PendingImport] → [Validating] → 终态
 * （[PartialValid] / [AllInvalid] / [ExportReady] / [RejectedOverLimit] / [Failed]）。
 */
sealed interface HighlightRuleTransferState {

    /** 空闲：尚未接收任何待迁移规则。 */
    object Idle : HighlightRuleTransferState

    /** 待导入：已收到原始条目批次，尚未开始逐条校验。 */
    data class PendingImport(
        /** 收到的条目总数。 */
        val receivedCount: Int,
    ) : HighlightRuleTransferState

    /** 校验中：逐条编译正则、核档位与重名的过渡态。 */
    data class Validating(
        /** 待校验条目总数。 */
        val totalCount: Int,
    ) : HighlightRuleTransferState

    /** 部分合法：既有可迁入条目，也有带行号的非法明细。 */
    data class PartialValid(
        /** 通过校验、可迁入的条目，保持原始先后顺序。 */
        val valid: List<HighlightRuleTransferEntry>,
        /** 未通过校验的条目明细，行号从 1 起。 */
        val invalid: List<HighlightRuleInvalidEntry>,
        /** 合法条目计数，与 [valid] 长度一致。 */
        val validCount: Int,
        /** 非法条目计数，与 [invalid] 长度一致。 */
        val invalidCount: Int,
    ) : HighlightRuleTransferState

    /** 全部非法：收到条目但无一条可迁入；明细逐条带回行号。 */
    data class AllInvalid(
        /** 未通过校验的条目明细。 */
        val invalid: List<HighlightRuleInvalidEntry>,
        /** 非法条目计数，与 [invalid] 长度一致。 */
        val invalidCount: Int,
    ) : HighlightRuleTransferState

    /** 导出就绪：已生成确定性令牌，令牌摘要与条目数必须互相对应。 */
    data class ExportReady(
        /** 导出令牌：条目规范化摘要的定长十六进制前缀。 */
        val token: String,
        /** 条目数，必须与 [entries] 长度一致。 */
        val entryCount: Int,
        /** 进入导出批次的条目。 */
        val entries: List<HighlightRuleTransferEntry>,
    ) : HighlightRuleTransferState

    /** 超量拒绝：条目数超过上限，整批不进入逐条校验。 */
    data class RejectedOverLimit(
        /** 实际收到的条目数。 */
        val receivedCount: Int,
        /** 允许的条目上限。 */
        val limit: Int,
    ) : HighlightRuleTransferState

    /** 失败：整批 / 令牌链路边界异常，带原因与人读明细，不回退默认值。 */
    data class Failed(
        /** 失败归类。 */
        val reason: TransferFailureReason,
        /** 人读明细，记录失败时的具体取值。 */
        val message: String,
    ) : HighlightRuleTransferState
}
