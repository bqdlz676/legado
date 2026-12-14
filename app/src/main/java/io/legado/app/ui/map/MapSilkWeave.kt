package io.legado.app.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
 * 定点 LCG 保证同屏噪点位置逐帧稳定、不闪。首帧只多画两层细线 + 封顶数量圆点，
 * 不引入位图解码与模糊滤镜。
 */
internal object MapSilkWeave {

    /** 明绢底（纸白）：平面军图 / 推演壳使用。先铺纸白，再压一层极浅绢面色差，最后叠经纬与噪点。 */
    fun DrawScope.drawLightSilkBase() {
        val palette = SkinRegistry.default.palette
        drawRect(Color(palette.paperBase))
        drawRect(Color(palette.paperRaised).copy(alpha = 0.30f))
        drawWarp(light = true)
        drawFlecks(light = true)
    }

    /** 暗绢底（墨色）：地球仪 / 沙盘夜空使用。墨底上压纸白经纬与暖金细点，禁纯黑。 */
    fun DrawScope.drawDarkSilkBase() {
        drawRect(Color(SkinRegistry.default.palette.textPrimary))
        drawWarp(light = false)
        drawFlecks(light = false)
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
        val count = ((size.width * size.height) / 1400f).toInt().coerceIn(0, 160)
        val gold1 = Color(SkinRegistry.default.palette.gold1)
        val dotColor = if (light) {
            gold1.copy(alpha = 0.06f)
        } else {
            gold1.copy(alpha = 0.05f)
        }
        var seed = 20261213
        repeat(count) {
            seed = lcg(seed)
            val fx = (seed ushr 8) % 1000 / 1000f
            seed = lcg(seed)
            val fy = (seed ushr 8) % 1000 / 1000f
            drawCircle(dotColor, radius = 0.9f, center = Offset(fx * size.width, fy * size.height))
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
        (seed * 1664525 + 1013904223) and 0x7fffffff
}
