package io.legado.app.core.host.rubgrain

/** 墨色结论类别：Balanced 浓淡适中；Heavy 过浓；Flat 纸面平坦无凹凸；Rejected 脏数据。 */
enum class GrainKind { Balanced, Heavy, Flat, Rejected }

/** 一轮墨色测算结果；messageKey 供文案表回查，suggestion 为给排版层的兜底建议。 */
data class GrainResult(
    val grain: Int,
    val pressure: Int,
    val density: Int,
    val tooHeavy: Boolean,
    val suggestedPressure: Int,
    val kind: GrainKind,
    val messageKey: String,
    val suggestion: String,
    val nowMs: Long,
)

/** 事件封闭集合：测算墨色 / 复位。 */
sealed interface RubgrainEvent {
    /** grain 纸上凹凸度 0–1000；pressure 压印力 0–1000。 */
    data class Assess(
        val grain: Int,
        val pressure: Int,
        val nowMs: Long,
    ) : RubgrainEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : RubgrainEvent
}

/** 处置标记：OK 适中；HEAVY 过浓；FLAT 平坦；REJECTED/FAILED 脏数据。 */
enum class GrainMark { OK, HEAVY, FLAT, REJECTED, FAILED }

/** 宿主显式四态：Ready 浓淡适中 / Degraded 过浓降级 / Empty 纸面平坦 / Failed 越界非法。 */
enum class RubgrainStage { Ready, Degraded, Empty, Failed }
