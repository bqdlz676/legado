package io.legado.app.core.text.layout.fold

import kotlin.math.abs

/** 页内点（页坐标系，y 向下）。 */
data class FoldPoint(val x: Double, val y: Double)

/**
 * 镜像结果：背面镜像点。
 *
 * @property outside 原点位在折线外侧（未被折起覆盖），坐标原样带回，不做反射
 * @property onLine 点位落在折痕线上，反射结果与自身重合
 */
data class MirrorResult(
    val point: FoldPoint,
    val outside: Boolean,
    val onLine: Boolean,
)

/**
 * 正反镜像：正面点关于折痕线的二维反射；[mirror] 与 [unmirror] 互逆（往返容差 0.01）。
 *
 * 〔折痕口径〕折痕过书脊锚点 A=(spineX, 0) 与抓取点 B=(grabX, grabY)；折痕退化为
 * 一点（两点重合）时不反射，原样返回。
 *
 * 〔外侧口径〕折起侧以折起条带中心采样定半平面；点落在另一侧半平面即 [outside]，
 * 坐标原样带回。反射只对折起侧有意义，错映到背面会在折角处露白。
 *
 * 〔纯度承诺〕纯算术，无 IO、无 clock、无随机；不引用兄弟包与平台类型。
 */
object MirrorMap {

    /** 往返容差：镜像再逆镜像允许的坐标偏差（页坐标系单位）。 */
    const val ROUND_TRIP_EPS: Double = 0.01

    private const val SIDE_EPS = 1e-9

    /** 正面点 → 背面镜像点；外侧原样返回标 outside。 */
    fun mirror(point: FoldPoint, line: FoldLine): MirrorResult =
        reflect(point, line, applySideFilter = true)

    /** 背面点 → 正面镜像点；与 [mirror] 互逆，不再按折起侧过滤（反射本就翻半平面）。 */
    fun unmirror(point: FoldPoint, line: FoldLine): MirrorResult =
        reflect(point, line, applySideFilter = false)

    private fun reflect(
        point: FoldPoint,
        line: FoldLine,
        applySideFilter: Boolean,
    ): MirrorResult {
        if (line.invalid || !point.x.isFinite() || !point.y.isFinite()) {
            return MirrorResult(point, outside = applySideFilter, onLine = false)
        }

        val ax = line.spineX
        val ay = 0.0
        val vx = line.grabX - ax
        val vy = line.grabY - ay
        val vv = vx * vx + vy * vy
        if (vv <= SIDE_EPS) {
            return MirrorResult(point, outside = false, onLine = true)
        }

        val px = point.x - ax
        val py = point.y - ay
        val crossP = vx * py - vy * px

        if (applySideFilter) {
            // 折起侧采样：折起条带中心；条带宽度为 0 时侧别未知，按外侧兜底。
            val sampleX = (line.spineX + line.foldX) / 2.0
            val sampleY = line.pageH / 2.0
            val crossS = vx * (sampleY - ay) - vy * (sampleX - ax)
            if (abs(crossS) <= SIDE_EPS || crossP * crossS < 0.0) {
                return MirrorResult(point, outside = true, onLine = false)
            }
        }

        val onLine = abs(crossP) <= SIDE_EPS
        if (onLine) {
            return MirrorResult(point, outside = false, onLine = true)
        }

        val t = (px * vx + py * vy) / vv
        val footX = ax + t * vx
        val footY = ay + t * vy
        val mirrored = FoldPoint(2.0 * footX - point.x, 2.0 * footY - point.y)
        return MirrorResult(mirrored, outside = false, onLine = false)
    }
}
