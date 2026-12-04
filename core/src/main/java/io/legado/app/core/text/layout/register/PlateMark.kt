package io.legado.app.core.text.layout.register

/**
 * 套印版别：[BLACK] 墨版正文，[VERMILION] 朱版评点。
 * 朱墨两版分开刻、分别印，叠印后两框的对位偏差即本层要量的对象。
 */
enum class PlateLayer {

    /** 墨版：正文黑字。 */
    BLACK,

    /** 朱版：评点圈点红字。 */
    VERMILION;

    companion object {

        /** 层名归一：未知名 / null 不另立层，回落 [BLACK] 并留痕 assumed。 */
        fun parse(raw: String?): Pair<PlateLayer, Boolean> =
            when (raw?.trim()?.uppercase()) {
                "BLACK" -> BLACK to false
                "VERMILION" -> VERMILION to false
                else -> BLACK to true
            }
    }
}

/**
 * 版标记：单版上一个待对位元素的外接框（值语义，构造后不可变）。
 *
 * 〔非法口径〕三类坏标记一律标 [invalid]，下游对位必须跳过：
 * - 层名未知：归 [PlateLayer.BLACK] 并标 [assumed]，不凭空立层；
 * - 宽或高 ≤0（含非有限）：无面积，两框谈不上重叠对位；
 * - 坐标非有限（NaN / ±∞）：x、y 归 0 并标 [clamped]，坏坐标不得进距离公式。
 *
 * @property layer 归一后的版别；未知层回落 BLACK。
 * @property x 框左沿（px）；非有限归 0。
 * @property y 框上沿（px）；非有限归 0。
 * @property w 框宽（px）；≤0 即无面积。
 * @property h 框高（px）；≤0 即无面积。
 * @property invalid 坏标记：不可参与对位，统计记 invalid。
 * @property assumed 层名未知回落 BLACK 的留痕。
 * @property clamped 坐标非有限归 0 的留痕。
 */
data class PlateMark(
    val layer: PlateLayer,
    val x: Double,
    val y: Double,
    val w: Double,
    val h: Double,
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
) {

    /** 可否进对位：坏标记一律不参与，避免拿无面积 / 坏坐标的框去算偏差。 */
    val usable: Boolean get() = !invalid

    companion object {

        /**
         * 由原始层名与几何拼标记：坏几何留痕不抛异常，回落值不回写上层输入。
         */
        fun of(layerRaw: String?, x: Double, y: Double, w: Double, h: Double): PlateMark {
            val (layer, assumed) = PlateLayer.parse(layerRaw)
            val coordFinite = x.isFinite() && y.isFinite()
            val clamped = !coordFinite
            val safeX = if (coordFinite) x else 0.0
            val safeY = if (coordFinite) y else 0.0
            val areaValid = w.isFinite() && h.isFinite() && w > 0.0 && h > 0.0
            val invalid = assumed || !areaValid || clamped
            return PlateMark(
                layer = layer,
                x = safeX,
                y = safeY,
                w = w,
                h = h,
                invalid = invalid,
                assumed = assumed,
                clamped = clamped,
            )
        }
    }
}
