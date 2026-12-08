package io.legado.app.core.host.exlibblank

/**
 * 藏书票空态契约（纯 JVM：票尺寸为 0 / 签名为空 / 时间缺失 → 文案键 + 处置建议）。
 *
 * 本包与其他 host 子目录互不 import：空态类别、状态快照、事件封闭集合、处置标记、
 * 四态枚举各自在此声明，不持有 UI / 平台类型。
 */

/** 空态类别：齐备 / 票尺寸为 0 / 签名为空 / 时间缺失。 */
enum class BlankKind {
    NONE,

    /** 票宽或票高为 0（判据①）。 */
    PLATE_ZERO,

    /** 笔迹点数为 0，署名未签（判据②）。 */
    SIGN_EMPTY,

    /** 封笔时间戳缺失（判据③）。 */
    TIME_MISSING,
}

/** 空态判定快照（不可变，外部只读）。 */
data class ExlibblankState(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val code: Int,
)

/** 事件封闭集合：探测空态、复位；迁移规则收口在 [ExlibblankHost]。 */
sealed interface ExlibblankEvent {
    /** 探测：票宽票高、笔迹点数、时间戳是否在场（判据①②③）。 */
    data class Detect(
        val plateW: Int,
        val plateH: Int,
        val signLen: Int,
        val hasTime: Boolean,
    ) : ExlibblankEvent

    /** 复位到默认态。 */
    data object Reset : ExlibblankEvent
}

/** 处置标记：齐备 / 空态兜底 / 拒入。 */
enum class ExlibblankMark {
    PLAIN,

    /** 命中三类空态之一，走空态文案与建议。 */
    BLANK,

    /** 负尺寸或负笔迹点数拒入，或 Failed 态挡回。 */
    REJECTED,
}

/** 宿主四态：Ready(齐备) / Degraded(预留) / Empty(命中空态) / Failed(负参数)。 */
enum class ExlibblankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
