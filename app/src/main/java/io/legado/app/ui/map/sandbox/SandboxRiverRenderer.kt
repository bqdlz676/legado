package io.legado.app.ui.map.sandbox

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 沙盘河流贴地绘制 pass（JVM 软渲染 / Compose Canvas 自绘，非 GLES shader；U10 D10）。
 *
 * 模型层在 [SandboxScene]：可见河流已按年代 / 同名选版 / [SandboxConfig.MAX_RIVERS]
 * 配额核算完毕；本 pass 只把 [RiverGrounding] 产出的贴地样条与流向箭头画到画布，
 * 不做状态裁决。分层顺序：河道金线垫底 → 流向箭头压其上；颜色只走 [SandboxTokens]
 * 既有 token，不在本层另写色号。
 *
 * 投影口径：与地形 / 势力面 / 城池同一份 [SandboxRigProjection]（yaw / tilt / distance / pan
 * 全跟），河道落点 = 局部 km 坐标 + 地表高度；箭头方向也按相机 yaw / tilt 旋到屏幕系，
 * 地图转了箭头跟着转，不留静态投影的第二套数。
 */
// 帧间复用 Path / 投影点缓冲：绘制只在主线程循环内发生，容量跨帧保留，避免每河 new Path / 列表。
private val riverPath = Path()
private val riverPts = ArrayList<Offset>()

internal fun DrawScope.drawSandboxRivers(scene: SandboxScene, rig: CameraRig) {
    val rivers = scene.visibleRivers()
    if (rivers.isEmpty()) return
    val proj = SandboxRigProjection(size.width, size.height, rig)

    rivers.forEach { river ->
        val (ground, flow) = RiverGrounding.groundAndAnchors(river, scene.elevation)
        if (ground.size < 2) return@forEach

        riverPts.clear()
        ground.forEach { s ->
            val (east, north) = LatLng(s.lat, s.lng).toLocalKm(rig.focus)
            val p = proj.project(east, north, s.height)
            riverPts.add(Offset(p.x, p.y))
        }
        val strokeWidth = (river.valleyWidth * RIVER_STROKE_UNIT_PX.toDouble())
            .coerceIn(RIVER_STROKE_MIN_PX.toDouble(), RIVER_STROKE_MAX_PX.toDouble())
            .toFloat()

        // 水面填色：石青宽底托住金线，河道先成水面再走反光中心线；圆角连接，不画硬折角。
        riverPath.reset()
        riverPts.forEachIndexed { i, o ->
            if (i == 0) riverPath.moveTo(o.x, o.y) else riverPath.lineTo(o.x, o.y)
        }
        drawPath(
            riverPath,
            Color(SandboxTokens.stoneBlue).copy(alpha = RIVER_WATER_ALPHA),
            style = Stroke(width = strokeWidth * RIVER_WATER_WIDTH_RATIO, join = StrokeJoin.Round),
        )

        // 液态金线：贴地样条中心线，圆角连接；反光 / 流光动画归后续皮肤层。
        drawPath(
            riverPath,
            Color(SandboxTokens.brandGold).copy(alpha = RIVER_LINE_ALPHA),
            style = Stroke(width = strokeWidth, join = StrokeJoin.Round),
        )

        flow.forEach { anchor ->
            val liftedHeight = anchor.sample.height + RiverGrounding.ARROW_LIFT_UNITS
            val (east, north) = LatLng(anchor.sample.lat, anchor.sample.lng).toLocalKm(rig.focus)
            val p = proj.project(east, north, liftedHeight)
            drawFlowArrow(Offset(p.x, p.y), proj.screenDirectionOf(anchor.bearingDeg))
        }
    }
}

/**
 * 流向箭头：以落点为中心的 V 形锋翼，朝向由调用方从相机姿态旋出的屏幕单位向量给。
 * 不在这里再算三角：方向只认 [SandboxRigProjection.screenDirectionOf] 一份。
 */
private fun DrawScope.drawFlowArrow(center: Offset, dirUnit: Pair<Float, Float>) {
    val dir = Offset(dirUnit.first, dirUnit.second)
    val size = ARROW_HEAD_SIZE_DP.dp.toPx()
    val tip = center + dir * size * 0.5f
    val back = center - dir * size * 0.5f
    val perp = Offset(-dir.y, dir.x)
    val wingA = back + perp * size * 0.4f
    val wingB = back - perp * size * 0.4f
    val color = Color(SandboxTokens.brandGold).copy(alpha = ARROW_ALPHA)
    drawLine(color, wingA, tip, strokeWidth = ARROW_STROKE_PX)
    drawLine(color, wingB, tip, strokeWidth = ARROW_STROKE_PX)
}

/** 河道线宽随河谷基准宽度的换算系数（px / 世界单位）。 */
private const val RIVER_STROKE_UNIT_PX: Float = 2.0f

/** 河道线宽下限（px）。 */
private const val RIVER_STROKE_MIN_PX: Float = 1.2f

/** 河道线宽上限（px）。 */
private const val RIVER_STROKE_MAX_PX: Float = 4.0f

/** 河道金线不透明度。 */
private const val RIVER_LINE_ALPHA: Float = 0.75f
/** 水面石青底：宽度为中心线倍率，不透明度压低，不压地形与岸线。 */
private const val RIVER_WATER_ALPHA: Float = 0.30f
private const val RIVER_WATER_WIDTH_RATIO: Float = 1.8f

/** 箭头锋芒尺寸（dp，口径同回放兵锋箭头）。 */
private const val ARROW_HEAD_SIZE_DP: Int = 7

/** 箭头不透明度。 */
private const val ARROW_ALPHA: Float = 0.9f

/** 箭头翼线宽（px）。 */
private const val ARROW_STROKE_PX: Float = 1.4f