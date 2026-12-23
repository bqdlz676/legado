package io.legado.app.ui.book.read.ink

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.utils.dpToPx

/**
 * 翻页页缘暖金辉光（X56）。
 *
 * 沿当前翻页方向的活动页缘叠一条暖金渐变辉光：Prev 落左缘、Next 落右缘；强度读
 * [InkTurnMotion.glowIntensity]，随翻页进度起落、随方向换缘。进度 0 / 已整定不绘制，
 * 静态页面不出光。颜色只取当前皮肤色板槽位（`palette.gold1` / `palette.glowWarm`），
 * 本件不裸写色值、不内联 8 位 hex。
 *
 * 取色口径（落文皮肤契约）：
 *  - 组合期入口 [InkTurnGlowLayer] 在 `@Composable` 内读 `LocalSkin.current.palette`，换肤重组
 *    经此传导；普通绘制方法 / 普通类方法一律不读 `LocalSkin.current`（组合期副作用只允许
 *    出现在组合期求值里）。
 *  - 旧自绘 View 路径 [InkTurnGlow.drawEdgeGlow] 是普通方法，取不到 CompositionLocal，故回落
 *    默认皮肤色板 [SkinRegistry.default]；它不缓存第二套色值，只作 View 迁移完成前的保底路径。
 *
 * 边界同磨砂材质件：渐变只作用于本层自绘内容，窗口级 backdrop 采样由窗口层统一 mediate，
 * 此处不伪造背景截获模糊。
 */
object InkTurnGlow {

    /** 辉光带宽（dp）；一档，变体不另传私有值。 */
    // 组合期入口 InkTurnGlowLayer 是文件级函数，读不到 object 内 private 常量，故收为 internal 供同文件复用；数值 14dp 未改。
    internal const val GLOW_BAND_DP: Float = 14f

    /**
     * 沿活动页缘画暖金辉光（旧自绘 View 路径）。
     *
     * @param canvas 目标画布。
     * @param widthPx 页宽 px；≤0 直接返回，不绘制。
     * @param heightPx 页高 px；≤0 直接返回，不绘制。
     * @param direction 翻页方向，决定辉光落左缘还是右缘。
     * @param progress 翻页进度 0f..1f；≤0 / 已整定不绘制。
     * @param style 翻页形态（PeelCorner / Slide）；两形态共用同一辉光口径。
     * @param glowPaint 复用画笔；shader / alpha 由本件覆写，返回前清 shader。
     */
    /** 旧自绘路径渐变缓存：端点只随屏宽与方向变，默认皮肤色板静态；键不变即复用 shader。 */
    private var cachedGlowShader: LinearGradient? = null
    private var cachedGlowKey: Long = -1L

    fun drawEdgeGlow(
        canvas: Canvas,
        widthPx: Int,
        heightPx: Int,
        direction: EdgeDirection,
        progress: Float,
        style: PageTurnStyle,
        glowPaint: Paint,
    ) {
        // 强度包络与组合期层同一口径：正弦包络，方向只换缘不抬强度；静止 / 越界回 0。
        val intensity = InkTurnMotion.glowIntensity(progress, direction)
        if (widthPx <= 0 || heightPx <= 0 || intensity <= 0f) return

        // 普通方法不读 LocalSkin：plain 路径回落默认皮肤色板（绢帛墨金），避免在非组合期取 CompositionLocal。
        val palette: SkinPalette = SkinRegistry.default.palette
        // 带宽逐条保留：14dp，钳到页宽以内，窄页不溢出页缘。
        val band = GLOW_BAND_DP.dpToPx().coerceAtMost(widthPx.toFloat())
        val next = direction == EdgeDirection.Next

        // 右缘辉光：自右缘向内渐隐；左缘镜像。端点色 = 描金一阶亮金 gold1，内收端 = 暖辉光槽 glowWarm。
        val edgeX = if (next) widthPx.toFloat() else 0f
        val innerX = if (next) widthPx - band else band
        val key = (widthPx.toLong() shl 1) or if (next) 1L else 0L
        val shader = cachedGlowShader?.takeIf { cachedGlowKey == key } ?: LinearGradient(
            edgeX, 0f, innerX, 0f,
            intArrayOf(Color(palette.gold1).toArgb(), Color(palette.glowWarm).toArgb()),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        ).also { cachedGlowShader = it; cachedGlowKey = key }
        glowPaint.shader = shader
        // alpha 档逐条保留：强度 0f..1f 线性映到 0..255，越界夹回，不另抬峰值。
        glowPaint.alpha = (intensity * 255f).toInt().coerceIn(0, 255)

        val left = if (next) widthPx - band else 0f
        val right = if (next) widthPx.toFloat() else band
        canvas.drawRect(left, 0f, right, heightPx.toFloat(), glowPaint)

        // 复用画笔归还空 shader：防止下一绘制单元残留本层渐变。
        glowPaint.shader = null
    }
}

