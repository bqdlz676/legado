package io.legado.app.ui2.reader.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui2.reader.ReaderSkinPrefs
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.settingspage.view.SkinPickerRow

/**
 * 新皮设置浮层（第三片 P0-4）。
 *
 * 覆盖项：字号、行距、左右边距、主题（三套内置皮肤）、翻页方式（覆盖 / 滑动）。
 *
 * 持久化口径：
 * - 字号 / 行距 / 边距 / 翻页方式写入老皮现成的 [ReadBookConfig] 并走其 `save()` 落盘；
 * - 主题皮肤 id 存既有默认 sp（键见 [ReaderSkinPrefs]），不新建 sp 文件；
 * - 写入后经桥接版本号 / 皮肤状态通知宿主壳重算分页与重绘，退出重进据老配置复原。
 *
 * 本浮层不承接字体选择、段距、颜色自定义等老皮对话框项；后续片再补。
 */
@Composable
fun ReaderSettingsOverlay(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current

    var fontSize by remember { mutableStateOf(ReadBookConfig.textSize) }
    var lineExtra by remember { mutableStateOf(ReadBookConfig.lineSpacingExtra) }
    var margin by remember { mutableStateOf(ReadBookConfig.paddingLeft) }
    var skinId by remember { mutableStateOf(ReaderSkinPrefs.readActiveSkin().id.value) }
    var pageAnim by remember { mutableStateOf(ReadBookConfig.pageAnim) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(spec.palette.scrim))
            .clickable(onClick = onClose),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(spec.palette.paperBase))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "设置",
                    style = TextStyle(
                        color = Color(spec.palette.textPrimary),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    text = "关闭",
                    style = TextStyle(color = Color(spec.palette.textSecondary)),
                    modifier = Modifier.clickable(onClick = onClose),
                )
            }

            StepperRow(
                title = "字号",
                valueText = "${fontSize} sp",
                onDecrease = {
                    ReaderSkinPrefs.applyFontSize(fontSize - 1)
                    fontSize = ReadBookConfig.textSize
                },
                onIncrease = {
                    ReaderSkinPrefs.applyFontSize(fontSize + 1)
                    fontSize = ReadBookConfig.textSize
                },
            )

            StepperRow(
                title = "行距",
                valueText = String.format("%.1f 倍", lineExtra / 10f),
                onDecrease = {
                    ReaderSkinPrefs.applyLineSpacing(lineExtra - 2)
                    lineExtra = ReadBookConfig.lineSpacingExtra
                },
                onIncrease = {
                    ReaderSkinPrefs.applyLineSpacing(lineExtra + 2)
                    lineExtra = ReadBookConfig.lineSpacingExtra
                },
            )

            StepperRow(
                title = "边距",
                valueText = "${margin} dp",
                onDecrease = {
                    ReaderSkinPrefs.applyMargin(margin - 4)
                    margin = ReadBookConfig.paddingLeft
                },
                onIncrease = {
                    ReaderSkinPrefs.applyMargin(margin + 4)
                    margin = ReadBookConfig.paddingLeft
                },
            )

            BasicText(
                text = "主题",
                style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
            )
            SkinPickerRow(
                currentSkinId = skinId,
                onPick = { id ->
                    ReaderSkinPrefs.applySkin(id)
                    skinId = id
                },
            )

            BasicText(
                text = "翻页方式",
                style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AnimChip(
                    label = "覆盖",
                    selected = pageAnim == 0,
                    onClick = {
                        ReaderSkinPrefs.applyPageAnim(0)
                        pageAnim = ReadBookConfig.pageAnim
                    },
                )
                AnimChip(
                    label = "滑动",
                    selected = pageAnim == 1,
                    onClick = {
                        ReaderSkinPrefs.applyPageAnim(1)
                        pageAnim = ReadBookConfig.pageAnim
                    },
                )
            }
        }
    }
}

/** 数值步进行：标题在左，减 / 加键与当前值在右。 */
@Composable
private fun StepperRow(
    title: String,
    valueText: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val spec = LocalSkin.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = title,
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
            modifier = Modifier.weight(1f),
        )
        StepperButton(label = "−", onClick = onDecrease)
        BasicText(
            text = valueText,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 14.sp),
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        StepperButton(label = "+", onClick = onIncrease)
    }
}

/** 步进单键：描金边小方块，按压不改状态。 */
@Composable
private fun StepperButton(label: String, onClick: () -> Unit) {
    val spec = LocalSkin.current
    Box(
        modifier = Modifier
            .size(30.dp)
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
        )
    }
}

/** 翻页方式选项块：选中描金边，未选中纸面底。 */
@Composable
private fun AnimChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val spec = LocalSkin.current
    Box(
        modifier = Modifier
            .background(
                Color(if (selected) spec.palette.paperRaised else spec.palette.paperSunken),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(if (selected) spec.palette.gold1 else spec.palette.textSecondary),
                fontSize = 14.sp,
            ),
        )
    }
}
