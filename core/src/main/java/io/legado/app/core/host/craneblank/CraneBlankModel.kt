package io.legado.app.core.host.craneblank

/**
 * 鹤纹空态包：收口翼展为零、羽数非法、颈长为零三种空态，给出文案键与建议文案。
 * 纯 JVM 纯整数，本包独立声明，不依赖其他包间符号。
 */

/** 空态种类：NONE 未收口；WINGSPAN_ZERO 翼展为零；FEATHER_ILLEGAL 羽数非法；NECK_ZERO 颈长为零。 */
enum class BlankKind {
    NONE,
    WINGSPAN_ZERO,
    FEATHER_ILLEGAL,
    NECK_ZERO,
}

/**
 * 空态收口结果（禁 null 兜底）。
 *
 * @property blankKind 空态种类。
 * @property copyKey 文案键，供壳层取展示文案。
 * @property advice 建议文案键，供壳层取补救建议。
 * @property nowMs 触发时刻（入参透传，不取系统时钟）。
 */
data class CraneBlankResult(
    val blankKind: BlankKind,
    val copyKey: String,
    val advice: String,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [CraneBlankHost]。 */
sealed interface CraneBlankEvent {

    /** 翼展为零空态。 */
    data class WingspanZero(val nowMs: Long) : CraneBlankEvent

    /** 羽数非法空态。 */
    data class FeatherIllegal(val nowMs: Long) : CraneBlankEvent

    /** 颈长为零空态。 */
    data class NeckZero(val nowMs: Long) : CraneBlankEvent

    /** 复位：清空收口结果（累计统计不清零）。 */
    data object Reset : CraneBlankEvent
}

/** 收口标记：NONE 未收口；WINGSPAN_ZERO 翼展为零；FEATHER_ILLEGAL 羽数非法；NECK_ZERO 颈长为零。 */
enum class CraneBlankMark {
    NONE,
    WINGSPAN_ZERO,
    FEATHER_ILLEGAL,
    NECK_ZERO,
}

/** 宿主显式四态：Ready 已收口合规；Degraded 预留；Empty 数值类空态；Failed 非法类空态。 */
sealed interface CraneBlankStage {

    data object Ready : CraneBlankStage

    data object Degraded : CraneBlankStage

    data object Empty : CraneBlankStage

    data object Failed : CraneBlankStage
}
