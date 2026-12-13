package io.legado.app.ui.book.read.config

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 朗读面板（对应旧 `dialog_read_aloud.xml`）。
 *
 * 旧链路口径（ReadAloudDialog.kt）：
 * - 引擎行：引擎名 + 下拉箭头，点选切换朗读引擎；
 * - 传输行：上一章 / 上一句 / 播放暂停 / 停止 / 下一句 / 下一章；
 * - 定时行：定时滑杆 max 180（分钟）+ 定时标签；
 * - 语速行：语速值 + 跟随系统开关；减 / 增按钮夹语速滑杆 max 45；
 * - 底部入口：目录 / 主菜单 / 后台 / 设置。
 *
 * 朗读引擎实例、TTS 调度、SP 读写与页面跳转全部归宿主；本组件只收纯展示状态与回调 lambda，
 * 不持 Context / VM / SP / DAO / 位图。
 */

/** 面板快照。 */
data class ReadAloudState(
    val engineName: String,
    val playing: Boolean,
    val timerMinutes: Int,
    val timerLabel: String,
    val speechRate: Int,
    val speechRateLabel: String,
    val followSystem: Boolean,
)

/**
 * @param state 面板快照。
 * @param onPickEngine 切换朗读引擎。
 * @param onPrevChapter 上一章。
 * @param onNextChapter 下一章。
 * @param onPrevSentence 上一句。
 * @param onPlayPause 播放 / 暂停切换。
 * @param onStop 停止朗读。
 * @param onNextSentence 下一句。
 * @param onTimerChange 定时分钟数变化。
 * @param onFollowSystem 跟随系统语速开关变化。
 * @param onSpeechReduce 语速减一档。
 * @param onSpeechAdd 语速加一档。
 * @param onOpenCatalog 打开目录。
 * @param onOpenMainMenu 打开主菜单。
 * @param onOpenBackstage 切到后台。
 * @param onOpenSetting 打开朗读设置。
 */
@Composable
fun ReadAloudPanel(
    state: ReadAloudState,
    onPickEngine: () -> Unit,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPrevSentence: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNextSentence: () -> Unit,
    onTimerChange: (Int) -> Unit,
    onFollowSystem: (Boolean) -> Unit,
    onSpeechRate: (Int) -> Unit,
    onSpeechReduce: () -> Unit,
    onSpeechAdd: () -> Unit,
    onOpenCatalog: () -> Unit,
    onOpenMainMenu: () -> Unit,
    onOpenBackstage: () -> Unit,
    onOpenSetting: () -> Unit,
) {
    DialogPanel {
        // 引擎行
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .clickable(onClick = onPickEngine)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Glyph("♪")
            androidx.compose.foundation.text.BasicText(
                state.engineName,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Glyph("▼")
        }

        // 传输行
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ActionGlyph("‹‹", onPrevChapter, Modifier.weight(1f))
            ActionGlyph("‹", onPrevSentence, Modifier.weight(1f))
            ActionGlyph(if (state.playing) "❚❚" else "▶", onPlayPause, Modifier.weight(1f))
            ActionGlyph("■", onStop, Modifier.weight(1f))
            ActionGlyph("›", onNextSentence, Modifier.weight(1f))
            ActionGlyph("››", onNextChapter, Modifier.weight(1f))
        }

        // 定时行
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Glyph("⏱")
            Box(Modifier.weight(1f)) {
                DialogSliderRow(
                    title = "Timer",
                    value = state.timerMinutes,
                    max = 180,
                    onValueChange = onTimerChange,
                )
            }
            androidx.compose.foundation.text.BasicText(
                state.timerLabel,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }

        // 语速行
        DialogCheckRow(
            label = "Follow system",
            checked = state.followSystem,
            onCheckedChange = onFollowSystem,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ActionGlyph("−", onSpeechReduce, Modifier.weight(1f))
            Box(Modifier.weight(3f)) {
                DialogSliderRow(
                    title = "Speed",
                    value = state.speechRate,
                    max = 45,
                    onValueChange = onSpeechRate,
                    enabled = !state.followSystem,
                )
            }
            ActionGlyph("+", onSpeechAdd, Modifier.weight(1f))
            androidx.compose.foundation.text.BasicText(
                state.speechRateLabel,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }

        // 底部入口
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EntryTag("Catalog", onOpenCatalog, Modifier.weight(1f))
            EntryTag("Menu", onOpenMainMenu, Modifier.weight(1f))
            EntryTag("Backstage", onOpenBackstage, Modifier.weight(1f))
            EntryTag("Setting", onOpenSetting, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Glyph(text: String) {
    Box(
        Modifier.size(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun ActionGlyph(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun EntryTag(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

