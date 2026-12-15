package io.legado.app.ui.map.relativity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.relativity.sky.RelativitySkyHost
import io.legado.app.core.relativity.sky.SkyFrame
import io.legado.app.core.relativity.sky.Staleness
import io.legado.app.help.sensor.GyroBridge
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import kotlin.math.atan2
import kotlin.math.asin
import kotlin.math.abs
import kotlinx.coroutines.delay

/**
 * 第一人称天球自绘壳（Compose Canvas，相对论专题 R4）。
 *
 * 只做投影与动效：每帧从内核 [RelativitySkyHost] 取 [SkyFrame] 快照，按 FOV 60° 把
 * 卫星相对设备方位 / 高度落到屏幕；罗盘 / 陀螺仪在线走传感器对齐，缺件退回触屏拖动。
 * 星历、过境窗口、时效档全部来自冻结数据包，本层不另算一套数字。
 */
@Composable
fun RelativitySkyScreen(
    host: RelativitySkyHost,
    sensorAvailable: Boolean,
    onBack: () -> Unit,
) {
    var frame by remember { mutableStateOf(host.frame(System.currentTimeMillis())) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(Unit) {
        while (true) {
            // 姿态桥：有新鲜四元数即按传感器姿态覆盖；level=0 退回手动拖动支路。
            val q = GyroBridge.drainLatest()
            if (q != null && q.size == 4 && GyroBridge.level > 0) {
                val (yaw, pitch) = quaternionYawPitch(q)
                host.setSensorPose(true, yaw, pitch, 0.0)
            } else if (GyroBridge.level == 0) {
                host.setSensorPose(false, 0.0, 0.0, 0.0)
            }
            frame = host.frame(System.currentTimeMillis())
            delay(FRAME_INTERVAL_MS)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .onSizeChanged { viewport = it },
    ) {
        SkyCanvas(
            modifier = Modifier.fillMaxSize(),
            host = host,
            frame = frame,
            viewport = viewport,
            sensorAvailable = sensorAvailable,
        )
        TopBar(
            frame = frame,
            onBack = onBack,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        PassPanel(
            frame = frame,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** 天球主画布：地平线 + 卫星落点 + 方位 / 高度标注。 */
@Composable
private fun SkyCanvas(
    modifier: Modifier,
    host: RelativitySkyHost,
    frame: SkyFrame,
    viewport: IntSize,
    sensorAvailable: Boolean,
) {
    val config = host.config
    val halfFov = config.fovDeg / 2.0
    val w = viewport.width.toFloat().coerceAtLeast(1f)
    val h = viewport.height.toFloat().coerceAtLeast(1f)
    val cx = w / 2f
    val cy = h / 2f

    Canvas(
        modifier = modifier.pointerInput(sensorAvailable) {
            if (!sensorAvailable) {
                detectDragGestures { _, drag ->
                    val azDeg = drag.x / w * config.azPerScreenWidthDeg
                    val elDeg = -drag.y / h * config.elPerScreenHeightDeg
                    host.applyDrag(azDeg, elDeg)
                }
            }
        },
    ) {
        // 地平线：世界 el=0 折到设备俯仰后的高度线；线下压暗，区分天 / 地。
        val horizonEl = -host.observer.pitchDeg
        // 夹角链条是 Double（pitchDeg / fovDeg 口径），落像素前统一回 Float，否则 Offset/Size 直接候选不匹配
        val horizonY = (cy - (horizonEl / halfFov) * (h / 2f)).toFloat()
        drawRect(
            color = ComponentTokens.bgSurface,
            topLeft = Offset(0f, horizonY),
            size = Size(w, (h - horizonY).coerceAtLeast(0f)),
        )
        drawLine(
            color = ComponentTokens.brandCopper,
            start = Offset(0f, horizonY),
            end = Offset(w, horizonY),
            strokeWidth = 1.5f,
        )

        frame.points.forEach { pt ->
            val relAz = signedDeg(pt.deviceAzDeg)
            val relEl = pt.deviceElDeg
            if (abs(relAz) > halfFov || abs(relEl) > halfFov) return@forEach
            val x = (cx + (relAz / halfFov) * (w / 2f)).toFloat()
            val y = (cy - (relEl / halfFov) * (h / 2f)).toFloat()
            val dim = pt.belowHorizon || !pt.visible
            val dotColor = if (dim) ComponentTokens.textTertiary else ComponentTokens.brandGold
            drawCircle(color = dotColor, radius = 6.dp.toPx(), center = Offset(x, y))
            drawCircle(
                color = ComponentTokens.brandGold.copy(alpha = if (dim) 0.12f else 0.28f),
                radius = 11.dp.toPx(),
                center = Offset(x, y),
            )
            drawLabel(x, y + 14.dp.toPx(), pt.name, dim)
        }
    }
}

/** 顶栏：返回 + 标题 + 姿态 / 时效双徽章。 */
@Composable
private fun TopBar(frame: SkyFrame, onBack: () -> Unit, modifier: Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            modifier = Modifier
                .size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                .background(ComponentTokens.bgSurface)
                .pointerInput(onBack) { detectTapGestures { onBack() } },
            contentAlignment = Alignment.Center,
        ) {
            BasicText("‹", style = TextStyle(fontSize = 20.sp, color = ComponentTokens.textPrimary))
        }
        BasicText("天球观测", style = TextStyle(fontSize = 17.sp, color = ComponentTokens.textPrimary))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Badge(if (frame.sensorAligned) "罗盘/陀螺对齐" else "手动拖动", ComponentTokens.stoneBlue)
            Badge(stalenessLabel(frame.staleness), stalenessColor(frame.staleness))
        }
    }
}

/** 过境面板：逐星下一次过境倒计时；无过境落「近期无过境」，不留空白。 */
@Composable
private fun PassPanel(frame: SkyFrame, modifier: Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp)
            .background(ComponentTokens.bgOverlay)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText("过境预报", style = TextStyle(fontSize = 14.sp, color = ComponentTokens.textPrimary))
        if (frame.missing) {
            BasicText("专题数据包缺失，已回兜底视角", style = TextStyle(fontSize = 13.sp, color = ComponentTokens.textSecondary))
        } else {
            frame.passes.forEach { pass ->
                val point = frame.points.firstOrNull { it.id == pass.satelliteId }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        point?.name ?: pass.satelliteId,
                        style = TextStyle(fontSize = 13.sp, color = ComponentTokens.textPrimary),
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        passText(pass.active, pass.countdownSec, pass.maxElDeg),
                        style = TextStyle(fontSize = 13.sp, color = ComponentTokens.textSecondary),
                    )
                }
            }
        }
    }
}

