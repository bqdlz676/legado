package io.legado.app.core.text.layout.dropcap

import kotlin.math.coerceAtLeast

/**
 * 首字下沉规格：正文字号、下沉行数、占列数；下沉字号由「行数 × 行高」估算。
 *
 * 〔钳制口径〕sinkLines / columns 小于 1 一律钳到 1，并置 [clamped]；零与负值是坏配置，
 * 本层不抛异常，按最小有效档落版——章节首字坏配置不该拖垮整条分页链路。
 * 〔估算口径〕capSizePx = sinkLines × lineHeightPx：下沉字 em 盒要纵向盖住被沉的几行正文，
 * 真实字形溢出（字面大于 em）由渲染层按度量回贴，本层只给格占估算。
 *
 * @property bodySizePx 正文字号（em 宽，px）。
 * @property sinkLines 下沉跨的正文行数；钳制后 ≥ 1。
 * @property columns 下沉字横向占的正文字位列数；钳制后 ≥ 1。
 * @property lineHeightPx 正文单行行高（px），由调用方按字号 × 行距比注入。
 * @property capSizePx 下沉字 em 字号估算值。
 * @property clamped 是否有任一原始参数被钳制。
 */
data class DropSpec(
    val bodySizePx: Float,
    val sinkLines: Int,
    val columns: Int,
    val lineHeightPx: Float,
    val capSizePx: Float,
    val clamped: Boolean,
) {

    companion object {

        /**
         * 由原始规格构造；sinkLines / columns 越下界钳到 1。
         *
         * @param bodySizePx 正文字号（px）；非正输入不回改，由调用方保证度量有效。
         * @param sinkLines 原始下沉行数。
         * @param columns 原始占列数。
         * @param lineHeightPx 正文单行行高（px）。
         */
        fun of(
            bodySizePx: Float,
            sinkLines: Int,
            columns: Int,
            lineHeightPx: Float,
        ): DropSpec {
            val safeLines = sinkLines.coerceAtLeast(1)
            val safeColumns = columns.coerceAtLeast(1)
            val clamped = safeLines != sinkLines || safeColumns != columns
            val capSizePx = safeLines * lineHeightPx
            return DropSpec(
                bodySizePx = bodySizePx,
                sinkLines = safeLines,
                columns = safeColumns,
                lineHeightPx = lineHeightPx,
                capSizePx = capSizePx,
                clamped = clamped,
            )
        }
    }
}
