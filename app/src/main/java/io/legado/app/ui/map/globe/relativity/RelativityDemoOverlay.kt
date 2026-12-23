package io.legado.app.ui.map.globe.relativity

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams

/**
 * 相对论四段序列演示覆盖层（3D 地球仪 / 2D 平面同层复用）。
 *
 * 〔绑定口径〕覆盖层与镜头模式只持有同一个 [RelativityDemoController]：球面 / 平面两处
 * 取同一份段序、选中星与面板行；切换模式不换数、不重算。读数全部来自 JSON 装配快照，
 * 展示层不做频差复算。
 *
 * 〔动效口径〕入场 / 点亮走 [ComponentTokens.bubbleSpring] 弹簧；色只取暖金 / 朱砂两色，
 * 底与文字走既有 token；不使用线性渐变。所有可点控件热区 ≥ [ComponentSystemParams.MIN_TOUCH_TARGET_DP]。
 */
@Composable
fun RelativityDemoOverlay(
    controller: RelativityDemoController,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 帧节拍：未暂停时推进段内进度；隐藏 / 暂停循环空转不烧帧。
    LaunchedEffect(controller.open, controller.paused, controller.stage) {
        var lastNanos = 0L
        while (controller.open) {
            withFrameNanos { now ->
                val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1_000_000_000f)
                lastNanos = now
                controller.tick(dt.coerceIn(0f, 0.1f))
            }
            if (controller.paused) lastNanos = 0L
        }
    }

    val rows = controller.rows()
    val sat = controller.satellite

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 顶栏：标题 + 镜头模式切换 + 关闭。
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = "时空观象 · 相对论卫星",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeChip("球面", controller.mode == DemoMode.GLOBE) {
                        controller.switchMode(DemoMode.GLOBE)
                    }
                    ModeChip("平面", controller.mode == DemoMode.PLANAR) {
                        controller.switchMode(DemoMode.PLANAR)
                    }
                    CloseButton(onDismiss)
                }
            }

            // 卫星选择行：六星横向滚动；选中暖金，未选茶褐。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                controller.dataset.satellites.forEach { item ->
                    SatelliteChip(
                        name = item.name,
                        selected = item.id == controller.selectedId,
                    ) { controller.select(item.id) }
                }
            }

            // 示意画布：3D / 2D 同一控制器。
            RelativityStageCanvas(
                controller = controller,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.34f),
            )

            // 段3 广义段：引力红移 / 蓝移示意光谱（口径 derivation 第三段）。
            val currentRow = controller.currentRow()
            if (controller.stage == 3) {
                RedshiftSpectrum(row = currentRow)
            }

            // 四段数值面板：逐段点亮；数值只查 JSON。
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { row -> StageRow(row) }
            }

            // 控制行：上一段 / 暂停·继续 / 下一段，热区 48dp 下限。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlButton("上一段", enabled = controller.stage > 1) { controller.backStage() }
                ControlButton(if (controller.paused) "继续" else "暂停", enabled = true) {
                    controller.togglePause()
                }
                ControlButton("下一段", enabled = controller.stage < RelativityDemoController.STAGE_COUNT) {
                    controller.nextStage()
                }
            }

            // 晶振漂移隔离块：与相对论数值分列，不混进相对论读数。
            DriftSeparationNote(controller.dataset.separation)

            if (sat == null) {
                BasicText(
                    text = "相对论数据包未就位，仅显示段口径",
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = 14.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

// ─────────────────────────── 子组件 ───────────────────────────

/** 镜头模式签：选中暖金下划线，未选茶褐；48dp 热区。 */
@Composable
private fun ModeChip(label: String, active: Boolean, onClick: () -> Unit) {
    BasicText(
        text = label,
        style = TextStyle(
            color = if (active) ComponentTokens.brandGold else ComponentTokens.textSecondary,
            fontSize = 14.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .pointerInput(label) { detectTapGestures { onClick() } }
            .semantics { contentDescription = "镜头模式$label·${if (active) "当前" else ""}" }
            .padding(horizontal = 10.dp),
    )
}

/** 卫星选择签：选中暖金描边底，未选茶褐；48dp 热区。 */
@Composable
private fun SatelliteChip(name: String, selected: Boolean, onClick: () -> Unit) {
    val bg = if (selected) {
        ComponentTokens.brandGold.copy(alpha = 0.12f)
    } else {
        ComponentTokens.bgSurface.copy(alpha = 0.6f)
    }
    BasicText(
        text = name,
        style = TextStyle(
            color = if (selected) ComponentTokens.brandGold else ComponentTokens.textSecondary,
            fontSize = 14.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .background(bg)
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .pointerInput(name) { detectTapGestures { onClick() } }
            .semantics { contentDescription = "卫星$name·${if (selected) "选中" else ""}" }
            .padding(horizontal = 12.dp),
    )
}

/** 关闭按钮：朱砂描边字，48dp 热区。 */
@Composable
private fun CloseButton(onDismiss: () -> Unit) {
    BasicText(
        text = "关闭",
        style = TextStyle(
            color = ComponentTokens.textAccent,
            fontSize = 14.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
            .semantics { contentDescription = "关闭相对论演示" }
            .padding(horizontal = 8.dp),
    )
}

/** 一段面板行：点亮段暖金，未到段灰褐；值与单位来自 JSON，不另算。 */
@Composable
private fun StageRow(row: StageRowView) {
    val alpha by animateFloatAsState(
        targetValue = if (row.lit) 1f else ComponentTokens.disabledAlpha,
        animationSpec = ComponentTokens.bubbleSpring(),
        label = "stage-row-alpha",
    )
    val valueColor = if (row.lit) ComponentTokens.brandGold else ComponentTokens.textTertiary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = "${row.symbol} · ${row.title}",
                style = TextStyle(
                    color = ComponentTokens.textSecondary.copy(alpha = alpha),
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            if (row.formula.isNotBlank()) {
                BasicText(
                    text = row.formula,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary.copy(alpha = alpha),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            // 段4 附加口径：偏心项 + 文献对照（仅 derivation 段4 带值）。
            if (row.index == RelativityDemoController.STAGE_COUNT) {
                ExtraLine("偏心周期项", "${row.eccTermUsPerDay} ${row.unit}", alpha)
                row.literatureReference?.let { ref ->
                    ExtraLine("文献参考", "$ref ${row.unit}", alpha)
                }
                row.literatureDiff?.let { diff ->
                    ExtraLine("与文献差", "$diff ${row.unit}", alpha)
                }
            }
        }
        BasicText(
            text = "${row.value}",
            style = TextStyle(
                color = valueColor,
                fontSize = 16.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = row.unit,
            style = TextStyle(
                color = ComponentTokens.textTertiary.copy(alpha = alpha),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

@Composable
private fun ExtraLine(label: String, value: String, alpha: Float) {
    BasicText(
        text = "$label：$value",
        style = TextStyle(
            color = ComponentTokens.textTertiary.copy(alpha = alpha),
            fontSize = 12.sp,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}

/** 控制按钮：禁用态压 30% 透明度；48dp 热区，朱砂 / 暖金按主次。 */
@Composable
private fun ControlButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) ComponentTokens.textAccent else ComponentTokens.textTertiary
    BasicText(
        text = label,
        style = TextStyle(color = color, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .pointerInput(label) { detectTapGestures { if (enabled) onClick() } }
            .semantics { contentDescription = label }
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/**
 * 段3 引力红移 / 蓝移示意光谱：静止谱线（暖金）与高势处观测谱线（朱砂）对照，
 * 谱线向蓝端（频率偏高方向）偏移；数值口径取 derivation 第三段，前端不换算波长。
 */
@Composable
private fun RedshiftSpectrum(row: StageRowView) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        BasicText(
            text = "引力频移示意 · 高势处谱线蓝移（频率偏高）",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        androidx.compose.foundation.Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 36.dp),
        ) {
            val bands = 7
            val bandW = size.width / bands
            // 七段纯色块（无渐变）：红端 → 蓝端低饱和分段。
            for (i in 0 until bands) {
                val t = i.toFloat() / (bands - 1)
                val bandColor = ComponentTokens.bgSurface.copy(alpha = 0.55f + 0.35f * t)
                drawRect(bandColor, topLeft = androidx.compose.ui.geometry.Offset(i * bandW, 0f),
                    size = androidx.compose.ui.geometry.Size(bandW, size.height))
            }
            // 静止谱线（暖金）与蓝移后谱线（朱砂）：朱砂线整体向蓝端右移。
            repeat(3) { k ->
                val x = size.width * (0.25f + k * 0.22f)
                drawLine(ComponentTokens.brandGold, Offset(x, 4f), Offset(x, size.height - 4f), 2f)
                val shifted = x + size.width * 0.05f
                drawLine(ComponentTokens.textAccent, Offset(shifted, 4f),
                    Offset(shifted, size.height - 4f), 2f)
            }
        }
        BasicText(
            text = "广义分量 ${row.value} ${row.unit}（${row.explain}）",
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/**
 * 晶振漂移隔离说明：手机晶振 ppm 级漂移与相对论效应分列记账，
 * 不进相对论数值、也不抵补相对论残差（口径 observer_runtime.clock_separation）。
 */
@Composable
private fun DriftSeparationNote(separation: RelativitySeparation) {
    val ppm = separation.driftPpm
    val driftSec = separation.driftSecondsPerDay
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgSurface.copy(alpha = 0.5f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = "手机晶振漂移（独立陈列 · 不计入相对论数值）",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        if (ppm != null || driftSec != null) {
            BasicText(
                text = "典型 ${ppm ?: 0.0} ppm ≈ ${driftSec ?: 0.0} 秒/日（本地硬件器件误差）",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        separation.phoneDriftNote?.takeIf { it.isNotBlank() }?.let {
            BasicText(
                text = it,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
        separation.rule?.takeIf { it.isNotBlank() }?.let {
            BasicText(
                text = it,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}
