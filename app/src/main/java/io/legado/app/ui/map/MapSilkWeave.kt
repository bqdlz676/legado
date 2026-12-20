package io.legado.app.ui.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 绢帛军图底纹与墨线山脊的程序化绘制工具（规格 R-M-114「2px noise overlay 绢帛织物」、
 * R-M-283 六要素之「绢帛军图」；用户原话：绢帛经纬纹理、墨线勾勒山川）。
 *
 * 为什么不叠大图纹理：离线包体积、首帧解码、多档 DPI 适配三笔账都不划算；经纬线 + 定点噪点 +
 * 轻微色差全部在 DrawScope 内现算，颜色只取默认皮肤色板槽位，不在渲染层另造 hex。
 * 本对象非组合期，取不到 CompositionLocal，故回落 [SkinRegistry.default]；不缓存第二套色值。
 *
 * 性能口径（二阶影响）：经纬线是等距细直线；噪点数量按屏面积封顶，每帧不新建集合；
 * 定点 LCG 保证同屏噪点位置逐帧稳定、不闪。
 *
 * 离屏缓存口径（≤180MB 内存预算）：绢底在帧循环里按帧重绘，每帧约 500 条细线 + 封顶 160 个圆点；
 * 单槽位图按「尺寸 × 明暗 × 四枚色板 ARGB」为键，命中即整幅 blit，未命中先回收旧位图再栅格化新的，
 * 不同时滞留两份全屏缓冲。位图超上限 / 分配失败 / 尺寸异常时回落直绘，观感与原路径一致；
 * 不缓存多档皮肤、不保留第二份缓冲，位图回收紧随键变更，不挂长期存活的静态大图。
 */
internal object MapSilkWeave {

    /** 单槽绢底位图上限：全屏 ARGB_8888 最坏约 10.4MB（1080×2400），超过即回落直绘，不再申缓冲。 */
    private const val MAX_SILK_CACHE_BYTES: Long = 12L * 1024 * 1024

    /** 当前缓存位图；单槽，键变即回收旧位图。 */
    private var cachedBitmap: Bitmap? = null
    private var cachedKey: SilkKey? = null

    /** 明绢底（纸白）：平面军图 / 推演壳使用。先铺纸白，再压一层极浅绢面色差，最后叠经纬与噪点。 */
    fun DrawScope.drawLightSilkBase() = drawSilkBase(light = true)

    /** 暗绢底（墨色）：地球仪 / 沙盘夜空使用。墨底上压纸白经纬与暖金细点，禁纯黑。 */
    fun DrawScope.drawDarkSilkBase() = drawSilkBase(light = false)

    private fun DrawScope.drawSilkBase(light: Boolean) {
        val palette = SkinRegistry.default.palette
        val key = SilkKey(
            widthPx = size.width.toInt(),
            heightPx = size.height.toInt(),
            light = light,
            paperBase = palette.paperBase,
            paperRaised = palette.paperRaised,
            textPrimary = palette.textPrimary,
            gold1 = palette.gold1,
        )
        val cached = cachedBitmap
        if (cached != null && !cached.isRecycled && cachedKey == key) {
            drawImage(cached.asImageBitmap())
            return
        }
        // 键变更：先回收旧位图再建新的，单槽不滞留第二份全屏缓冲。
        cachedBitmap?.recycle()
        cachedBitmap = null
        cachedKey = null
        val fit = key.widthPx > 0 && key.heightPx > 0 &&
            key.widthPx.toLong() * key.heightPx * 4L <= MAX_SILK_CACHE_BYTES
        val rasterized = if (fit) {
            runCatching { rasterize(key) }.getOrNull()
        } else {
            null
        }
        if (rasterized != null) {
            cachedBitmap = rasterized
            cachedKey = key
            drawImage(rasterized.asImageBitmap())
        } else {
            // 超上限 / 分配失败 / 尺寸异常：回落直绘，保证不出空白、不崩。
            drawSilkDirect(light)
        }
    }

