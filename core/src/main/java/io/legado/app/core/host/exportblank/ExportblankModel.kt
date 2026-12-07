package io.legado.app.core.host.exportblank

/**
 * 批注划线导出 · 空态判定模型（无划线 / 范围为空 / 全部重复三类空态的文案键与建议）。
 * 纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明判定结果与动作集合，
 * 不引用其他 host 包。
 */

/** 空态种类：NONE 非空可导出；NO_MARKS 无划线；RANGE_EMPTY 范围内无命中；ALL_DUPLICATES 全部为重复条目。 */
enum class BlankKind { NONE, NO_MARKS, RANGE_EMPTY, ALL_DUPLICATES }

/**
 * 空态建议（不可变，外部只读）。
 *
 * @property kind 命中的空态种类。
 * @property copyKey 文案键，供壳层接 i18n 取词。
 * @property suggestion 兜底建议文案。
 */
data class BlankAdvice(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
)

/**
 * 空态判定报告快照（不可变，外部只读）。
 *
 * @property advice 本次命中的建议。
 * @property markCount 全部划线条目数。
 * @property rangeCount 范围内命中条目数。
 * @property duplicateCount 被判为重复的条目数。
 */
data class BlankReport(
    val advice: BlankAdvice,
    val markCount: Int,
    val rangeCount: Int,
    val duplicateCount: Int,
)

/** 事件封闭集合：视觉侧发动作，空态规则收口在 [ExportblankHost]。 */
sealed interface BlankEvent {

    /** 按四类计数判定空态。 */
    data class Assess(
        val markCount: Int,
        val rangeCount: Int,
        val duplicateCount: Int,
        val totalCount: Int,
    ) : BlankEvent

    /** 数据源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : BlankEvent

    /** 复位：清空判定报告。 */
    data object Reset : BlankEvent
}

/** 处置标记：READY 可导出；NO_MARK 无划线；RANGE 范围空；DUP 全重复；INVALID 计数非法。 */
enum class BlankVerdict { READY, NO_MARK, RANGE, DUP, INVALID }

/** 宿主四态：Ready 非空可导出；Degraded 计数不一致；Empty 命中空态；Failed 数据源缺失。 */
enum class BlankStage { Ready, Degraded, Empty, Failed }
