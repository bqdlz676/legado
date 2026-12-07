package io.legado.app.core.host.lockpin

/**
 * 数字口令判定层契约（纯 JVM，不碰哈希存储与生物识别）。
 * 本包只做比对哈希前的规范化与强度判定，不持有 UI / 平台类型，包间互不 import。
 */

/** 规范化与比对结论原因码：拒绝类一律带具体码，不用笼统失败兜底。 */
enum class PinReason {
    /** 规范化通过且比对一致。 */
    OK,

    /** 去空白后为空。 */
    EMPTY,

    /** 含非数字字符。 */
    NON_DIGIT,

    /** 位数少于下限。 */
    TOO_SHORT,

    /** 位数多于上限。 */
    TOO_LONG,

    /** 连续重复 / 顺子等弱口令模式。 */
    WEAK_PATTERN,

    /** 规范化通过但与基准不一致。 */
    MISMATCH,

    /** 尚未登记基准口令，无法比对。 */
    NO_REFERENCE,
}

/**
 * 口令判定快照（不可变，外部只读）。
 *
 * @property reference 规范化后的基准口令。
 * @property normalizedInput 最近一次规范化后的输入。
 * @property matched 最近一次是否比对一致。
 * @property reason 最近一次结论原因码。
 * @property attemptCount 累计比对次数。
 * @property weak 最近一次口令是否命中弱模式。
 */
data class PinState(
    val reference: String,
    val normalizedInput: String,
    val matched: Boolean,
    val reason: PinReason,
    val attemptCount: Int,
    val weak: Boolean,
)

/** 事件封闭集合：登记基准口令、发起一次校验、复位；迁移规则收口在 [LockpinHost]。 */
sealed interface LockpinEvent {
    /** 登记基准口令（原始串，Host 内部去空白规范化）。 */
    data class SetReference(val raw: String) : LockpinEvent

    /** 发起一次口令校验。 */
    data class Check(val raw: String) : LockpinEvent

    /** 复位到未登记、未尝试态。 */
    data object Reset : LockpinEvent
}

/** 处置标记：常规通过 / 拒绝 / 降级(弱口令) / 非法锁定。 */
enum class LockpinMark {
    PLAIN,
    REJECTED,
    DEGRADED,
    INVALID,
}

/** 宿主四态：Ready / Degraded(弱口令或被拒) / Empty(未登记) / Failed(锁定)。 */
enum class LockpinStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
