package io.legado.app.ui.config.sound

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.ui.book.read.ink.InkFonts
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
            title = stringResource(R.string.sfx_feedback_title),
            summary = mode.toastLabel,
            keywords = listOf("sound", "音效", "声音", "InkSoundPool"),
            onClick = {
                val next = SfxPlaybackEntry.cycleMode()
                modeCode = next.code
            },
        ),
        B3ValueRow(
            title = stringResource(R.string.sfx_mode_title),
            summary = mode.toastLabel,
            keywords = listOf("sound", "档位", "三态", "全响", "仅音效"),
            onClick = { modeSheetVisible = true },
        ),
        B3ValueRow(
            title = stringResource(R.string.sfx_volume_title),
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
        title = stringResource(R.string.sfx_mode_title),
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
internal fun SoundEffectVolumeSheet(
    visible: Boolean,
    current: Int,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var level by remember(current) { mutableIntStateOf(current.coerceIn(0, 100)) }
    val volumeDesc = stringResource(R.string.sfx_volume_title)
    val thumbHalfPx = with(LocalDensity.current) { 8.dp.toPx() }
    var trackWidthPx by remember { mutableFloatStateOf(0f) }
    InkBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = stringResource(R.string.sfx_volume_title),
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = stringResource(R.string.sfx_volume_label),
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    text = "$level%",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeSansFamily,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    // D4 触达：可视高度仍按规格是 4dp 轨道 + 16dp 拇指，但**手势与语义挂在 48dp 外框上**。
                    // 原先是 24dp，低于 Material 最小触达 48dp；这里把外框撑到 48dp、子元素靠
                    // contentAlignment 垂直居中，视觉尺寸一点没变，手指和读屏却拿到了 48dp 的落点。
                    .height(48.dp)
                    // D4 无障碍：滑杆是手绘 Box + 只挂了 detectHorizontalDragGestures，
                    // 读屏下既不可聚焦也念不出当前值，等于「音效音量」这行对无障碍用户不可操作。
                    // 这里补三件事（纯语义，不改布局、不改绘制）：念出标题与当前百分值、
                    // 报 0–100 区间、提供 setProgress 让读屏的加减手势能真正改值。
                    .semantics {
                        contentDescription = volumeDesc
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            current = level.toFloat(),
                            range = 0f..100f,
                            steps = 99,
                        )
                        setProgress { target ->
                            val next = target.coerceIn(0f, 100f).toInt()
                            if (next == level) {
                                false
                            } else {
                                level = next
                                true
                            }
                        }
                    }
                    .onSizeChanged { trackWidthPx = it.width.toFloat() }
                    // 点轨道即跳档：原先只挂了拖动手势，用户点在 80% 处毫无反应（只能拖，不能点），
                    // 这是音量滑杆最常见的误用点。读屏走上面的 setProgress，触摸走这条。
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val width = size.width.toFloat()
                            if (width > 0f) {
                                level = ((offset.x / width).coerceIn(0f, 1f) * 100).roundToInt()
                            }
                        }
                    }
                    // 拖动改**绝对定位**：原先用 dragAmount 累加，且 pointerInput(level) 把 level 当 key
                    // —— 每改变一档就重启手势识别器，拖动过程一顿一顿，长距离拖还会因累加误差偏离手指。
                    // 改成按手指的绝对 x 折算档位：拇指始终贴住手指，无需重启，也不怕快速甩动。
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val width = size.width.toFloat()
                            if (width > 0f) {
                                level = ((change.position.x / width).coerceIn(0f, 1f) * 100).roundToInt()
                            }
                        }
                    },
                // 垂直居中：原先是默认 TopStart，4dp 轨道与 16dp 拇指顶边对齐 → 拇指中心比轨道中心低 6dp，
                // 本来就错位；居中后两者中心重合，同一次改动把这个视觉问题一并修掉。
                contentAlignment = Alignment.CenterStart,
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
                        // 拇指横向夹在 [半宽, 全宽-半宽] 内：原先 0% 时中心贴 x=0，16dp 拇指有 8dp 溢出轨道左端
                        // 被裁掉，100% 时右侧同样被裁；夹住后两端都完整可见（与底栏 ProgressTrack 同一口径）。
                        .offset {
                            val maxCenter = (trackWidthPx - thumbHalfPx).coerceAtLeast(thumbHalfPx)
                            val center = (level / 100f * trackWidthPx).coerceIn(thumbHalfPx, maxCenter)
                            IntOffset((center - thumbHalfPx).roundToInt(), 0)
                        }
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
                // 注意：InkButton 有两个重载（主重载 onClick 在第 2 位、尾随 lambda 重载 onClick 在末位），
                // 参数类型完全相同。若全用命名参数（text=/variant=/onClick=）两个重载同时成立，
                // 依赖编译器"少用默认值者优先"的细则去裁决——首次进 CI 不该赌这个。
                // 这里把 onClick 放成**第二个位置实参**：尾随 lambda 重载的第 2 位是 variant(InkButtonVariant)，
                // 类型不匹配直接出局，只剩主重载，零歧义。
                InkButton(stringResource(R.string.cancel), onDismiss, variant = InkButtonVariant.SECONDARY)
                Spacer(Modifier.size(8.dp))
                InkButton(stringResource(R.string.sfx_volume_confirm), { onConfirm(level) }, variant = InkButtonVariant.PRIMARY)
            }
        }
    }
}
