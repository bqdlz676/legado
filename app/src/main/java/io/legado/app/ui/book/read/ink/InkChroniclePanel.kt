package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 纪年体系面板：干支年 / 节气段 / 当值宿三槽位。与既有「在册名物」索引条上下共存，
 * 各占一行，互不占用槽位；槽位缺失落「待定 / 待考」次级文案，三槽全缺出一条兜底行，不留空白。
 */
@Composable
internal fun ChronicleYearPanel(profile: ChronicleYearProfile, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(InkTokens.BG_SURFACE, RoundedCornerShape(12.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "纪年体系",
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = ComponentTokens.fontSize13,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )

        GanzhiRow(profile.ganzhi)
        TermRow(profile.term)
        MansionRow(profile.mansion)
        MonthJianRow(profile.monthJian)
        LeapRow(profile.leap)

        if (profile.missingSlots.size == 5) {
            BasicText(
                text = "纪年体系待载",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize12,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
    }
}

@Composable
private fun GanzhiRow(slot: ChronicleGanzhiSlot) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SlotLabel("干支年")
        val value = when {
            slot.reason != null -> "待定"
            slot.zodiac != null -> "${slot.ganzhi}（${slot.zodiac}）"
            else -> slot.ganzhi
        }
        SlotValue(
            text = value,
            accent = slot.reason == null,
            secondary = slot.eraText,
        )
    }
}

@Composable
private fun TermRow(slot: ChronicleTermSlot) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SlotLabel("节气段")
        val value = if (slot.reason != null) "待定" else slot.termName
        SlotValue(
            text = value,
            accent = slot.reason == null,
            secondary = slot.rangeText.ifBlank { null },
        )
    }
}

@Composable
private fun MansionRow(slot: ChronicleMansionSlot) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SlotLabel("当值星宿")
        val value = when {
            slot.reason != null -> "待考"
            slot.group != null -> "${slot.name} · ${slot.group}"
            else -> slot.name ?: "待考"
        }
        SlotValue(
            text = value,
            accent = slot.reason == null,
            secondary = slot.note,
        )
    }
}

@Composable
private fun MonthJianRow(slot: ChronicleSlot) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SlotLabel(slot.label)
        SlotValue(
            text = if (slot.reason != null) "待定" else slot.text,
            accent = slot.reason == null,
            secondary = slot.note ?: slot.reason,
        )
    }
}

@Composable
private fun LeapRow(slot: ChronicleSlot) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        SlotLabel(slot.label)
        SlotValue(
            text = slot.text,
            accent = slot.reason == null,
            secondary = slot.reason,
        )
    }
}

@Composable
private fun SlotLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = ComponentTokens.fontSize12,
            color = InkTokens.TEXT_SECONDARY,
        ),
    )
}

@Composable
private fun SlotValue(text: String, accent: Boolean, secondary: String?) {
    Column(horizontalAlignment = Alignment.End) {
        BasicText(
            text = text,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontWeight = if (accent) FontWeight.Medium else FontWeight.Normal,
                fontSize = ComponentTokens.fontSize14,
                color = if (accent) InkTokens.TEXT_PRIMARY else InkTokens.TEXT_TERTIARY,
            ),
        )
        if (!secondary.isNullOrBlank()) {
            BasicText(
                text = secondary,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize11,
                    color = InkTokens.TEXT_TERTIARY,
                ),
            )
        }
    }
}
