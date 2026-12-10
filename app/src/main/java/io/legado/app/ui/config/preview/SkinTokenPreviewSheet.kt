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
import io.legado.app.core.host.skintoken.TokenKind
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.config.settings.BasicText

/**
 * 主题令牌解析查看面板（core `skintoken` / `skinblend` / `skincontrast` / `skinmigrate`）。
 *
 * 面板内状态全部由对应桥接委托 core Host 产出；本文件只做样例选取与结果上屏，不就地复制
 * 令牌回退、混算钳制、对比比裁决或旧键映射规则。面板不接既有主题 / 阅读器配色链路。
 */
@Composable
fun SkinTokenPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "主题令牌解析") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = ComponentTokens.spaceMd)
                .verticalScroll(rememberScrollState()),
        ) {
            TokenSection()
            Spacer(Modifier.height(ComponentTokens.spaceXl))
            BlendSection()
            Spacer(Modifier.height(ComponentTokens.spaceXl))
            ContrastSection()
            Spacer(Modifier.height(ComponentTokens.spaceXl))
            MigrateSection()
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            BasicText(
                "app 既有主题 / 阅读器配色按偏好键落盘；core 按纸 / 墨 / 金 / 朱语义令牌收口解析。本面板只做规则对照查看，不改写既有主题系统。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
            )
        }
    }
}

/** 原色令牌：纸 / 墨 / 金 / 朱四组令牌解析落地色与来源。 */
@Composable
private fun TokenSection() {
    val bridge = remember { SkinTokenPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    SectionHeader("原色令牌 · 四组令牌解析")
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("载入笺纸样例", modifier = Modifier.weight(1f)) {
            bridge.resolveAll(
                mapOf(
                    TokenKind.PAPER to SAMPLE_PAPER,
                    TokenKind.INK to SAMPLE_INK,
                    TokenKind.GOLD to SAMPLE_GOLD,
                    TokenKind.VERMILION to SAMPLE_VERMILION,
                ),
            )
            view = bridge.snapshot()
        }
        InkButton("载入退墨样例", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.resolveAll(
                mapOf(
                    TokenKind.PAPER to null,
                    TokenKind.INK to SAMPLE_INK,
                    TokenKind.GOLD to SAMPLE_GOLD,
                    TokenKind.VERMILION to ILLEGAL_COLOR,
                ),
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
    when {
        view.stage.name == "Empty" -> InkEmptyState(message = "尚未解析令牌", compact = true)
        view.rows.isEmpty() -> InkEmptyState(message = "暂无令牌解析结果", compact = true)
        else -> view.rows.forEach { row ->
            PreviewRow(
                row.kind,
                "#${row.colorHex} · ${row.source}" + if (row.fallback) " · 已回退默认" else "",
            )
        }
    }
    PreviewRow("令牌态", view.stage.toString())
    view.reason?.let { PreviewRow("原因", it, accent = true) }
}

/** 混合：两色按权重线性混算。 */
@Composable
private fun BlendSection() {
    val bridge = remember { SkinBlendPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    SectionHeader("混合 · 两色权重混算")
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("纸 × 墨 0.5", modifier = Modifier.weight(1f)) {
            bridge.mix(SAMPLE_PAPER, SAMPLE_INK, 0.5f)
            view = bridge.snapshot()
        }
        InkButton("权重越界 1.5", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.mix(SAMPLE_PAPER, SAMPLE_INK, 1.5f)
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
    val packed = view.packed
    if (packed == null) {
        InkEmptyState(message = "尚未混算", compact = true)
    } else {
        PreviewRow(
            "混算结果",
            "#%06X · R${view.red} G${view.green} B${view.blue} · 权重 ${view.weight}".format(packed),
        )
        PreviewRow("处置标记", view.mark.toString())
    }
    PreviewRow("混算态", view.stage.toString())
    view.reason?.let { PreviewRow("原因", it, accent = true) }
}

/** 对比：前景 / 背景 WCAG 对比比与方向建议。 */
@Composable
private fun ContrastSection() {
    val bridge = remember { SkinContrastPreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    SectionHeader("对比 · 可读性裁决")
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("墨于纸底", modifier = Modifier.weight(1f)) {
            bridge.evaluate(SAMPLE_INK, SAMPLE_PAPER, 4.5f)
            view = bridge.snapshot()
        }
        InkButton("朱于纸底", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge.evaluate(SAMPLE_VERMILION, SAMPLE_PAPER, 4.5f)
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
        InkEmptyState(message = "尚未评估对比", compact = true)
    } else {
        PreviewRow(
            "对比比",
            "%.2f · %s · 建议 ${view.suggestion}".format(view.ratio, if (view.passes) "达标" else "未达标"),
        )
        PreviewRow("亮度", "前景 %.3f / 背景 %.3f".format(view.fgLuminance, view.bgLuminance))
    }
    PreviewRow("评估态", view.stage.toString())
    view.reason?.let { PreviewRow("原因", it, accent = true) }
}

/** 降级：旧版扁平色表迁移，未知 / 冲突键落待确认。 */
@Composable
private fun MigrateSection() {
    val bridge = remember { SkinMigratePreviewBridge() }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    SectionHeader("降级 · 旧表迁移兼容")
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
        InkButton("导入旧色表", modifier = Modifier.weight(1f)) {
            bridge.importLegacy(
                mapOf(
                    "paper" to SAMPLE_PAPER,
                    "纸" to 0xEEE5D0,
                    "ink" to SAMPLE_INK,
                    "seal" to SAMPLE_VERMILION,
                ),
            )
            view = bridge.snapshot()
        }
        InkButton("确认首条待办", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            view.pending.firstOrNull()?.let { bridge.confirm(it.key) }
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
    PreviewRow("已迁入", "${view.migrated} 项")
    if (view.pending.isEmpty()) {
        InkEmptyState(message = "暂无待确认项", compact = true)
    } else {
        view.pending.forEach { item ->
            PreviewRow(item.key, "#%06X · ${item.reason}".format(item.legacyColor))
        }
    }
    PreviewRow("迁移态", view.stage.toString())
    view.reason?.let { PreviewRow("原因", it, accent = true) }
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

private const val SAMPLE_PAPER = 0xF5EFE0
private const val SAMPLE_INK = 0x2B2620
private const val SAMPLE_GOLD = 0xC9A24B
private const val SAMPLE_VERMILION = 0xB03A2E

/** 打包越界色值：超过 0xFFFFFF，core 拒收后回退默认色。 */
private const val ILLEGAL_COLOR = 0x1FFFFFF
