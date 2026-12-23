package io.legado.app.ui.book.read.ink

import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import io.legado.app.utils.dpToPx
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * 章节氛围主题（切片-09 §3.2「章节氛围层」）。
 *
 * 为什么只立枚举不立自由串：主题由章节标题关键词解析得到，有限档位便于后续扩档
 * （山水 / 行旅 / 夜色…）；未收录章节解析为 null，氛围层静默不显示，不留空数据态。
 */
enum class ChapterAtmosphereTheme {
    /** 战场：远处极淡水墨战场轮廓（山脊 / 阵形剪影），粒子勾勒，不是贴图。 */
    BATTLE,
}

/**
 * 章节标题 → 氛围主题解析器。
 *
 * 关键词表可扩展；标题为空 / 未收录一律回落 null（氛围层零绘制兜底）。
 * 适用条件：章节标题能取到时在渲染层 [VerticalPageView.bindChapter] 调用；
 * 无主题数据时不抛异常、不画空轮廓。
 */
object ChapterAtmosphereResolver {

    fun resolve(title: String?): ChapterAtmosphereTheme? {
        val text = title?.trim().orEmpty()
        if (text.isEmpty()) return null
        // 城濮之战 → 战场氛围；后续战役关键词在此扩列。
        if (text.contains("城濮")) return ChapterAtmosphereTheme.BATTLE
        return null
    }
}

/** 单颗氛围轮廓粒子：归一化坐标 + 半径档 + 明灭相位。 */
internal data class AtmosphereDot(
    val xRatio: Float,
    val yRatio: Float,
    val radiusRatio: Float,
    val phase: Float,
)

/**
 * 章节氛围粒子层（渲染层自绘，纯 Android Canvas）。
 *
 * 规格口径（§3.2）：读《城濮之战》→ 远处极淡水墨战场轮廓粒子，**不是图是粒子勾勒**。
 * 本层只持有点云：轮廓由点沿山脊线采样连成；不加载位图、不画填充剪影。
 *
 * 不变式：
 *  - 主题为 null（无主题数据）时 [dots] 为空，[draw] 直接返回，整层零开销；
 *  - 点云由固定种子一次性生成，跨帧稳定不闪；尺寸变化后按新尺寸重建；
 *  - 颜色 / 透明度 / 半径档只取 [InkTokens] 既有 token，不在本件内联裸色值。
 */
internal class ChapterAtmosphereLayer(
    /** 固定种子：同一章节每次进章轮廓可复现，避免每帧随机抖动。 */
    private val seed: Long,
) {
    /** 当前绑定主题；null = 无主题数据，氛围层静默。 */
    var theme: ChapterAtmosphereTheme? = null
        private set

    private var dots: List<AtmosphereDot> = emptyList()
    private var boundWidthPx: Int = 0
    private var boundHeightPx: Int = 0

    /** 轮廓点半径 px 缓存：dpToPx 只在尺寸回填时算一次，避免每帧重复换算。 */
    private var minRadiusPx: Float = 0f
    private var maxRadiusPx: Float = 0f

    /** 绑定章节主题；null 解绑（清空点云，层内不再绘制）。 */
    fun bind(theme: ChapterAtmosphereTheme?) {
        this.theme = theme
        rebuild()
    }

    /** 尺寸变化回填；与 View onSizeChanged 同口径，尺寸非正回落空层。 */
    fun onSizeChanged(widthPx: Int, heightPx: Int) {
        boundWidthPx = widthPx
        boundHeightPx = heightPx
        rebuild()
    }

    /** 按当前主题重建点云；无主题 / 空尺寸直接清空，不产生 NaN 坐标。 */
    private fun rebuild() {
        val current = theme
        val w = boundWidthPx
        val h = boundHeightPx
        if (current == null || w <= 0 || h <= 0) {
            dots = emptyList()
            return
        }
        // 半径 px 随尺寸回填重算；密度进程内不变，缓存后不再每帧走 dpToPx。
        minRadiusPx = InkTokens.PARTICLE_RADIUS_MIN_DP.value.dpToPx()
        maxRadiusPx = InkTokens.PARTICLE_RADIUS_MAX_DP.value.dpToPx()
        val rand = Random(seed)
        val stepPx = ATMOSPHERE_STEP_DP.dpToPx().coerceAtLeast(1f)
        val built = ArrayList<AtmosphereDot>()

        when (current) {
            ChapterAtmosphereTheme.BATTLE -> {
                // 两道远山轮廓：后岭偏高偏淡，前岭偏低略深；点沿脊线等距采样勾勒。
                // 脊线用双层正弦叠加成起伏山脊，相位 / 振幅由种子固定，跨帧稳定。
                for (ridge in 0..1) {
                    val backRidge = ridge == 0
                    val baseY = h * if (backRidge) 0.58f else 0.70f
                    val amplitude = h * if (backRidge) 0.07f else 0.05f
                    val phase0 = rand.nextFloat() * (2f * PI.toFloat())
                    var x = 0f
                    while (x < w) {
                        val xr = x / w
                        val ridgeWave = sin(2f * PI.toFloat() * (xr * 1.5f) + phase0) * 0.6f +
                            sin(2f * PI.toFloat() * (xr * 3.7f) + phase0 * 1.7f) * 0.4f
                        val y = baseY + amplitude * ridgeWave
                        built.add(
                            AtmosphereDot(
                                xRatio = xr,
                                yRatio = y / h,
                                radiusRatio = rand.nextFloat(),
                                phase = rand.nextFloat() * (2f * PI.toFloat()),
                            ),
                        )
                        x += stepPx
                    }
                }
            }
        }
        dots = built
    }

    /**
     * 绘制氛围轮廓点云。
     *
     * @param motionActive 静置 / 低端静止档不挂明灭动画；明灭只改透明度，点不离脊线。
     */
    fun draw(
        canvas: Canvas,
        widthPx: Int,
        heightPx: Int,
        nowMs: Long,
        motionActive: Boolean,
        paint: Paint,
    ) {
        if (dots.isEmpty()) return
        // 半径 px 走 rebuild 回填的缓存；缓存未就位（极端首帧）才现算兜底。
        val minRadius = if (minRadiusPx > 0f) minRadiusPx else InkTokens.PARTICLE_RADIUS_MIN_DP.value.dpToPx()
        val maxRadius = if (maxRadiusPx > 0f) maxRadiusPx else InkTokens.PARTICLE_RADIUS_MAX_DP.value.dpToPx()
        paint.color = InkTokens.TEXT_PRIMARY.toArgb()

        val cycle = if (motionActive) {
            (nowMs % InkTokens.PARTICLE_TWINKLE_PERIOD_MS) /
                InkTokens.PARTICLE_TWINKLE_PERIOD_MS.toFloat()
        } else {
            1f
        }
        for (dot in dots) {
            val twinkle = if (motionActive) {
                0.7f + 0.3f * sin(2f * PI.toFloat() * cycle + dot.phase)
            } else {
                1f
            }
            val radius = minRadius + (maxRadius - minRadius) * dot.radiusRatio
            paint.alpha = (InkTokens.PARTICLE_ALPHA * twinkle * 255)
                .roundToInt()
                .coerceIn(0, 255)
            canvas.drawCircle(
                dot.xRatio * widthPx,
                dot.yRatio * heightPx,
                radius,
                paint,
            )
        }
        paint.alpha = 255
    }

    private companion object {
        /** 轮廓采样步长 dp：点距过密抢正文视线，过疏轮廓断线。 */
        const val ATMOSPHERE_STEP_DP: Float = 6f
    }
}
