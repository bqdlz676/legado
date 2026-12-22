package io.legado.app.ui.book.read.tts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.audio.drive.DriveModeController
import io.legado.app.ui.components.ComponentTokens

/**
 * 驾驶模式暗色覆盖层（AUDIO-DRIVE-01 高对比暗色 + 退出确认）。
 *
 * 〔职责〕驾驶态全屏覆盖：高对比暗色底、书名隐私遮罩、超大播放 / 暂停、快退 15 秒、
 * 快进 30 秒、倍速循环、退出入口。退出先弹确认卡片：确认才恢复进入前进度，取消留在
 * 驾驶态；遮罩渲染失败由快照 [DriveModeController.Snapshot.maskFallback] 走纯色兜底。
 *
 * 〔边界〕本层只读控制器快照渲染，不另存进度 / 倍速；动作经回调转发控制器，避免双份
 * 状态分叉。暗色样式只在本覆盖层内承接，不改动全局主题。
 */
@Composable
fun TtsDriveOverlay(
    snapshot: DriveModeController.Snapshot,
    confirmVisible: Boolean,
    onTogglePlay: () -> Unit,
    onSeekBack15: () -> Unit,
    onSeekForward30: () -> Unit,
    onCycleSpeed: () -> Unit,
    onExitRequest: () -> Unit,
    onExitConfirm: () -> Unit,
    onExitCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPageDark),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(ComponentTokens.spaceLg),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // 隐私遮罩：书名不直出；遮罩失败纯色兜底由快照标记承接。
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                DriveMaskTitle(snapshot.maskedTitle)
                DriveSpeedChip(snapshot.speed, onCycleSpeed)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                DriveBigButton("−15s", ComponentTokens.textSecondary, onSeekBack15)
                DriveBigButton(
                    if (snapshot.playing) "暂停" else "播放",
                    ComponentTokens.textAccent,
                    onTogglePlay,
                    emphasized = true,
                )
                DriveBigButton("+30s", ComponentTokens.textSecondary, onSeekForward30)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                DriveBigButton("退出驾驶", ComponentTokens.textTertiaryReadable, onExitRequest)
            }
        }

        if (confirmVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                DriveExitConfirmCard(onConfirm = onExitConfirm, onCancel = onExitCancel)
            }
        }
    }
}

@Composable
private fun DriveMaskTitle(title: String) {
    BasicText(
            text = title,
            style = TextStyle(color = ComponentTokens.textPrimaryDark, fontSize = ComponentTokens.fontSize12_5, fontWeight = FontWeight.SemiBold),
        )
}

@Composable
private fun DriveSpeedChip(speed: Float, onCycleSpeed: () -> Unit) {
    Row(
        modifier = Modifier
            .background(ComponentTokens.bgOverlay, RoundedCornerShape(ComponentTokens.pillRadius))
            .clickable(onClick = onCycleSpeed)
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        horizontalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = "倍速 ${"%.2f".format(speed)}",
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize11),
        )
    }
}

@Composable
private fun DriveBigButton(
    label: String,
    color: Color,
    onClick: () -> Unit,
    emphasized: Boolean = false,
) {
    val size = if (emphasized) 88.dp else 72.dp
    Row(
        modifier = Modifier
            .size(size)
            .background(
                if (emphasized) ComponentTokens.bgOverlay else ComponentTokens.bgPage,
                RoundedCornerShape(ComponentTokens.buttonRadius),
            )
            .clickable(onClick = onClick)
            .padding(ComponentTokens.spaceSm),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = color, fontSize = ComponentTokens.fontSize12_5, fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun DriveExitConfirmCard(
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        modifier = Modifier
            .background(
                ComponentTokens.bgSurface,
                RoundedCornerShape(ComponentTokens.cardRadius),
            )
            .padding(ComponentTokens.spaceLg),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
    ) {
        BasicText(
            text = "退出驾驶模式？",
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = ComponentTokens.fontSize12_5, fontWeight = FontWeight.SemiBold),
        )
        BasicText(
            text = "退出后恢复进入前阅读进度与书名显示。",
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize12),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .background(ComponentTokens.bgOverlay, RoundedCornerShape(ComponentTokens.buttonRadius))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
            ) {
                BasicText(
            text = "继续驾驶",
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize12),
        )
            }
            Row(
                modifier = Modifier
                    .padding(start = ComponentTokens.spaceSm)
                    .background(ComponentTokens.textAccent, RoundedCornerShape(ComponentTokens.buttonRadius))
                    .clickable(onClick = onConfirm)
                    .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
            ) {
                BasicText(
            text = "确认退出",
            style = TextStyle(color = ComponentTokens.bgPage, fontSize = ComponentTokens.fontSize12, fontWeight = FontWeight.SemiBold),
        )
            }
        }
    }
}
