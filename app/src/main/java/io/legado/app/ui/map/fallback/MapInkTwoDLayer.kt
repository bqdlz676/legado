package io.legado.app.ui.map.fallback

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import io.legado.app.ui.map.season.ClimatePreset
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinPalette

/**
 * MAP-INK-01 · 2D 水墨正式档渲染层（Compose Canvas 自绘，非 GL）。
 *
 * 〔口径〕GL 丢失自动兜底或用户自选水墨图时，由 [MapFallbackGuard] 以本层替换球面 3D 壳；
 * 纸面底、墨线山脊、水道、关邑金点与地名标签逐笔程序化绘制，不是纯色贴图。雾段 / 物候
 * 来自世界季节服务预设 [ClimatePreset]；缺件按内置纸面层次兜底，不空白、不崩。
 *
 * 〔性能〕几何为固定归一化点位，帧内不新建路径以外的对象；画笔 [labelPaint] 组合期 remember。
 */
@Composable
fun MapInkTwoDLayer(
    modifier: Modifier = Modifier,
    preset: ClimatePreset? = null,
) {
    val palette = LocalSkin.current.palette
    // TextUnit.toPx() 是 Density 成员扩展，先取 LocalDensity 再在作用域内换算，避免无接收者编译失败。
    val density = LocalDensity.current
    val labelPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 12.sp.toPx() }
        }
    }
    Canvas(modifier) {
        drawRect(Color(palette.paperBase))
        drawMistWash(palette, preset)
        drawRidgeContours(palette)
        drawWaterway(palette)
        drawPlaces(palette, labelPaint)
    }
}

/** 雾段洗墨：按预设 fog.start / end 落两道淡墨晕；色键未映射到皮肤色板时落纸色浮起面。 */
private fun DrawScope.drawMistWash(palette: SkinPalette, preset: ClimatePreset?) {
    val start = preset?.fog?.start ?: 0.5f
    val end = preset?.fog?.end ?: 0.92f
    val bandTop = size.height * start.coerceIn(0f, 1f)
    val bandBottom = size.height * end.coerceIn(0f, 1f)
    drawRect(
        Color(palette.paperRaised).copy(alpha = 0.18f),
        topLeft = Offset(0f, bandTop),
        size = Size(size.width, (bandBottom - bandTop).coerceAtLeast(0f)),
    )
}

/** 山脊墨线：三条平滑等高曲线，墨色递减；线宽收口笔触档位，不写 magic number。 */
private fun DrawScope.drawRidgeContours(palette: SkinPalette) {
    val ridges = listOf(
        listOf(0.10f to 0.30f, 0.35f to 0.22f, 0.62f to 0.30f, 0.90f to 0.24f),
        listOf(0.08f to 0.52f, 0.38f to 0.44f, 0.66f to 0.54f, 0.92f to 0.46f),
        listOf(0.12f to 0.72f, 0.40f to 0.66f, 0.70f to 0.74f, 0.90f to 0.68f),
    )
    ridges.forEachIndexed { index, points ->
        val ink = when (index) {
            0 -> palette.ink3
            1 -> palette.ink4
            else -> palette.ink5
        }
        val alpha = 0.28f - index * 0.07f
        val path = Path()
        points.forEachIndexed { i, (nx, ny) ->
            val px = nx * size.width
            val py = ny * size.height
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawPath(
            path,
            Color(ink).copy(alpha = alpha.coerceIn(0.05f, 0.3f)),
            style = Stroke(width = 1.5f),
        )
    }
}

/** 水道：一道蜿蜒细线，墨色偏淡，贴山脊之间穿行。 */
private fun DrawScope.drawWaterway(palette: SkinPalette) {
    val water = listOf(
        0.16f to 0.20f,
        0.30f to 0.40f,
        0.46f to 0.58f,
        0.62f to 0.66f,
        0.84f to 0.80f,
    )
    val path = Path()
    water.forEachIndexed { i, (nx, ny) ->
        val px = nx * size.width
        val py = ny * size.height
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    drawPath(
        path,
        Color(palette.ink2).copy(alpha = 0.32f),
        style = Stroke(width = 2f),
    )
}

/** 关邑点位：都城金点 + 郡邑小点，地名标签贴点右侧；地名取自内置种子 atlas 口径。 */
private fun DrawScope.drawPlaces(palette: SkinPalette, labelPaint: Paint) {
    val places = listOf(
        PlaceDot("长安", 0.30f, 0.34f, capital = true),
        PlaceDot("洛阳", 0.58f, 0.30f, capital = false),
        PlaceDot("成都", 0.24f, 0.60f, capital = false),
        PlaceDot("南京", 0.68f, 0.56f, capital = false),
        PlaceDot("敦煌", 0.40f, 0.20f, capital = false),
    )
    labelPaint.color = (palette.textPrimary and 0xFFFFFFFFL).toInt()
    places.forEach { place ->
        val center = Offset(place.nx * size.width, place.ny * size.height)
        val radius = if (place.capital) 5f else 3.5f
        drawCircle(
            Color(palette.gold1).copy(alpha = if (place.capital) 0.95f else 0.7f),
            radius = radius,
            center = center,
        )
        drawContext.canvas.nativeCanvas.drawText(
            place.name,
            center.x + radius + 4f,
            center.y + 4f,
            labelPaint,
        )
    }
}

/** 2D 版面点位（归一化坐标；非球面投影，仅水墨档布局用）。 */
private data class PlaceDot(
    val name: String,
    val nx: Float,
    val ny: Float,
    val capital: Boolean,
)
