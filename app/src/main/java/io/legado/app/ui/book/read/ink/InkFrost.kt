package io.legado.app.ui.book.read.ink

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.ReaderColorPresetState
import kotlin.random.Random

/**
 * 磨砂毛玻璃修饰符（切片-03 四层框架 · 绢帛面；阅读页气泡 / Sheet 背板复用）。
 *
 * 三档口径（低端机 / 版本分别兜底，禁止用纯透明冒充磨砂）：
 *  - API 31+ 且非低端：[BlurEffect] 层模糊 + 半透明绢帛底；
 *  - API 26-30：无模糊能力，改半透明绢帛底 + 固定种子噪点颗粒叠层模拟磨砂；
 *  - 低端档位：退近纯色绢帛（alpha 0.94），不做模糊与噪点叠层，保帧预算。
 *
 * 不变式（归位口径，B4-05）：
 *  - 零资源 id：本件不引用任何资源表条目（string/drawable/color/raw/mipmap 类均不引），
 *    纯 JVM 可判定参数来自 [InkTokens]；截图独立 module 在 Paparazzi 下拿不到 app 资源表，
 *    引入资源 id 必崩快照；
 *  - 颜色 / 透明度 / 半径全部回 [InkTokens] 冻结 token，不在修饰符内联裸值；
 *  - 边界说明（EF 核查）：Android RenderEffect 模糊的是安装它的 RenderNode 自身绘制命令，
 *    并非截取背后背景做 backdrop blur；公共 API 无按视图读取背板像素的通道，窗口级模糊只作用
 *    于整窗后方。需要背景副本被柔化透出的背板，用 material 层
 *    [io.legado.app.ui.components.material.BackdropFrostPanel]（显式 backdrop 槽）；本件
 *    是阅读页气泡 / 贴面纸片的 surface 磨砂，不伪造背后采样。
 */
fun Modifier.frostedSurface(
    shape: Shape,
    lowSpec: Boolean = InkSpec.isLowSpec(),
): Modifier {
    val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val surfaceAlpha = when {
        lowSpec -> InkTokens.FROST_SURFACE_ALPHA_LOW_SPEC
        modern -> InkTokens.FROST_SURFACE_ALPHA_MODERN
        else -> InkTokens.FROST_SURFACE_ALPHA_LEGACY
    }
    // X95：磨砂 tint 取当前预设纸色（四套预设各不同）；预设字段缺省回落旧绢帛面。
    val presetPaper = ReaderColorPresetState.paperColor()
    val surface = (presetPaper?.let { Color(it) } ?: InkTokens.bgSurface).copy(alpha = surfaceAlpha)

    return this
        .clip(shape)
        .then(
            if (modern && !lowSpec) {
                Modifier.graphicsLayer {
                    val radius = InkTokens.FROST_BLUR_RADIUS_DP.toPx()
                    renderEffect = BlurEffect(
                        radiusX = radius,
                        radiusY = radius,
                        edgeTreatment = TileMode.Clamp,
                    )
                }
            } else {
                Modifier
            },
        )
        .background(surface, shape)
        .then(
            if (!modern && !lowSpec) Modifier.frostGrain() else Modifier,
        )
}

/**
 * API 26-30 兜底磨砂：固定种子噪点颗粒，跨组合稳定不闪烁。
 * 性能（25-7 滚动零分配口径）：走 [drawWithCache] 把整面颗粒一次性烘焙成一张位图，尺寸不变就复用；
 * 每帧只贴一张图，不再每帧新掷 Random 并逐粒 drawCircle（1080p 一面两万多次绘制调用）。
 */
private fun Modifier.frostGrain(): Modifier = this.drawWithCache {
    val grid = InkTokens.FROST_NOISE_GRID_DP.dp.toPx().coerceAtLeast(1f)
    val w = size.width.toInt().coerceAtLeast(1)
    val h = size.height.toInt().coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val paint = Paint().apply {
        isAntiAlias = true
        color = InkTokens.textPrimary.toArgb()
    }
    val rand = Random(FROST_NOISE_SEED)
    var y = 0f
    while (y < size.height) {
        var x = 0f
        while (x < size.width) {
            if (rand.nextFloat() < GRAIN_PROBABILITY) {
                val alpha = InkTokens.FROST_NOISE_ALPHA * rand.nextFloat()
                paint.alpha = (alpha * 255f).toInt().coerceIn(0, 255)
                canvas.drawCircle(
                    x + grid / 2f,
                    y + grid / 2f,
                    1f + 0.6f * rand.nextFloat(),
                    paint,
                )
            }
            x += grid
        }
        y += grid
    }
    val grain = bmp.asImageBitmap()
    onDrawBehind { drawImage(grain) }
}

private const val FROST_NOISE_SEED: Long = 90210317L
private const val GRAIN_PROBABILITY: Float = 0.28f