@Composable
private fun Badge(text: String, color: Color) {
    BasicText(
        text,
        style = TextStyle(fontSize = 11.sp, color = color),
        modifier = Modifier
            .background(ComponentTokens.bgSurface)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

// ── 纯函数小工具（不持状态，可单测口径） ──

/** 设备方位角折到 [-180,180]，便于 FOV 横向裁切。 */
private fun signedDeg(az: Double): Double {
    var a = az % 360.0
    if (a > 180.0) a -= 360.0
    if (a < -180.0) a += 360.0
    return a
}

/** 四元数 [w,x,y,z] → 航向角（正北 0° 顺时针）/ 俯仰角（上仰正）。 */
private fun quaternionYawPitch(q: FloatArray): Pair<Double, Double> {
    val w = q[0].toDouble()
    val x = q[1].toDouble()
    val y = q[2].toDouble()
    val z = q[3].toDouble()
    val yaw = atan2(2.0 * (w * x + y * z), 1.0 - 2.0 * (x * x + y * y))
    val pitch = asin((2.0 * (w * y - z * x)).coerceIn(-1.0, 1.0))
    return Pair(Math.toDegrees(yaw), Math.toDegrees(pitch))
}

/** 过境文案：过境中 / 约 mm:ss 后过境 / 近期无过境。 */
private fun passText(active: Boolean, countdownSec: Double, maxElDeg: Double): String {
    val el = if (maxElDeg.isNaN()) "" else " · 最高 el ${maxElDeg.toInt()}°"
    return when {
        active -> "过境中$el"
        countdownSec.isNaN() -> "近期无过境"
        else -> "约 ${formatCountdown(countdownSec)} 后过境$el"
    }
}

private fun formatCountdown(sec: Double): String {
    val total = sec.toLong().coerceAtLeast(0L)
    val mm = total / 60
    val ss = total % 60
    return "%02d:%02d".format(mm, ss)
}

private fun stalenessLabel(stale: Staleness): String = when (stale) {
    Staleness.OK -> "根数可用"
    Staleness.WARN -> "根数偏旧"
    Staleness.LOW -> "根数低置信"
    Staleness.UNKNOWN -> "纪元不可判"
}

private fun stalenessColor(stale: Staleness): Color = when (stale) {
    Staleness.OK -> ComponentTokens.stoneBlue
    Staleness.WARN -> ComponentTokens.brandCopper
    Staleness.LOW -> ComponentTokens.textAccent
    Staleness.UNKNOWN -> ComponentTokens.textTertiary
}

/** Canvas 内落点标注：nativeCanvas Paint 直绘，色随可见度压暗。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    x: Float,
    y: Float,
    text: String,
    dim: Boolean,
) {
    val color = if (dim) ComponentTokens.textTertiary else ComponentTokens.textSecondary
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        this.color = android.graphics.Color.argb(
            (if (dim) 0x99 else 0xCC).toInt(),
            (color.red * 255).toInt(),
            (color.green * 255).toInt(),
            (color.blue * 255).toInt(),
        )
        textSize = 11.dp.toPx()
        textAlign = android.graphics.Paint.Align.CENTER
    }
    drawContext.canvas.nativeCanvas.drawText(text, x, y, paint)
}

private const val FRAME_INTERVAL_MS: Long = 100L
