package io.legado.app.core.text.layout.folded

/**
 * 筒子页对折规格：单页尺寸、中缝宽、爬移上限、每帖叶数。
 *
 * 〔坐标系〕摊开幅面左页槽 x∈[0, sheetW]、右页槽 x∈[sheetW, 2·sheetW]，y∈[0, sheetH]，
 * y 向下；中缝 gutterW 跨在折线两侧，左右页各让半个中缝。sheetW/sheetH 是半张纸对折
 * 后的单页宽高，不是整幅宽。
 *
 * 〔纯度承诺〕纯算术与数据快照，无 IO、无 clock、无随机；不引用兄弟包与平台类型。
 */
data class FoldSpec(
    val sheetW: Double,
    val sheetH: Double,
    val gutterW: Double,
    val creepPx: Double,
    val perGather: Int,
    val invalid: Boolean,
    val clamped: Boolean,
    val tooTight: Boolean,
) {

    companion object {

        /** 每帖叶数不达标时的回落默认值。 */
        const val DEFAULT_PER_GATHER = 8

        /** 中缝宽占单页宽的上限：再宽则两页版心被中缝吃光，压到该比例。 */
        const val GUTTER_RATIO_CAP = 0.3

        /** 非法规格：尺寸或帖数不达标时返回，尺寸归零、帖数回落默认，其余标记清零。 */
        val None: FoldSpec =
            FoldSpec(
                sheetW = 0.0,
                sheetH = 0.0,
                gutterW = 0.0,
                creepPx = 0.0,
                perGather = DEFAULT_PER_GATHER,
                invalid = true,
                clamped = false,
                tooTight = false,
            )

        /**
         * 归一化规格：负中缝钳 0 标 [clamped]；中缝超单页宽三成压到三成标 [tooTight]；
         * 负爬移钳 0；sheetW/sheetH ≤0 或 perGather ≤0 判 [invalid] 回落 [None]。
         */
        fun of(
            sheetW: Double,
            sheetH: Double,
            gutterW: Double,
            creepPx: Double,
            perGather: Int,
        ): FoldSpec {
            if (sheetW <= 0.0 || sheetH <= 0.0 || perGather <= 0) return None

            var gutter = gutterW
            var clamped = false
            if (gutter < 0.0) {
                gutter = 0.0
                clamped = true
            }

            var tooTight = false
            val tightCap = sheetW * GUTTER_RATIO_CAP
            if (gutter > tightCap) {
                gutter = tightCap
                tooTight = true
            }

            val creep = if (creepPx < 0.0) 0.0 else creepPx

            return FoldSpec(
                sheetW = sheetW,
                sheetH = sheetH,
                gutterW = gutter,
                creepPx = creep,
                perGather = perGather,
                invalid = false,
                clamped = clamped,
                tooTight = tooTight,
            )
        }
    }
}
