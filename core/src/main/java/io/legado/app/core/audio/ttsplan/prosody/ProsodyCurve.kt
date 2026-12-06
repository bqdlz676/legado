package io.legado.app.core.audio.ttsplan.prosody

/**
 * 语速 / 音高曲线模型（纯 JVM 数据件）。
 *
 * 为什么存在：一段朗读的语速音高要沿位置展开成曲线关键点；模型独立成件，供规划器
 * 出包络、供接线层按位置取样。position 为段内归一化位置 0f..1f。
 */

/** 曲线关键点：段内位置 + 语速倍率 + 音高倍率。 */
data class ProsodyPoint(
    val position: Float,
    val speed: Float,
    val pitch: Float,
)

/** 一段朗读的韵律参数请求；speed / pitch 为 null 表示本段缺参数，沿继承规则兜底。 */
data class ProsodyRequest(
    val label: String,
    val speed: Float? = null,
    val pitch: Float? = null,
)

/** 规划器解析后的一段韵律：参数已钳制、缺项已继承；标记各参数来源便于复核。 */
data class ResolvedSegment(
    val index: Int,
    val label: String,
    val speed: Float,
    val pitch: Float,
    val inheritedSpeed: Boolean,
    val inheritedPitch: Boolean,
)

/** 相邻两段之间的衔接记录：两端参数 + 是否平滑（差值在容差内视为无跳变）。 */
data class ProsodyTransition(
    val fromIndex: Int,
    val toIndex: Int,
    val fromSpeed: Float,
    val toSpeed: Float,
    val fromPitch: Float,
    val toPitch: Float,
    val smooth: Boolean,
)
