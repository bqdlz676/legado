package io.legado.app.ui2.datapage

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.pack.PackProgress
import io.legado.app.core.pack.PackState
import io.legado.app.core.pack.PackTier
import io.legado.app.help.data.PackRow
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass
import io.legado.app.ui2.skin.modifier.inkStroke

/**
 * 单个数据包行：标题 / 档位 / 体积 / 状态 / 进度条 + 下载·撤选·卸载·本地导入操作。
 *
 * 状态口径：已装优先于进度；进度快照按 [PackProgress.packId] 对齐本包，其余档位按
 * 「已选待下载 / 未装」渲染。缺数据包（[PackRow.missing]）挂朱砂标记，并在副文案说明
 * 对应功能需先装此包。颜色全部取自 `LocalSkin.current.palette`，不硬编码。
 */
@Composable
fun DataPackCard(
    row: PackRow,
    progress: PackProgress?,
    onToggleChosen: () -> Unit,
    onUninstall: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val status = remember(row, progress) { resolveStatus(row, progress) }

    Column(
        modifier
            .frostedGlass(cornerRadius = 16.dp)
            .inkStroke()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 标题行：主标题 + 缺数据标记，右侧不留空槽。
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BasicText(
                text = row.title,
                modifier = Modifier.weight(1f),
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 15.sp * spec.type.scale,
                    fontWeight = FontWeight(spec.type.displayWeight),
                ),
            )
            if (row.missing) MissingBadge()
        }

        // 档位 · 体积：体积走人类可读口径（B / KB / MB / GB），取不到给「—」。
        BasicText(
            text = "${tierLabel(row.tier)} · ${humanReadableBytes(row.bytes)}",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )

        if (row.missing) {
            BasicText(
                text = "对应功能需要先安装此数据包",
                style = TextStyle(color = Color(spec.palette.warn), fontSize = 12.sp),
            )
        }

        StatusRow(status)

        // 操作区：已装给卸载 + 本地导入；未装给 下载 / 撤选 + 本地导入。
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                row.installed -> {
                    ActionButton("卸载", danger = true, onClick = onUninstall)
                    ActionButton("本地导入", onClick = onImport)
                }
                row.chosen -> {
                    ActionButton("撤选", onClick = onToggleChosen)
                    ActionButton("本地导入", onClick = onImport)
                }
                else -> {
                    ActionButton("下载", emphasized = true, onClick = onToggleChosen)
                    ActionButton("本地导入", onClick = onImport)
                }
            }
        }
    }
}

/** 状态行：状态文案 + 可选进度条；进度条底色凹陷纸面，已走段取强调色。 */
@Composable
private fun StatusRow(status: StatusLabel) {
    val spec = LocalSkin.current
    val color = statusColor(status.kind)
    BasicText(
        text = status.label,
        style = TextStyle(color = Color(color), fontSize = 13.sp),
    )
    status.fraction?.let { fraction ->
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .background(Color(spec.palette.paperSunken), RoundedCornerShape(3.dp)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(6.dp)
                    .background(Color(spec.palette.accent), RoundedCornerShape(3.dp)),
            )
        }
    }
}

/** 缺数据标记：朱砂淡底 + 朱砂字，与正文层级拉开但不抢主标题。 */
@Composable
private fun MissingBadge() {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.warn).copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = "缺数据",
            style = TextStyle(color = Color(spec.palette.warn), fontSize = 12.sp),
        )
    }
}

/** 通用描金按钮：强调底 / 凹陷底 / 朱砂底三档，文字随底色翻转。 */
@Composable
private fun ActionButton(
    label: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
    danger: Boolean = false,
) {
    val spec = LocalSkin.current
    val background = when {
        danger -> Color(spec.palette.warn)
        emphasized -> Color(spec.palette.accent)
        else -> Color(spec.palette.paperSunken)
    }
    val foreground = when {
        danger -> Color(spec.palette.paperBase)
        emphasized -> Color(spec.palette.textPrimary)
        else -> Color(spec.palette.textSecondary)
    }
    Box(
        Modifier
            .background(background, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = TextStyle(color = foreground, fontSize = 13.sp))
    }
}

/** 状态归类：颜色映射在渲染层做，状态文案与进度比例保持纯计算。 */
private enum class StatusKind { Installed, Active, Verifying, Failed, Cancelled, Chosen, Idle }

/** 单行状态快照：[fraction] 为下载进度 0..1，无进度阶段为 null。 */
private data class StatusLabel(
    val label: String,
    val fraction: Float?,
    val kind: StatusKind,
)

/** 状态解析：已装 > 本包进度 > 已选 > 未装；进度状态机沿用 core 的 PackState。 */
private fun resolveStatus(row: PackRow, progress: PackProgress?): StatusLabel {
    val current = progress?.takeIf { it.packId == row.packId }
    if (row.installed) return StatusLabel("已装", null, StatusKind.Installed)
    if (current != null) {
        val fraction = if (current.total > 0L) {
            (current.downloaded.toFloat() / current.total).coerceIn(0f, 1f)
        } else {
            null
        }
        return when (current.state) {
            PackState.Queued -> StatusLabel("排队中", fraction, StatusKind.Active)
            PackState.Downloading -> StatusLabel("下载中 ${percentText(fraction)}", fraction, StatusKind.Active)
            PackState.Verifying -> StatusLabel("校验中", fraction, StatusKind.Verifying)
            PackState.Installing -> StatusLabel("安装中", fraction, StatusKind.Verifying)
            PackState.Failed -> StatusLabel("下载失败", null, StatusKind.Failed)
            PackState.Cancelled -> StatusLabel("已取消", null, StatusKind.Cancelled)
            PackState.Done -> StatusLabel("已装", null, StatusKind.Installed)
        }
    }
    return if (row.chosen) {
        StatusLabel("已选，待下载", null, StatusKind.Chosen)
    } else {
        StatusLabel("未装", null, StatusKind.Idle)
    }
}

/** 状态色：取皮肤色板槽位，状态分类与具体色值解耦。 */
@Composable
private fun statusColor(kind: StatusKind): Long {
    val spec = LocalSkin.current
    return when (kind) {
        StatusKind.Installed -> spec.palette.success
        StatusKind.Active -> spec.palette.accent
        StatusKind.Verifying -> spec.palette.info
        StatusKind.Failed -> spec.palette.warn
        StatusKind.Cancelled -> spec.palette.textTertiary
        StatusKind.Chosen -> spec.palette.accent
        StatusKind.Idle -> spec.palette.textSecondary
    }
}

/** 档位中文短名：P0 内置 / P1 首启 / P2 闲时 / P3 按需，与 core 分层口径一致。 */
private fun tierLabel(tier: PackTier): String = when (tier) {
    PackTier.P0 -> "内置"
    PackTier.P1 -> "首启"
    PackTier.P2 -> "闲时"
    PackTier.P3 -> "按需"
}

/** 进度百分比文案：无进度时按 0% 兜底，不出现 NaN / 负号。 */
private fun percentText(fraction: Float?): String {
    val pct = ((fraction ?: 0f) * 100f).coerceIn(0f, 100f)
    return "${pct.toInt()}%"
}