    /** 离屏栅格化：与直绘同一份经纬 / 噪点口径，画进单槽位图；失败抛给调用方回落直绘。 */
    private fun rasterize(key: SilkKey): Bitmap {
        val w = key.widthPx
        val h = key.heightPx
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val base = Paint(Paint.ANTI_ALIAS_FLAG)
        val warp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1f
            style = Paint.Style.STROKE
        }
        val fleck = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        if (key.light) {
            base.color = key.paperBase.toInt()
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), base)
            base.color = key.paperRaised.toInt()
            base.alpha = ALPHA_RAISED_LIGHT
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), base)
            warp.color = key.textPrimary.toInt()
            warp.alpha = ALPHA_WARP_LIGHT
            fleck.color = key.gold1.toInt()
            fleck.alpha = ALPHA_FLECK_LIGHT
        } else {
            base.color = key.textPrimary.toInt()
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), base)
            warp.color = key.paperBase.toInt()
            warp.alpha = ALPHA_WARP_DARK
            fleck.color = key.gold1.toInt()
            fleck.alpha = ALPHA_FLECK_DARK
        }
        val step = 7f
        var x = step
        while (x < w) {
            canvas.drawLine(x, 0f, x, h.toFloat(), warp)
            x += step
        }
        var y = step
        while (y < h) {
            canvas.drawLine(0f, y, w.toFloat(), y, warp)
            y += step
        }
        val count = ((w.toFloat() * h) / FLECK_AREA_DIVISOR).toInt().coerceIn(0, FLECK_CAP)
        var seed = FLECK_SEED
        repeat(count) {
            seed = lcg(seed)
            val fx = (seed ushr 8) % 1000 / 1000f
            seed = lcg(seed)
            val fy = (seed ushr 8) % 1000 / 1000f
            canvas.drawCircle(fx * w, fy * h, FLECK_RADIUS_PX, fleck)
        }
        return bmp
    }

    /** 直绘回落路径：与历史行为一致，逐帧在 DrawScope 内画经纬与定点噪点。 */
    private fun DrawScope.drawSilkDirect(light: Boolean) {
        val palette = SkinRegistry.default.palette
        if (light) {
            drawRect(Color(palette.paperBase))
            drawRect(Color(palette.paperRaised).copy(alpha = 0.30f))
        } else {
            drawRect(Color(palette.textPrimary))
        }
        drawWarp(light)
        drawFlecks(light)
    }

    /** 绢帛经纬：等距细直线，竖向横向同宽，模拟织物交织感。 */
    private fun DrawScope.drawWarp(light: Boolean) {
        val palette = SkinRegistry.default.palette
        val lineColor = if (light) {
            Color(palette.textPrimary).copy(alpha = 0.05f)
        } else {
            Color(palette.paperBase).copy(alpha = 0.035f)
        }
        val step = 7f
        var x = step
        while (x < size.width) {
            drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
            x += step
        }
        var y = step
        while (y < size.height) {
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
            y += step
        }
    }

    /** 定点噪点：数量按面积封顶；LCG 定种子，逐帧位置稳定不闪。 */
    private fun DrawScope.drawFlecks(light: Boolean) {
        val count = ((size.width * size.height) / FLECK_AREA_DIVISOR).toInt().coerceIn(0, FLECK_CAP)
        val gold1 = Color(SkinRegistry.default.palette.gold1)
        val dotColor = if (light) {
            gold1.copy(alpha = 0.06f)
        } else {
            gold1.copy(alpha = 0.05f)
        }
        var seed = FLECK_SEED
        repeat(count) {
            seed = lcg(seed)
            val fx = (seed ushr 8) % 1000 / 1000f
            seed = lcg(seed)
            val fy = (seed ushr 8) % 1000 / 1000f
            drawCircle(dotColor, radius = FLECK_RADIUS_PX, center = Offset(fx * size.width, fy * size.height))
        }
    }

    /**
     * 墨笔山脊（等高线风格描边）：在单格内画 V 形墨线，山重丘轻；不是纯色块铺底。
     * @param topLeft 格左上屏幕坐标；@param step 格边长；@param heavy true=山地，false=丘陵。
     */
    fun DrawScope.drawInkRidge(topLeft: Offset, step: Float, heavy: Boolean) {
        val alpha = if (heavy) 0.18f else 0.10f
        val ink = Color(SkinRegistry.default.palette.textPrimary).copy(alpha = alpha)
        val left = Offset(topLeft.x, topLeft.y + step)
        val peak = Offset(topLeft.x + step / 2f, topLeft.y)
        val right = Offset(topLeft.x + step, topLeft.y + step)
        drawLine(ink, left, peak, strokeWidth = 1f)
        drawLine(ink, peak, right, strokeWidth = 1f)
    }

    /** 线性同余：只出确定性伪随机，不分配 java.util.Random。 */
    private fun lcg(seed: Int): Int =
        (seed * LCG_MULTIPLIER + LCG_INCREMENT) and LCG_MASK

    /** 缓存键：尺寸 / 明暗 / 四枚参与绘制的色板 ARGB，任一变化即失效重建。 */
    private data class SilkKey(
        val widthPx: Int,
        val heightPx: Int,
        val light: Boolean,
        val paperBase: Long,
        val paperRaised: Long,
        val textPrimary: Long,
        val gold1: Long,
    )

    // ── 噪点 / 经纬口径常数（与直绘路径同值）──
    private const val FLECK_AREA_DIVISOR: Float = 1400f
    private const val FLECK_CAP: Int = 160
    private const val FLECK_RADIUS_PX: Float = 0.9f
    private const val FLECK_SEED: Int = 20261213

    // 离屏栅格化的 0-255 不透明度档：对齐直绘 0.30 / 0.05 / 0.035 / 0.06 浮点 alpha。
    private const val ALPHA_RAISED_LIGHT: Int = 77
    private const val ALPHA_WARP_LIGHT: Int = 13
    private const val ALPHA_FLECK_LIGHT: Int = 15
    private const val ALPHA_WARP_DARK: Int = 9
    private const val ALPHA_FLECK_DARK: Int = 13

    // LCG 常数（Numerical Recipes）与符号位掩码；掩码取 Int 最大值，不再写裸十六进制。
    private const val LCG_MULTIPLIER: Int = 1664525
    private const val LCG_INCREMENT: Int = 1013904223
    private const val LCG_MASK: Int = Int.MAX_VALUE
}
