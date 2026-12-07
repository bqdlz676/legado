package io.legado.app.core.host.lockverify

/**
 * 手势密码判定层契约（纯 JVM，不碰密钥库与生物识别）。
 * 本包只做九宫格点序列比对，不持有 UI / 平台类型，与其他 host 子目录互不 import。
 */

/**
 * 九宫格上的一个落点。
 *
 * @property row 行号，合法区间 [0, 2]（判据③越界）。
 * @property col 列号，合法区间 [0, 2]。
 */
data class GesturePoint(
    val row: Int,
    val col: Int,
)

/** 比对结论原因码：拒绝类一律带具体码，不用笼统失败兜底。 */
enum class VerifyReason {
    /** 比对通过。 */
    OK,

    /** 输入序列为空。 */
    EMPTY_INPUT,

    /** 序列长度不足最小手势长度。 */
    TOO_SHORT,

    /** 序列内出现重复落点。 */
    DUPLICATE_POINT,

    /** 落点坐标越出九宫格。 */
    OUT_OF_BOUNDS,

    /** 与已存序列长度不一致。 */
    LENGTH_MISMATCH,

    /** 长度一致但点序不一致。 */
    SEQUENCE_MISMATCH,

    /** 尚未登记基准手势，无法比对。 */
    NO_REFERENCE,
}

/**
 * 判定快照（不可变，外部只读）。
 *
 * @property reference 已存基准点序列。
 * @property lastInput 最近一次输入点序列。
 * @property matched 最近一次是否比对通过。
 * @property reason 最近一次结论原因码。
 * @property attemptCount 累计比对次数。
 */
data class LockverifyState(
    val reference: List<GesturePoint>,
    val lastInput: List<GesturePoint>,
    val matched: Boolean,
    val reason: VerifyReason,
    val attemptCount: Int,
)

/** 事件封闭集合：登记基准手势、发起一次比对、复位；迁移规则收口在 [LockverifyHost]。 */
sealed interface LockverifyEvent {
    /** 登记已存基准手势序列。 */
    data class DataReady(val reference: List<GesturePoint>) : LockverifyEvent

    /** 发起一次手势比对。 */
    data class Attempt(val input: List<GesturePoint>) : LockverifyEvent

    /** 复位到未登记、未尝试态。 */
    data object Reset : LockverifyEvent
}

/** 处置标记：常规通过 / 拒绝 / 降级 / 非法锁定。 */
enum class LockverifyMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 校验拒绝，原因见 reason。 */
    REJECTED,

    /** 基准已登记但最近一次被拒，处于降级观察态。 */
    DEGRADED,

    /** 连续失败达上限，进入锁定态。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded / Empty(未登记) / Failed(锁定)。 */
enum class LockverifyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
