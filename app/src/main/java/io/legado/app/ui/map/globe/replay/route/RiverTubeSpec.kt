package io.legado.app.ui.map.globe.replay.route

/**
 * 附录 F · 河流管体与流光规格（纯 JVM）。
 *
 * 〔口径〕河流折线先在 [GlobeRiver] 铺成球面弧采样点；管体成型（半径 / 分段）与流光
 * （流速 / 相位 / 反光层）参数由本规格登记，渲染层按规格建 TubeGeometry 与流光 shader，
 * 不在 shader 里另抄半径 / 速度魔法数。
 *
 * 〔兜底〕河道宽度 / 半径为正；路径无效时渲染层跳过河流 pass（沿用 [GlobeRiver.isValid]）。
 */
data class RiverTubeSpec(
    /** 河道基准宽度（世界单位），与 [GlobeRiver.width] 对齐。 */
    val width: Double,
    /** 管体半径（世界单位），由宽度派生；渲染层做管体成型用。 */
    val radius: Double,
    /** 管体周向分段数（低模兜底 ≥ 6，高模 ≥ 10）。 */
    val radialSegments: Int,
    /** 流光流速（归一化，0..1；越大流光越快）。 */
    val flowSpeed: Double,
    /** 流光相位初值（0..1，沿河道周期），避免多条河流光同相位。 */
    val flowPhase: Double,
    /** 流光反光层是否开启（液态金线慢流反光）。 */
    val shimmer: Boolean,
) {
    init {
        require(width > 0.0) { "河道宽度必须为正" }
        require(radius > 0.0) { "管体半径必须为正" }
        require(radialSegments >= 6) { "管体周向分段不得低于 6" }
        require(flowSpeed in 0.0..1.0) { "流光流速必须在 0..1" }
        require(flowPhase in 0.0..1.0) { "流光相位必须在 0..1" }
    }

    companion object {
        /**
         * 由河道宽度派生默认管体规格：半径取宽度的 1/4，分段 8，慢流流光。
         */
        fun defaultFor(width: Double, seedPhase: Double = 0.0): RiverTubeSpec =
            RiverTubeSpec(
                width = width,
                radius = width / 4.0,
                radialSegments = 8,
                flowSpeed = 0.15,
                flowPhase = seedPhase.coerceIn(0.0, 1.0),
                shimmer = true,
            )
    }
}
