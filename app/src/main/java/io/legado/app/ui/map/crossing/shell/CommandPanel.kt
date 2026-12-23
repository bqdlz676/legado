package io.legado.app.ui.map.crossing.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.crossing.engine.ScoutIntel

/**
 * 军令面板覆盖层（纯展示子组件：不持有引擎状态、不回写控制器）。
 *
 * 三条链路（火攻 / 外交 / 侦察）的裁决与快照刷新全部经回调上抛给壳层；本层只保留面板内回执文案
 * 与选中级联态，不写进控制器。空候选走可读兜底句，不留白屏。
 *
 * 样式口径对齐 [CampaignPickerOverlay] / [BriefOverlay]：bgPage 0.96 底、标题走
 * [InkFonts.composeTitleFamily]，正文走 [InkFonts.composeFamily]，按钮复用同包 [ShellButton]。
 */
@Composable
internal fun CommandPanelOverlay(
    fireTargets: List<FireTargetView>,
    diplomacyOptions: List<DiplomacyOptionView>,
    scoutCorps: List<ScoutCorpsView>,
    probeTargets: List<ProbeTargetView>,
    onFire: (String) -> String,
    onDiplomacy: (String, Boolean) -> String,
    scoutCostFor: (String, Int) -> String,
    probeFor: (String, String) -> String,
    visionFor: (String) -> String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 面板内回执文案：只留在本覆盖层 remember 状态，不进控制器、不进 history。
    var fireReceipt by remember { mutableStateOf<String?>(null) }
    var diplomacyReceipt by remember { mutableStateOf<String?>(null) }
    // 侦察选中级联态：执行军 / 强度档；候选刷新后失效选中项回落首项。
    var selectedScoutId by remember { mutableStateOf<String?>(null) }
    var selectedIntensity by remember { mutableStateOf(1) }

    val scoutId = selectedScoutId
        ?.takeIf { id -> scoutCorps.any { it.id == id } }
        ?: scoutCorps.firstOrNull()?.id

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(CrossingTokens.bgPage).copy(alpha = 0.96f))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "军令",
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            ShellButton("返回", enabled = true, onClick = onClose)
        }

        // ── 火攻链路 ────────────────────────────────────────────
        CommandSectionLabel("火攻")
        if (fireTargets.isEmpty()) {
            CommandBodyText("当前无已探明的火攻目标")
        } else {
            fireTargets.forEach { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "${target.name}（${target.sideName}）",
                        style = TextStyle(
                            color = Color(CrossingTokens.textPrimary),
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Spacer(Modifier.weight(1f))
                    ShellButton("火攻", enabled = true) {
                        fireReceipt = onFire(target.id)
                    }
                }
            }
        }
        fireReceipt?.let { CommandBodyText(it) }

        // ── 外交链路 ────────────────────────────────────────────
        CommandSectionLabel("外交")
        if (diplomacyOptions.isEmpty()) {
            CommandBodyText("当前无其他阵营")
        } else {
            diplomacyOptions.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "${option.sideName}（${if (option.allied) "盟约" else "未结盟"}）",
                        style = TextStyle(
                            color = Color(CrossingTokens.textPrimary),
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Spacer(Modifier.weight(1f))
                    ShellButton(
                        text = if (option.allied) "背盟" else "缔盟",
                        enabled = true,
                    ) {
                        diplomacyReceipt = onDiplomacy(option.sideId, option.allied)
                    }
                }
            }
        }
        diplomacyReceipt?.let { CommandBodyText(it) }

        // ── 侦察链路（只读探测与代价预览，不回写疲劳 / 暴露姿态）──
        CommandSectionLabel("侦察")
        if (scoutCorps.isEmpty() || probeTargets.isEmpty()) {
            CommandBodyText("当前无可执行侦察的己方军或目标军")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                scoutCorps.forEach { scout ->
                    ShellButton(
                        text = scout.name,
                        enabled = scoutId == scout.id,
                    ) {
                        selectedScoutId = scout.id
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..ScoutIntel.MAX_SCOUT_INTENSITY).forEach { level ->
                    ShellButton(
                        text = "强度 $level",
                        enabled = selectedIntensity == level,
                    ) {
                        selectedIntensity = level
                    }
                }
            }
            scoutId?.let { sid ->
                CommandBodyText(scoutCostFor(sid, selectedIntensity))
                CommandBodyText(visionFor(sid))
            }
            probeTargets.forEach { target ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "${target.name}（${target.sideName}）",
                        style = TextStyle(
                            color = Color(CrossingTokens.textPrimary),
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Spacer(Modifier.width(10.dp))
                    val probeLine = if (scoutId != null) {
                        probeFor(scoutId, target.id)
                    } else {
                        "侦察军未选定"
                    }
                    CommandBodyText(probeLine)
                }
            }
        }
    }
}

/** 小节标题：口径对齐选仗目录覆盖层标题字号与字族。 */
@Composable
private fun CommandSectionLabel(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color(CrossingTokens.textPrimary),
            fontSize = 14.sp,
            fontFamily = InkFonts.composeTitleFamily,
        ),
    )
}

/** 正文 / 回执短句：次级色、小字号，供回执与兜底句统一复用。 */
@Composable
private fun CommandBodyText(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = Color(CrossingTokens.textSecondary),
            fontSize = 12.sp,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}
