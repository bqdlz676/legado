package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.skeletonspec.SpecPageKind
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.config.settings.BasicText

/**
 * 色阶与骨架规格对照面板（core `themepal` / `skeletonspec`）。
 *
 * 面板内状态全部由对应桥接委托 core Host 产出；本文件只做样例选取与结果上屏，不就地复制
 * 缺项派生、固定块列表、圆角与窄屏裁剪规则。面板不接既有主题配色与骨架屏渲染链路。
 */
@Composable
fun PaletteSkeletonPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "色阶 / 骨架规格对照") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = ComponentTokens.spaceMd)
                .verticalScroll(rememberScrollState()),
        ) {
            PaletteSection()
            Spacer(Modifier.height(ComponentTokens.spaceXl))
            SkeletonSection()
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            BasicText(
                "core 色位按基色派生补足缺项；骨架块高 / 间距 / 圆角按页面类型固定装配。本面板只做规格对照查看，不改写既有渲染链路。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

/** 色阶：五色位直给 / 派生对照。 */
@Composable
private fun PaletteSection() {
    val bridge = remember { ThemePalPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    SectionHeader("色阶 · 五色位派生")
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("五席全给", modifier = Modifier.weight(1f)) {
            bridge.palette(
                base = BASE_COLOR,
                paper = SAMPLE_PAPER,
                ink = SAMPLE_INK,
                gold = SAMPLE_GOLD,
                vermilion = SAMPLE_VERMILION,
                edge = SAMPLE_EDGE,
            )
            view = bridge.snapshot()
        }
        InkButton("缺项派生", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.palette(
                base = BASE_COLOR,
                paper = MISSING,
                ink = MISSING,
                gold = MISSING,
                vermilion = MISSING,
                edge = MISSING,
            )
            view = bridge.snapshot()
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            view = bridge.reset()
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    if (view.stage.name == "Empty") {
        InkEmptyState(message = "尚未配色", compact = true)
    } else {
        PreviewRow("纸", view.paper?.let { "#%06X".format(it) } ?: "—")
        PreviewRow("墨", view.ink?.let { "#%06X".format(it) } ?: "—")
        PreviewRow("金", view.gold?.let { "#%06X".format(it) } ?: "—")
        PreviewRow("朱", view.vermilion?.let { "#%06X".format(it) } ?: "—")
        PreviewRow("边线", view.edge?.let { "#%06X".format(it) } ?: "—")
        PreviewRow("色位", "直给 ${view.supplied} · 派生 ${view.derived}")
    }
    PreviewRow("配色态", view.stage.toString())
    view.reason?.let { PreviewRow("原因", it, accent = true) }
}

/** 骨架：页面类型固定块列表、圆角与窄屏裁剪。 */
@Composable
private fun SkeletonSection() {
    val bridge = remember { SkeletonSpecPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    SectionHeader("骨架 · 块高 / 间距 / 圆角规格")
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("详情页", modifier = Modifier.weight(1f)) {
            bridge.configure(SpecPageKind.Detail)
            view = bridge.snapshot()
        }
        InkButton("书架页", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.configure(SpecPageKind.Shelf)
            view = bridge.snapshot()
        }
        InkButton("搜索页", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.configure(SpecPageKind.Search)
            view = bridge.snapshot()
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("窄屏 240dp", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.narrow(240)
            view = bridge.snapshot()
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            view = bridge.reset()
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    if (view.stage.name == "Empty") {
        InkEmptyState(message = "尚未装配骨架规格", compact = true)
    } else {
        PreviewRow(
            "规格",
            "类型 ${view.kindCode.ifBlank { "—" }} · 块数 ${view.blockCount} · 圆角 ${view.cornerRadius}dp" +
                if (view.dropped > 0) " · 裁掉 ${view.dropped} 块" else "",
        )
        view.blocks.forEach { block ->
            PreviewRow(
                "块 ${block.x},${block.y}",
                "${block.w}×${block.h} · 圆角 ${block.radius}",
            )
        }
    }
    PreviewRow("装配态", view.stage.toString())
    view.reasonCode?.let { PreviewRow("原因码", it, accent = true) }
}

@Composable
private fun SectionHeader(title: String) {
    BasicText(
        title,
        TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp, fontFamily = FontFamily.Serif),
    )
    Spacer(Modifier.height(6.dp))
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

private const val BASE_COLOR = 0x8A6D3B
private const val SAMPLE_PAPER = 0xF5EFE0
private const val SAMPLE_INK = 0x2B2620
private const val SAMPLE_GOLD = 0xC9A24B
private const val SAMPLE_VERMILION = 0xB03A2E
private const val SAMPLE_EDGE = 0x9A8F7A

/** 缺项哨兵：与 core `themepal` 包内 MISSING 口径一致，-1 表示待派生。 */
private const val MISSING = -1
