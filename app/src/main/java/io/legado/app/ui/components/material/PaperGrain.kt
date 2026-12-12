package io.legado.app.ui.components.material

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import io.legado.app.ui.components.EasternTokens
import kotlin.random.Random

/**
 * 纸面颗粒修饰：种子化逐像素噪点，非打包位图资源。
 *
 * 与旧实现的差别：旧卡片面解码 `paper_noise_tile.png`（固定资源图反复平铺），旧 View 层噪点是
 * 128px 位图平铺；本件在组合期按 [seed] 现场生成一张平铺块，块内每个像素由 [Random] 逐点
 * 随机落墨，同种子同尺寸颗粒完全一致，跨帧不跳。生成结果按种子 / 块尺寸缓存，帧绘制只做
 * `drawRect`，不逐帧分配位图。
 *
 * 边界：位图生成失败（内存压力等）时静默跳过颗粒叠层，不抛异常、不崩帧；颗粒只是装饰层，
 * 缺它不影响可读性与交互。
 *
 * @param seed 噪点种子；同种子同尺寸颗粒完全一致。
 * @param tileDp 平铺块边长。
 * @param alpha 颗粒整体强度 0f..1f。
 * @param light 浅色纸底落墨点；false 为深色底落白点。
 */
@Composable
fun Modifier.paperGrain(
    seed: Long = MaterialTokens.GRAIN_SEED,
    tileDp: Dp = MaterialTokens.GRAIN_TILE_DP,
    alpha: Float = MaterialTokens.PAPER_GRAIN_ALPHA,
    light: Boolean = true,
): Modifier {
    val density = LocalDensity.current
    val tilePx = with(density) { tileDp.toPx().toInt().coerceAtLeast(2) }
    val grain: ImageBitmap? = remember(seed, tilePx, light) {
        runCatching { generateGrain(seed, tilePx, light) }.getOrNull()
    }
    val brush = remember(grain) {
        val tile = grain ?: return@remember null
        ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    }
    val resolvedAlpha = alpha.coerceIn(0f, 1f)
    return if (brush == null) {
        this
    } else {
        this.drawBehind { drawRect(brush = brush, alpha = resolvedAlpha) }
    }
}

/**
 * 按种子逐像素生成颗粒平铺块。
 *
 * 稀疏落墨：约 12% 的像素落点，alpha 6..17/255，肉眼是一层纸浆纤维而不是雪花屏；
 * 点色取自墨 / 绢帛 token，不在此内联裸色值。
 */
private fun generateGrain(seed: Long, tilePx: Int, light: Boolean): ImageBitmap {
    val ink = EasternTokens.ink
    val paper = EasternTokens.paper
    val dotColor = if (light) ink else paper
    val r = (dotColor.red * 255).toInt()
    val g = (dotColor.green * 255).toInt()
    val b = (dotColor.blue * 255).toInt()

    val bmp = Bitmap.createBitmap(tilePx, tilePx, Bitmap.Config.ARGB_8888)
    val px = IntArray(tilePx * tilePx)
    val rand = Random(seed)
    val dotProbability = 0.12f
    for (i in px.indices) {
        if (rand.nextFloat() < dotProbability) {
            val a = 6 + rand.nextInt(12)
            px[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        } else {
            px[i] = 0
        }
    }
    bmp.setPixels(px, 0, tilePx, 0, 0, tilePx, tilePx)
    return bmp.asImageBitmap()
}
