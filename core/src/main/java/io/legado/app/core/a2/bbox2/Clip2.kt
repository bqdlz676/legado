package io.legado.app.core.a2.bbox2

/**
 * 三态探针标记：点对包围盒的命中口径。
 *
 * - [ASSUMED]：点严格落在盒内（不贴边）。
 * - [CLAMPED]：点落在盒的边界线上（左 / 右 / 上 / 下边）。
 * - [INVALID]：盒退化，或点在盒外。
 */
enum class BBox2Probe2 { ASSUMED, CLAMPED, INVALID }

/**
 * 命中回执：落点坐标、三态标记与口径备注。
 *
 * @param point 落盒坐标；INVALID 态为 null
 * @param probe 三态标记
 * @param note 命中口径备注，便于对账追溯
 */
data class BBox2ProbeOutcome2(
    val point: BBox2Point2?,
    val probe: BBox2Probe2,
    val note: String,
)

/**
 * 包围盒裁剪与命中辅助件：点命中三态判定、点集按盒裁剪。
 *
 * 本件不改动盒本身；盒的交并与包含判定归 [BBox2]。
 */
object BBox2Clip2 {

    /**
     * 判定点与盒的命中关系。
     *
     * @return 严格在内 ASSUMED；贴边 CLAMPED；盒退化或在外 INVALID
     */
    fun probe(box: BBox2, x: Int, y: Int): BBox2ProbeOutcome2 {
        if (box.isDegenerate) {
            return BBox2ProbeOutcome2(null, BBox2Probe2.INVALID, "degenerate box")
        }
        if (!box.contains(x, y)) {
            return BBox2ProbeOutcome2(null, BBox2Probe2.INVALID, "outside")
        }
        val onBorder = x == box.minX || x == box.maxX || y == box.minY || y == box.maxY
        val point = BBox2Point2(x, y)
        return if (onBorder) {
            BBox2ProbeOutcome2(point, BBox2Probe2.CLAMPED, "border")
        } else {
            BBox2ProbeOutcome2(point, BBox2Probe2.ASSUMED, "inside")
        }
    }

    /** 把点集裁剪到盒内：保持原序返回落在盒内的点；退化盒返空集。 */
    fun clipPoints(box: BBox2, points: List<BBox2Point2>): List<BBox2Point2> =
        if (box.isDegenerate) emptyList() else points.filter { box.contains(it.x, it.y) }
}
