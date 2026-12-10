package io.legado.app.ui.card.battleparticle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.card.CardTokens
import io.legado.app.ui.components.ComponentTokens
import kotlin.math.sin

/**
 * 落文 · 战役卡片粒子层 + 阶段切换（章节战役视图）。
 *
 * 绘制数据全部来自 [BattleParticleKernel] 出参；本文件不含几何 / 取整规则，
 * 阶段切换回调真实回写本地阶段态，下一帧内核按新阶段系数重算（密度 / 速度 / 寿命）。
 *
 * 规格锚点：
 * - `docs/落文-规格切片/切片-03-设计token与四层框架.md:324`：氛围粒子「极淡，不高于 #000 8%」，
 *   低端 / 减弱动效降级静态——粒子墨色 alpha 收口在 0.08 以内。
 * - `docs/落文-规格切片/切片-07-3D战役回放.md:82`：阶段铜点当前点亮暖金、其余暗，点击跳转 phase。
 */

/** 卡片默认战役轮廓（归一化 0..1 凸多边形）；缺数据源时兜底，不贴剪影图。 */
val DefaultBattleOutline: List<BPoint> = listOf(
    BPoint(0.15f, 0.25f),
    BPoint(0.85f, 0.25f),
    BPoint(0.90f, 0.80f),
    BPoint(0.10f, 0.80f),
)

/**
 * 粒子层：把内核出生参数画成沿轮廓的淡墨微粒。
 *
 * @param frame 内核一帧出参；降级 / 静态快照帧照画出生点，不做漂移动画。
 * @param progress 动画进度 [0,1]；静态快照下内核 [BattleParticleKernel.positionAt] 恒返回出生点。
 */
@Composable
fun BattleParticleLayer(
    frame: BattleFrame,
    modifier: Modifier = Modifier,
    progress: Float = 0f,
) {
    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        frame.births.forEach { birth ->
            val pos = BattleParticleKernel.positionAt(birth, progress)
            val cx = pos.x * width
            val cy = pos.y * height
            // 半径按卡片短边缩放；相位错开闪烁，静态快照下相位冻结在出生值。
            val radius = birth.radius * width.coerceAtMost(height)
            val twinkle = if (frame.staticSnapshot) {
                1f
            } else {
                0.6f + 0.4f * sin((progress * 2.0 * Math.PI + birth.phase * 9.0)).toFloat()
            }
            // 墨色 alpha ≤ 8%（切片-03:322）；寿命越低越淡。
            val alpha = 0.08f * birth.life * twinkle
            drawCircle(
                color = CardTokens.ink,
                radius = radius,
                center = Offset(cx, cy),
                alpha = alpha.coerceIn(0f, 0.08f),
            )
        }
    }
}

/**
 * 五阶段铜点切换条：当前阶段点亮暖金，其余云灰；点击真实触发 [onSelect]，
 * 由卡片层回写阶段态并重跑内核映射。
 */
@Composable
fun BattleStageSwitch(
    current: BattleStage,
    onSelect: (BattleStage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BattleStage.entries.forEach { stage ->
            val lit = stage == current
            Box(
                modifier = Modifier
                    .clickable { onSelect(stage) }
                    .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 铜点：点亮暖金，未点亮云灰（切片-07:82 口径）。
                    Canvas(Modifier.size(6.dp)) {
                        drawCircle(
                            color = if (lit) CardTokens.warmGold else CardTokens.cloudGray,
                            radius = size.minDimension / 2f,
                        )
                    }
                    Spacer(Modifier.size(ComponentTokens.spaceXs))
                    BasicText(
                        text = stage.label,
                        style = TextStyle(
                            fontSize = 9.sp,
                            color = if (lit) CardTokens.warmGold else CardTokens.cloudGray,
                        ),
                    )
                }
            }
        }
    }
}

/** 供卡片层一次性取内核帧：阶段 / 损耗 / 轮廓变化时重算，同参同果。 */
@Composable
fun rememberBattleFrame(
    outline: List<BPoint>,
    particleCount: Int,
    stage: BattleStage,
    lossRatio: Float,
    reduceMotion: Boolean = false,
): BattleFrame = remember(outline, particleCount, stage, lossRatio, reduceMotion) {
    BattleParticleKernel.bind(
        polygon = outline,
        particleCount = particleCount,
        stage = stage,
        lossRatio = lossRatio.toDouble(),
        reduceMotion = reduceMotion,
    )
}
