package io.legado.app.core.text.layout.bookear

/**
 * 书耳贴栏方位：外侧（订口对侧）/ 内侧（订口一侧）。
 */
enum class EarSide {

    /** 外侧：贴书口，翻检时先见书耳。 */
    OUTER,

    /** 内侧：贴订口；对开对读时两侧书耳都在书口一线。 */
    INNER,
}

/**
 * 书耳方位裁决结果。
 *
 * @property side 最终贴栏方位，见 [EarSide]。
 * @property pageIndex 钳后页号（0 基）。
 * @property clamped 原始页号 <0，已钳到 0。
 * @property mirrored 偶数叶：相对奇页基线贴到内侧（互换留痕）。
 * @property fixed mirror=false：恒贴外侧，不做奇偶互换。
 */
data class MirrorResult(
    val side: EarSide,
    val pageIndex: Int,
    val clamped: Boolean,
    val mirrored: Boolean,
    val fixed: Boolean,
)

/**
 * 对开镜像裁决：奇数叶贴外侧、偶数叶贴内侧；只定方位，不算坐标。
 *
 * 〔奇偶口径〕pageIndex 为 0 基：0/2/4… 对应奇数叶（右页）贴外侧，1/3/5…
 * 对应偶数叶（左页）贴内侧；偶数叶相对基线互换，标 [MirrorResult.mirrored]。
 * 〔固定口径〕mirror=false 时不论奇偶恒贴外侧，标 [MirrorResult.fixed]。
 * 〔钳制口径〕pageIndex <0 钳到 0 并标 [MirrorResult.clamped]，不抛越界。
 */
object Mirror {

    /**
     * 按页号定书耳贴哪侧。
     *
     * @param spec 书耳规格，取 mirror 开关。
     * @param pageIndex 页号（0 基）；<0 钳 0。
     */
    fun mirror(spec: EarSpec, pageIndex: Int): MirrorResult {
        val clamped = pageIndex < 0
        val safeIndex = if (clamped) 0 else pageIndex
        val evenFolio = safeIndex % 2 != 0

        if (!spec.mirror) {
            return MirrorResult(
                side = EarSide.OUTER,
                pageIndex = safeIndex,
                clamped = clamped,
                mirrored = false,
                fixed = true,
            )
        }

        return MirrorResult(
            side = if (evenFolio) EarSide.INNER else EarSide.OUTER,
            pageIndex = safeIndex,
            clamped = clamped,
            mirrored = evenFolio,
            fixed = false,
        )
    }
}
