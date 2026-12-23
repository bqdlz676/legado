package io.legado.app.core.host.latticeangle

/**
 * 菱格压印 · 菱角与对角线模型（纯 JVM 整数，三角函数走查表）。
 *
 * 口径：菱边长与菱角（整数度，0..180）确定一个菱形；余弦以千分比整数查表，
 * 两条对角线由余弦定理配整数开方求得；短对角线小于边长即判过扁。本包不引用其他 host 包。
 */

/**
 * 角度测算快照（不可变，外部只读）。
 *
 * @property edge 菱边长（同一单位整数）。
 * @property angle 输入菱角（度）。
 * @property acute 锐化角 = min(angle, 180 - angle)。
 * @property diagShort 短对角线整数长（向下取整）。
 * @property diagLong 长对角线整数长（向下取整）。
 * @property flat 短对角线是否小于边长（过扁）。
 * @property suggestAngle 建议角：过扁回正到 60 度，否则保持原角。
 * @property nowMs 调用方传入的时间戳毫秒，宿主不读取系统时钟。
 */
data class AngleLayout(
    val edge: Int,
    val angle: Int,
    val acute: Int,
    val diagShort: Int,
    val diagLong: Int,
    val flat: Boolean,
    val suggestAngle: Int,
    val nowMs: Long,
)

/** 事件封闭集合：视觉侧发动作，角度规则收口在 [LatticeangleHost]。 */
sealed interface AngleEvent {
    /** 按边长与菱角测算对角线；nowMs 由调用方注入。 */
    data class Measure(val edge: Int, val angle: Int, val nowMs: Long) : AngleEvent

    /** 输入非法，落 Failed。 */
    data class Fault(val reason: String, val nowMs: Long) : AngleEvent

    /** 复位：清空测算结果。 */
    data object Reset : AngleEvent
}

/** 本包内收口标记。[PLAIN] 比例正常；[FLAT] 过扁；[INVALID] 请求非法；[DEGRADED] 退化形态。 */
enum class AngleVerdict { PLAIN, FLAT, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 比例正常；[Degraded] 过扁或退化；[Empty] 边长为 0；[Failed] 边长为负或角度越界。
 */
enum class AngleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
