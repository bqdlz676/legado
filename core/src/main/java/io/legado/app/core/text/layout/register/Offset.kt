package io.legado.app.core.text.layout.register

import kotlin.math.hypot

/**
 * 两版对位偏差回执：墨版与朱版同一元素外接框的横向、纵向差与欧氏距离。
 *
 * 〔缺失口径〕任一侧标记为 null 或不可用时返回 null：缺一边不能凑出偏差，
 * 假偏差比没有偏差更糟（会把缺标误判成错版）；missing 计数由上层按 null 记。
 *
 * 〔大小口径〕两框宽高不一致标 [sizeDiff]：大小不同多半不是同一元素，
 * 此时几何偏差只留痕、不可作为可信对位量。
 *
 * @property black 参与比对的墨版标记。
 * @property vermilion 参与比对的朱版标记。
 * @property dx 横向偏差（朱 − 墨，px）。
 * @property dy 纵向偏差（朱 − 墨，px）。
 * @property distance 两框锚点欧氏距离（px）。
 * @property dw 宽差（朱 − 墨，px）。
 * @property dh 高差（朱 − 墨，px）。
 * @property sizeDiff 两框宽或高不一致。
 * @property perfect 偏差距离为 0，两框锚点重合。
 */
data class PairOffset(
    val black: PlateMark,
    val vermilion: PlateMark,
    val dx: Double,
    val dy: Double,
    val distance: Double,
    val dw: Double,
    val dh: Double,
    val sizeDiff: Boolean,
    val perfect: Boolean,
) {

    companion object {

        /**
         * 算两版偏差：锚点取框左上角；dx = 朱 − 墨，dy 同理。
         * 任一侧缺失 / 不可用返 null，不给假偏差。
         */
        fun offset(black: PlateMark?, vermilion: PlateMark?): PairOffset? {
            if (black == null || vermilion == null || !black.usable || !vermilion.usable) {
                return null
            }
            val dx = vermilion.x - black.x
            val dy = vermilion.y - black.y
            val dw = vermilion.w - black.w
            val dh = vermilion.h - black.h
            val sizeDiff = dw != 0.0 || dh != 0.0
            val distance = hypot(dx, dy)
            return PairOffset(
                black = black,
                vermilion = vermilion,
                dx = dx,
                dy = dy,
                distance = distance,
                dw = dw,
                dh = dh,
                sizeDiff = sizeDiff,
                perfect = distance == 0.0,
            )
        }
    }
}
