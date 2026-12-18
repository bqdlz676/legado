package io.legado.app.ui.map.guide

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 新手引导独立叠加层（MAP-GUIDE-01）。
 *
 * 〔分层断言〕本件是纯 Compose 叠加层：不改 3D 场景树、不持渲染句柄，只在自己 layer
 * 绘制步骤卡与「跳过」「下一步 / 完成」按钮；显隐由宿主按 [GuideController] 判定结果控制。
 *
 * 〔kill switch〕脚本为空 / 步骤下标越界时本件不挂载任何节点，不遮地图、不阻断进入。
 *
 * 〔视觉口径〕色 / 间距 / 圆角 / 线宽全部走 [ComponentTokens] 既有槽；按钮触控热区 ≥48dp；
 * 对比度 ≥4.5:1；无 emoji 图标；进场只做简短淡入，不做阻塞动画。
 */
@Composable
internal fun GuideOverlay(
    script: GuideScript,
    stepIndex: Int,
    onSkip: () -> Unit,
    onNext: () -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // kill switch：无步骤 / 下标越界直接不挂载，容器不占位、不遮地图。
    val steps = script.steps
    if (steps.isEmpty() || stepIndex !in steps.indices) return
    val step = steps[stepIndex]
    val isLast = stepIndex == steps.lastIndex

    // 简短进场淡入：弹簧档位收口 token；不做位移 / 缩放等阻塞动画。
    val enterAlpha by animateFloatAsState(
        targetValue = 1f,
        animationSpec = ComponentTokens.bubbleSpring(),
        label = "guide-overlay-enter-alpha",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer(alpha = enterAlpha)
            .padding(ComponentTokens.spaceXl),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .padding(ComponentTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            // 进度与锚点：进度用文字阶；锚点是语义名，不绑像素坐标。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "第 ${stepIndex + 1} / ${steps.size} 步",
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                BasicText(
                    text = "锚点：${step.anchor}",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }

            BasicText(
                text = step.title,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            BasicText(
                text = step.body,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GuideActionButton(
                    text = "跳过",
                    primary = false,
                    contentDescription = "跳过新手引导",
                    onClick = onSkip,
                )
                if (isLast) {
                    GuideActionButton(
                        text = "完成",
                        primary = true,
                        contentDescription = "完成新手引导",
                        onClick = onComplete,
                    )
                } else {
                    GuideActionButton(
                        text = "下一步",
                        primary = true,
                        contentDescription = "下一步",
                        onClick = onNext,
                    )
                }
            }
        }
    }
}

/**
 * 引导动作按钮：48dp 高热区 + token 配色；主次只差底色与字色，不另造字号档。
 * 读屏名显式给出，不只靠形状线索。
 */
@Composable
private fun GuideActionButton(
    text: String,
    primary: Boolean,
    contentDescription: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            // 热区下限 48dp：heightIn 不死高，200% 字号下文字长高也不裁字形。
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(if (primary) ComponentTokens.brandGold else ComponentTokens.bgPage)
            .border(
                ComponentTokens.borderWidth,
                ComponentTokens.colorDivider,
                RoundedCornerShape(ComponentTokens.buttonRadius),
            )
            .clickable(onClick = onClick)
            .semantics { contentDescription = contentDescription }
            .padding(horizontal = ComponentTokens.spaceLg, vertical = ComponentTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = if (primary) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
