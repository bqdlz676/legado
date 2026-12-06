package io.legado.app.ui2.backuppage.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 备份动作卡：主钮「立即备份」，次钮「从文件恢复」。
 *
 * 状态与点击后果：
 *  - 主钮走 accent 暖金底，次钮走浮起纸面；点按分别经 [onBackup] / [onRestore] 回传，
 *    是否可用（范围全空 / 运行中）由上层判定，本件不拦截；
 *  - 按下时按钮 spring 缩放到 [PRESSED_SCALE]，松手指回；弹簧刚度 / 阻尼取皮肤 motion。
 */
@Composable
fun BackupActionCard(
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val skin = LocalSkin.current
        PressableButton(
            label = "立即备份",
            labelColor = Color(skin.palette.textPrimary),
            background = Color(skin.palette.accent),
            onClick = onBackup,
            modifier = Modifier.weight(1f),
        )
        PressableButton(
            label = "从文件恢复",
            labelColor = Color(skin.palette.textSecondary),
            background = Color(skin.palette.paperRaised),
            onClick = onRestore,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 按压回弹壳：interactionSource 记录按下态，缩放走弹簧；文案居中。
 * 不可用态的灰度与拦截由上层接线层处理，本件只负责回弹观感。
 */
@Composable
private fun PressableButton(
    label: String,
    labelColor: Color,
    background: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness,
            dampingRatio = spec.motion.springDamping,
        ),
        label = "backup-action-press",
    )
    Box(
        modifier = modifier
            .background(background, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(vertical = 14.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = labelColor, fontSize = 15.sp),
        )
    }
}

/** 按压缩放系数：轻微内收，避免按钮被按塌。 */
private const val PRESSED_SCALE = 0.96f
