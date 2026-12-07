package io.legado.app.core.host.sigblank

/**
 * 折标空态包：帖号为零、每帖页数为零、页高非法三种空态归类文案键与建议，纯 JVM 纯整数，本包独立声明。
 */

/** 空态归类：NONE 无空态；SIG_ZERO 帖号为零；PAGES_ZERO 每帖页数为零；HEIGHT_ILLEGAL 页高非法。 */
enum class BlankKind {
    NONE,
    SIG_ZERO,
    PAGES_ZERO,
    HEIGHT_ILLEGAL,
}

/**
 * 空态判定结果（禁 null，文案键与建议均为空串表示无提示）。
 *
 * @property sigNo 帖号原值。
 * @property pagesPerSig 每帖页数原值。
 * @property pageHeight 页高原值。
 * @property kind 归类。
 * @property copyKey 文案键。
 * @property advice 修复建议。
 * @property blocked 是否被空态拦截不可排版。
 */
data class BlankResult(
    val sigNo: Int,
    val pagesPerSig: Int,
    val pageHeight: Int,
    val kind: BlankKind,
    val copyKey: String,
    val advice: String,
    val blocked: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [SigblankHost]。 */
sealed interface SigBlankEvent {

    /** 检视一组折标入参；帖号或页数负值落 Failed，三类空态落 Empty。 */
    data class Inspect(
        val sigNo: Int,
        val pagesPerSig: Int,
        val pageHeight: Int,
        val nowMs: Long,
    ) : SigBlankEvent

    /** 复位：清空判定结果（累计统计不清零）。 */
    data object Reset : SigBlankEvent
}

/** 收口标记：READY 正常；SHORT 页高偏矮；SIG_ZERO 帖号为零；PAGES_ZERO 页数为零；HEIGHT_ILLEGAL 页高非法；INVALID 入参非法。 */
enum class SigBlankMark {
    READY,
    SHORT,
    SIG_ZERO,
    PAGES_ZERO,
    HEIGHT_ILLEGAL,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 页高偏矮；Empty 三类空态；Failed 入参非法。 */
sealed interface SigBlankStage {

    data object Ready : SigBlankStage

    data object Degraded : SigBlankStage

    data object Empty : SigBlankStage

    data object Failed : SigBlankStage
}
