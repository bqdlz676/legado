package io.legado.app.ui.config.sound

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.b3.B3Row
import io.legado.app.ui.config.b3.B3ValueRow
import io.legado.app.ui.config.settings.BasicText
import io.legado.app.ui.config.settings.ListPickSheet
import kotlin.math.roundToInt

/**
 * 音效设置行装配（B3 阅读分组接入位）。
 *
 * 三行均读写同一同源状态位：
 * - 音效反馈：点一下循环三态（全响 → 仅音效 → 全静 → 全响），行内摘要随新态刷新；
 * - 音效档位：列表单选三态，落盘后回写同源状态位；
 * - 音效音量：滑杆调 0–100 档位，落既有偏好体系键 `sfxVolume`。
 *
 * 状态源唯一落在 [SfxPlaybackEntry] 委托的基线 [io.legado.app.audio.InkSoundPool] 同源位，
 * 页面不自存第二份开关布尔；铃声态降级与音量钳制规则收口在纯 JVM 策略层，本文件只做
 * 行装配与可见态刷新。资产未入库期间，播放层缺资产静默 no-op，行不伪造可听反馈。
 */
@Composable
fun SoundEffectRows(): List<B3Row> {
    var modeCode by remember { mutableStateOf(SfxPlaybackEntry.currentMode().code) }
    var volume by remember { mutableIntStateOf(SfxPlaybackEntry.currentVolume()) }
    var modeSheetVisible by remember { mutableStateOf(false) }
    var volumeSheetVisible by remember { mutableStateOf(false) }

    val mode = SfxMode.fromCode(modeCode)

    val rows: List<B3Row> = listOf(
        B3ValueRow(
            title = "音效反馈",
            summary = mode.toastLabel,
            keywords = listOf("sound", "音效", "声音", "InkSoundPool"),
            onClick = {
                val next = SfxPlaybackEntry.cycleMode()
                modeCode = next.code
            },
        ),
        B3ValueRow(
            title = "音效档位",
            summary = mode.toastLabel,
            keywords = listOf("sound", "档位", "三态", "全响", "仅音效"),
            onClick = { modeSheetVisible = true },
        ),
        B3ValueRow(
            title = "音效音量",
            summary = "$volume%",
            keywords = listOf("volume", "音量", "滑杆", "声音"),
            onClick = { volumeSheetVisible = true },
        ),
    )

    SoundEffectModeSheet(
        visible = modeSheetVisible,
        current = mode,
        onPick = { picked ->
            SfxPlaybackEntry.selectMode(picked)
            modeCode = picked.code
        },
        onDismiss = { modeSheetVisible = false },
    )

    SoundEffectVolumeSheet(
        visible = volumeSheetVisible,
        current = volume,
        onConfirm = { next ->
            SfxPlaybackEntry.setVolume(next)
            volume = SfxPlaybackEntry.currentVolume()
        },
        onDismiss = { volumeSheetVisible = false },
    )

    return rows
}

/**
 * 三态单选弹层：条目与落盘值对齐基线 [SfxMode] code（0 全响 / 1 仅音效 / 2 全静）。
 */
@Composable
private fun SoundEffectModeSheet(
    visible: Boolean,
    current: SfxMode,
    onPick: (SfxMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = SfxMode.entries.map { it.toastLabel }
    val values = SfxMode.entries.map { it.code.toString() }
    ListPickSheet(
        visible = visible,
        title = "音效档位",
        entries = entries,
        values = values,
        current = current.code.toString(),
        onPick = { value ->
            onPick(SfxMode.fromCode(value.toInt()))
        },
        onDismiss = onDismiss,
    )
}

/**
 * 音量滑杆弹层：档位 0–100，拖动即时更新本地可见态，确定后落盘；取消不写偏好。
 */
@Composable
private fun SoundEffectVolumeSheet(
    visible: Boolean,
    current: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var level by remember(current) { mutableIntStateOf(current.coerceIn(0, 100)) }
    val thumbHalfPx = with(LocalDensity.current) { 8.dp.toPx() }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    InkBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "音效音量",
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "音量",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    text = "$level%",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .onSizeChanged { trackWidthPx = it.width.toFloat() }
                    .pointerInput(level) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            val width = size.width.toFloat().takeIf { it > 0f } ?: return@detectHorizontalDragGestures
                            val fraction = level / 100f + dragAmount / width
                            level = (fraction.coerceIn(0f, 1f) * 100).roundToInt()
                        }
                    },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ComponentTokens.bgSurface),
                )
                Box(
                    Modifier
                        .fillMaxWidth(level / 100f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ComponentTokens.brandGold),
                )
                Box(
                    Modifier
                        .offset { IntOffset(((level / 100f * trackWidthPx) - thumbHalfPx).roundToInt(), 0) }
                        .size(16.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ComponentTokens.brandGold),
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                InkButton(
                    text = "取消",
                    variant = InkButtonVariant.SECONDARY,
                    onClick = onDismiss,
                )
                Spacer(Modifier.size(8.dp))
                InkButton(
                    text = "确定",
                    variant = InkButtonVariant.PRIMARY,
                    onClick = { onConfirm(level) },
                )
            }
        }
    }
}
