package io.legado.app.ui.map.sandbox

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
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
 *
 * 2026-12-20 垃圾点清理：改读 [SandboxScene.riverGeometry] 缓存（不再每帧 sampledPath +
 * 逐点 heightAt + flowAnchors 的 haversine/方位角重算）；投影直接拼进复用 Path，不造
 * List<Offset> 中间列表；箭头方向写进 FloatArray 复用缓冲，不再每箭头 new Pair + Offset。
 */
internal fun DrawScope.drawSandboxRivers(
    scene: SandboxScene,
    rig: CameraRig,
    scratch: SandboxRenderScratch = SandboxRenderScratch(),
) {
    val geometries = scene.riverGeometry()
    if (geometries.isEmpty()) return
    val proj = SandboxRigProjection(size.width, size.height, rig)
    val localKm = scratch.localKm
    val buf = scratch.projBuf
    val dir = scratch.dirBuf
    val path = scratch.path
    val focus = rig.focus
    val lineColor = Color(SandboxTokens.brandGold).copy(alpha = RIVER_LINE_ALPHA)

    geometries.forEach { geo ->
        val ground = geo.ground
        if (ground.size < 2) return@forEach
        path.reset()
        for (i in ground.indices) {
            val s = ground[i]
            writeLocalKm(s.lat, s.lng, focus, localKm)
            proj.projectInto(localKm[0], localKm[1], s.height, buf)
            if (i == 0) path.moveTo(buf.x, buf.y) else path.lineTo(buf.x, buf.y)
        }
        val strokeWidth = (geo.river.valleyWidth * RIVER_STROKE_UNIT_PX.toDouble())
            .coerceIn(RIVER_STROKE_MIN_PX.toDouble(), RIVER_STROKE_MAX_PX.toDouble())
            .toFloat()
        // 液态金线：贴地样条中心线，圆角连接；反光 / 流光动画归后续皮肤层。
        drawPath(path, lineColor, style = scratch.strokeOf(strokeWidth))

        val flow = geo.flow
        for (i in flow.indices) {
            val anchor = flow[i]
            val liftedHeight = anchor.sample.height + RiverGrounding.ARROW_LIFT_UNITS
            writeLocalKm(anchor.sample.lat, anchor.sample.lng, focus, localKm)
            proj.projectInto(localKm[0], localKm[1], liftedHeight, buf)
            proj.screenDirectionInto(anchor.bearingDeg, dir)
            drawFlowArrow(Offset(buf.x, buf.y), dir[0], dir[1])
        }
    }
}

/**
 * 流向箭头：以落点为中心的 V 形锋翼，朝向由调用方从相机姿态旋出的屏幕单位向量给。
 * 不在这里再算三角：方向只认 [SandboxRigProjection.screenDirectionInto] 一份。
 */
private fun DrawScope.drawFlowArrow(center: Offset, dirX: Float, dirY: Float) {
    val size = ARROW_HEAD_SIZE_DP.dp.toPx()
    val half = size * 0.5f
    val tipX = center.x + dirX * half
    val tipY = center.y + dirY * half
    val backX = center.x - dirX * half
    val backY = center.y - dirY * half
    // 垂直向量 (-dirY, dirX) × size*0.4，避免每次箭头 new Offset 中间对象
    val wingDx = -dirY * size * 0.4f
    val wingDy = dirX * size * 0.4f
    val color = Color(SandboxTokens.brandGold).copy(alpha = ARROW_ALPHA)
    drawLine(color, Offset(backX + wingDx, backY + wingDy), Offset(tipX, tipY), strokeWidth = ARROW_STROKE_PX)
    drawLine(color, Offset(backX - wingDx, backY - wingDy), Offset(tipX, tipY), strokeWidth = ARROW_STROKE_PX)
}

/** 河道线宽随河谷基准宽度的换算系数（px / 世界单位）。 */
private const val RIVER_STROKE_UNIT_PX: Float = 2.0f

/** 河道线宽下限（px）。 */
private const val RIVER_STROKE_MIN_PX: Float = 1.2f

/** 河道线宽上限（px）。 */
private const val RIVER_STROKE_MAX_PX: Float = 4.0f

/** 河道金线不透明度。 */
private const val RIVER_LINE_ALPHA: Float = 0.75f

/** 箭头锋芒尺寸（dp，口径同回放兵锋箭头）。 */
private const val ARROW_HEAD_SIZE_DP: Int = 7

/** 箭头不透明度。 */
private const val ARROW_ALPHA: Float = 0.9f

/** 箭头翼线宽（px）。 */
private const val ARROW_STROKE_PX: Float = 1.4f