/**
 * 翻页辉光叠层（组合期契约入口）：强度随翻页进度起落、随方向换缘；静止（进度 0 / 整定复位）
 * 辉光恒 0，静态页面不出光。
 *
 * 视觉参数逐条保留自旧自绘件：带宽 14dp、两段渐变 stop 0f / 1f、强度包络由 [InkTurnMotion]
 * 正弦给出、翻页方向联动（Next 右缘 / Prev 左缘）。本件不承载粒子、色温轴、进场时长与低端降级
 * 档：粒子 / 色温归墨爆与烛光件，时长归翻页弹簧，低端降档随渲染层降级路径，辉光本身不被砍成纯色块。
 *
 * @param progress 翻页进度 0f..1f；≤0 / 已整定不绘制。
 * @param direction 翻页方向，决定辉光落左缘还是右缘。
 * @param style 翻页形态（PeelCorner / Slide）；两形态共用同一辉光口径。
 * @param modifier 外层修饰；本层不注册 pointerInput，手势全透下层。
 */
@Composable
fun InkTurnGlowLayer(
    progress: Float,
    direction: EdgeDirection,
    style: PageTurnStyle,
    modifier: Modifier = Modifier,
) {
    // 皮肤色板只在组合期读一次：LocalSkin 缺省回落绢帛墨金、未提供皮肤不抛异常；普通绘制方法不进此读取。
    val palette = LocalSkin.current.palette
    // 强度包络：与旧自绘件同一公式，方向只换缘、不改变包络峰值。
    val intensity = InkTurnMotion.glowIntensity(progress, direction)

    Box(
        modifier = modifier.drawWithCache {
            // 进度 ≤0 / 尺寸非法不建 Brush：零开销护栏，静态页面不产生渐变对象。
            val band = InkTurnGlow.GLOW_BAND_DP.dp.toPx().coerceAtMost(size.width)
            val brush = if (intensity > 0f && band > 0f) {
                val next = direction == EdgeDirection.Next
                val edgeX = if (next) size.width else 0f
                val innerX = if (next) size.width - band else band
                // 页缘端点：描金一阶亮金 gold1（承接旧 EasternTokens.gold 暖金）；
                // 内收端点：暖辉光槽 glowWarm（承接旧 EasternTokens.goldGlow 微光，槽位自带半透，不再件内复乘派生 alpha）。
                // colorStops 形参是 vararg Pair<Float, Color>，必须传 arrayOf 而不是 listOf（listOf 会报 Array<out Pair> 不匹配）。
                Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0f to Color(palette.gold1),
                        1f to Color(palette.glowWarm),
                    ),
                    startX = edgeX,
                    endX = innerX,
                )
            } else {
                null
            }

            onDrawBehind {
                brush ?: return@onDrawBehind
                val next = direction == EdgeDirection.Next
                val left = if (next) size.width - band else 0f
                val right = if (next) size.width else band
                drawRect(
                    brush = brush,
                    topLeft = Offset(left, 0f),
                    size = Size(right - left, size.height),
                    // alpha 档逐条保留：强度 0f..1f 作为整层透明度，越界由包络夹住。
                    alpha = intensity,
                )
            }
        },
    )
}
