package io.legado.app.core.host.exlibsign

/**
 * 签名笔迹度量契约（纯 JVM：笔迹点数与封笔时间戳 nowMs → 笔迹长度、封笔时刻、是否过期）。
 *
 * 本包与其他 host 子目录互不 import：采样点、状态快照、事件封闭集合、处置标记、
 * 四态枚举各自在此声明；时间一律由 nowMs 入参带入，不取系统时钟。
 */

/** 笔迹采样点（不可变）：x/y 整数坐标，atMs 为采样时刻毫秒。 */
data class StrokePoint(
    val x: Int,
    val y: Int,
    val atMs: Long,
)

/** 笔迹度量快照（不可变，外部只读）。 */
data class ExlibsignState(
    val points: List<StrokePoint>,
    val strokeLength: Int,
    val sealMs: Long,
    val ageMs: Long,
    val expired: Boolean,
)

/** 事件封闭集合：落签、推进当前时刻、复位；迁移规则收口在 [ExlibsignHost]。 */
sealed interface ExlibsignEvent {
    /** 落签：笔迹采样点序列与封笔时刻 sealMs（判据①②）。 */
    data class Sign(
        val points: List<StrokePoint>,
        val sealMs: Long,
    ) : ExlibsignEvent

    /** 推进当前时刻 nowMs，据此计算龄期与是否过期（判据③④）。 */
    data class Tick(val nowMs: Long) : ExlibsignEvent

    /** 复位到无签态。 */
    data object Reset : ExlibsignEvent
}

/** 处置标记：常规 / 已过期 / 笔迹过短 / 封笔时刻在未来 / 拒入。 */
enum class ExlibsignMark {
    PLAIN,

    /** 龄期超过过期阈 60000 ms（判据④）。 */
    EXPIRED,

    /** 采样点少于 2，构不成笔迹（判据①）。 */
    SHORT,

    /** 封笔时刻晚于当前时刻，时钟倒挂（判据③）。 */
    FUTURE,

    /** 负时间戳拒入，或 Failed 态挡回。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(已过期) / Empty(笔迹过短) / Failed(时间倒挂或负戳)。 */
enum class ExlibsignStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
