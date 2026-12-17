package io.legado.app.ui.map.planar.relativity

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.map.globe.relativity.DemoMode
import io.legado.app.ui.map.globe.relativity.RelativityAssets
import io.legado.app.ui.map.globe.relativity.RelativityDataset
import io.legado.app.ui.map.globe.relativity.RelativityDemoController
import io.legado.app.ui.map.globe.relativity.RelativityStageCanvas
import io.legado.app.ui.map.globe.relativity.StageRowView

/**
 * 相对论专题 · 2D 平面挂载面板（地图壳 PLANAR 槽位）。
 *
 * 〔同源口径〕数据集只经 [RelativityAssets] 读 `assets/topics/relativity/` 冻结 JSON，
 * 与 3D 地球仪覆盖层同一份快照：选中星、四段行视图全部由 [RelativityDemoController.rows] 派生，
 * 展示层不另算狭义 / 广义频差，不出现第二套数字。本件只做平面投影挂载与动效节奏。
 *
 * 〔平面口径〕投影强制 [DemoMode.PLANAR]：镜头只平移居中，不施加旋转 / 俯仰；星下点轨迹取
 * subsats 的 unwrapLng（跨 ±180° 不断线），可见圈半径取 footprintCentralAngleRad，随进度扩缩。
 * 四段面板行序 / 取值与 3D 覆盖层一致，避免切换模式时认知跳变。
 *
 * 〔边界〕数据包缺失落空表兜底：画布走既有缺轨迹框，面板出兜底文案，不空白、不崩。
 */
@Composable
fun RelativityPlanarPanel(modifier: Modifier = Modifier) {
    // 数据集装配走包优先 / 内置回落；缺件落 EMPTY，展示层据此兜底。
    val dataset = remember {
        runCatching { RelativityAssets.load() }.getOrNull() ?: RelativityDataset.EMPTY
    }
    // 控制器自持选中星 / 段序 / 暂停态；平面模式只改投影口径，读数与 3D 同源。
    val controller = remember(dataset) {
        RelativityDemoController(dataset).apply { switchMode(DemoMode.PLANAR) }
    }

    // 帧节拍：未暂停推进段内进度；暂停 / 隐藏循环空转不烧帧（与 3D 覆盖层同一节奏口径）。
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
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        BasicText(
            text = "平面 · 星下点轨迹",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
        )

        if (dataset.satellites.isEmpty()) {
            BasicText(
                text = "相对论数据包未就位，平面轨迹暂不可用",
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            return@Column
        }

        // 卫星选择签：六星横向滚动；选中暖金，未选茶褐。与 3D 覆盖层同一选中口径。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            dataset.satellites.forEach { item ->
                PlanarSatChip(
                    name = item.name,
                    selected = item.id == controller.selectedId,
                ) { controller.select(item.id) }
            }
        }

        // 平面示意画布：复用 3D 交付的平面投影（unwrapLng 轨迹 + 可见圈扩缩，只平移不旋转）。
        RelativityStageCanvas(
            controller = controller,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 120.dp),
        )

        // 四段数值面板：行序 / 取值与 3D 覆盖层逐位一致；点亮段暖金，未到段灰褐。
        Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
            rows.forEach { row -> PlanarStageRow(row) }
        }

        // 控制行：上一段 / 暂停·继续 / 下一段；热区 48dp 下限。
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(
                ComponentTokens.spaceMd,
                Alignment.CenterHorizontally,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlanarAction(
                label = "上一段",
                enabled = controller.stage > 1,
            ) { controller.backStage() }
            PlanarAction(
                label = if (controller.paused) "继续" else "暂停",
                enabled = true,
            ) { controller.togglePause() }
            PlanarAction(
                label = "下一段",
                enabled = controller.stage < RelativityDemoController.STAGE_COUNT,
            ) { controller.nextStage() }
        }
    }
}

/** 平面卫星签：选中暖金描边底，未选茶褐；48dp 热区。 */
@Composable
private fun PlanarSatChip(name: String, selected: Boolean, onClick: () -> Unit) {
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
            fontFamily = FontFamily.Serif,
        ),
        modifier = Modifier
            .background(bg)
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .pointerInput(name) { detectTapGestures { onClick() } }
            .semantics { contentDescription = "卫星$name·${if (selected) "选中" else ""}" }
            .padding(horizontal = ComponentTokens.spaceMd),
    )
}

/** 一段面板行：点亮段暖金，未到段灰褐；值与单位只查 JSON，不另算。 */
@Composable
private fun PlanarStageRow(row: StageRowView) {
    val alpha = if (row.lit) 1f else ComponentTokens.disabledAlpha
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
                    fontFamily = FontFamily.Serif,
                ),
            )
            if (row.formula.isNotBlank()) {
                BasicText(
                    text = row.formula,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary.copy(alpha = alpha),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
            }
        }
        BasicText(
            text = "${row.value}",
            style = TextStyle(
                color = if (row.lit) ComponentTokens.brandGold else ComponentTokens.textTertiary,
                fontSize = 16.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.width(ComponentTokens.spaceSm))
        BasicText(
            text = row.unit,
            style = TextStyle(
                color = ComponentTokens.textTertiary.copy(alpha = alpha),
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}

/** 平面控制按钮：禁用态压 30% 透明度；48dp 热区，朱砂 / 暖金按主次。 */
@Composable
private fun PlanarAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    val color = if (enabled) ComponentTokens.textAccent else ComponentTokens.textTertiary
    BasicText(
        text = label,
        style = TextStyle(color = color, fontSize = 14.sp, fontFamily = FontFamily.Serif),
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .pointerInput(label) { detectTapGestures { if (enabled) onClick() } }
            .semantics { contentDescription = label }
            .padding(horizontal = ComponentTokens.spaceLg, vertical = 6.dp),
    )
}
