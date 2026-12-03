package io.legado.app.core.text.layout.figure

import kotlin.math.min

/**
 * 图版排版度量：版心宽高、正文字号、图注字号倍数、图与图注间距。
 *
 * 为什么全部注入：本层是纯算法内核，不读全局设置、不绑主题；同一套裁决可在 JVM 单测与
 * 渲染层各自喂入不同度量复算，避免排版口径散落到设置读取处。
 */
data class FigureMetrics(
    val contentWidth: Float,
    val contentHeight: Float,
    val bodyFontSize: Float,
    val captionRatio: Float = 0.85f,
    val captionGap: Float = 6f,
)

/**
 * 整版图元：原图标识、原始尺寸、图注、图序、图组号，以及版心内缩放后的尺寸。
 *
 * 〔缩放口径〕先按版心宽等比缩；宽缩后仍超版心高，再按版心高二次缩，记 [shrunk]。
 * 为什么不放大：版心是版边内可印区，原图小于版心时保持原尺寸，避免位图被拉伸糊化；
 * 二次按高缩是竖长图（星图、地图纵幅）的兜底，标记出来供统计与回溯辨认。
 *
 * @property rawWidth 原图宽（注入即原样存，不回改）。
 * @property rawHeight 原图高。
 * @property caption 注文原文，可空；图序前缀由编号层另给。
 * @property figureNo 图序标（如「图一」），可空。
 * @property groupId 图组号；同号诸图必须连续同页，null 为单图。
 * @property width 版心内宽。
 * @property height 版心内高。
 * @property scale 最终缩放比（相对原图）。
 * @property shrunk 是否因超版心高二次按高缩。
 */
data class FigureBox(
    val id: String,
    val rawWidth: Float,
    val rawHeight: Float,
    val caption: String?,
    val figureNo: String?,
    val groupId: String?,
    val width: Float,
    val height: Float,
    val scale: Float,
    val shrunk: Boolean,
) {

    companion object {

        /**
         * 由原图度量构造版心内图框；原图宽或高非正（0、负、非有限数）返回 null，不抛。
         *
         * 为什么零尺寸不抛：残缺图源是线上常见坏数据，图版层宁可跳过该图，
         * 也不让一条分页链路因单张坏图整体崩掉；跳过责任在上层过滤 null。
         */
        fun of(
            id: String,
            width: Float,
            height: Float,
            caption: String? = null,
            figureNo: String? = null,
            groupId: String? = null,
            metrics: FigureMetrics,
        ): FigureBox? {
            if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) return null

            val byWidth = min(1f, metrics.contentWidth / width)
            val heightRatio = metrics.contentHeight / height
            val heightBinds = heightRatio < byWidth
            val scale = if (heightBinds) min(1f, heightRatio) else byWidth

            return FigureBox(
                id = id,
                rawWidth = width,
                rawHeight = height,
                caption = caption,
                figureNo = figureNo,
                groupId = groupId,
                width = width * scale,
                height = height * scale,
                scale = scale,
                shrunk = heightBinds,
            )
        }
    }
}
