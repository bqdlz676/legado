package io.legado.app.core.host.cloudstep

/**
 * 涡卷测算结果。
 *
 * ringCount：半径内可容纳的涡圈数（每圈占两个线宽，向下取整）；
 * blurry：线宽大于半径之三分之一时判定为糊涡；
 * suggestedLineWidth：糊涡时取半径之三分之一（至少一像素），否则沿用现线宽。
 */
data class CloudStepStats(
    val ringCount: Int,
    val blurry: Boolean,
    val suggestedLineWidth: Int
)
