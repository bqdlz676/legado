package io.legado.app.ui.book.read.ink

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.toArgb
import io.legado.app.ui.components.EasternTokens
import io.legado.app.utils.dpToPx

/**
 * 翻页页缘暖金辉光（X56）。
 *
 * 沿当前翻页方向的活动页缘叠一条暖金渐变辉光：Prev 落左缘、Next 落右缘；强度读
 * [InkTurnMotion.glowIntensity]，随翻页进度起落、随方向换缘。进度 0 / 已整定不绘制，
 * 静态页面不出光。颜色只取 [EasternTokens] 暖金 / 微光，本件不裸写色值。
 *
 * 口径与 [FrostGlass] 一致：RenderEffect / 渐变只作用于本层自绘内容，窗口级 backdrop
 * 采样由窗口层统一 mediate，此处不伪造背景截获模糊。
 */
object InkTurnGlow {

    /** 辉光带宽（dp）；一档，变体不另传私有值。 */
    private const val GLOW_BAND_DP: Float = 14f

    /**
     * 沿活动页缘画暖金辉光。
     *
     * @param canvas 目标画布。
     * @param widthPx 页宽 px；≤0 直接返回，不绘制。
     * @param heightPx 页高 px；≤0 直接返回，不绘制。
     * @param direction 翻页方向，决定辉光落左缘还是右缘。
     * @param progress 翻页进度 0f..1f；≤0 / 已整定不绘制。
     * @param style 翻页形态（PeelCorner / Slide）；两形态共用同一辉光口径。
     * @param glowPaint 复用画笔；shader / alpha 由本件覆写，返回前清 shader。
     */
    fun drawEdgeGlow(
        canvas: Canvas,
        widthPx: Int,
        heightPx: Int,
        direction: EdgeDirection,
        progress: Float,
        style: PageTurnStyle,
        glowPaint: Paint,
    ) {
        val intensity = InkTurnMotion.glowIntensity(progress, direction)
        if (widthPx <= 0 || heightPx <= 0 || intensity <= 0f) return

        val band = GLOW_BAND_DP.dpToPx().coerceAtMost(widthPx.toFloat())
        val next = direction == EdgeDirection.Next

        // 右缘辉光：自右缘向内渐隐；左缘镜像。端点色 = 暖金，内收端 = 暖金微光。
        val edgeX = if (next) widthPx.toFloat() else 0f
        val innerX = if (next) widthPx - band else band
        val shader = LinearGradient(
            edgeX, 0f, innerX, 0f,
            intArrayOf(EasternTokens.gold.toArgb(), EasternTokens.goldGlow.toArgb()),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowPaint.shader = shader
        glowPaint.alpha = (intensity * 255f).toInt().coerceIn(0, 255)

        val left = if (next) widthPx - band else 0f
        val right = if (next) widthPx.toFloat() else band
        canvas.drawRect(left, 0f, right, heightPx.toFloat(), glowPaint)

        glowPaint.shader = null
    }
}
