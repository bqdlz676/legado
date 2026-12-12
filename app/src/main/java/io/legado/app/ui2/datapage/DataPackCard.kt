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
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass
import io.legado.app.ui2.skin.modifier.inkStroke

/**
 * 单个数据包行：标题 / 分类 / 档位 / 体积 / 来源 / 更新时间 / 校验状态 / 进度条 + 操作。
 *
 * 状态口径：进行中进度优先于校验结论；进度快照按 [PackProgress.packId] 对齐本包。
 * 校验结论由 [PackManagerController.verify] 现算：完好 / 损坏（缺成员）/ 未装 / 残留临时件 / 未校验。
 * 缺数据包（[PackManagerController.PackView.missing]）挂朱砂标记，并在副文案说明对应功能需先装此包。
 * 颜色全部取自 `LocalSkin.current.palette`，不硬编码。
 */
@Composable
fun DataPackCard(
    row: PackManagerController.PackView,
    progress: PackProgress?,
    onDownload: () -> Unit,
    onReverify: () -> Unit,
    onRemove: () -> Unit,
    onImport: () -> Unit,
    onToggleChosen: () -> Unit,
    onRepair: () -> Unit,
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
        // 标题行：主标题 + 分类徽标 + 校验徽标，右侧不留空槽。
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
            CategoryChip(label = row.category)
            VerifyChip(kind = row.verify)
        }

        // 档位 · 体积 · 成员数：体积走人类可读口径（B / KB / MB / GB），取不到给「—」。
        BasicText(
            text = "${tierLabel(row.tier)} · ${humanReadableBytes(row.bytes)} · 成员 ${row.memberCount}",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )

        // 版本行（X99）：适配内核版本 / 包体摘要短标识 / 清单生成时间，全部回源清单真实字段，缺则「—」。
        BasicText(
            text = "内核 ≥ ${row.minCore} · 摘要 ${row.digestShort} · 清单生成 ${row.builtAt}",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )

        // 来源行：分发源标签 + 具体 zip 地址；P0 内置无地址。
        BasicText(
            text = row.sourceUrl ?: row.sourceLabel,
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 11.sp),
        )

        // 单片时间戳（X99）：已装为索引落位时刻（回落成员 mtime）；未装显「未安装」，不回落清单时间。
        BasicText(
            text = if (row.installed) "安装于 ${row.updatedAt}" else row.updatedAt,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )

        if (row.missing) {
            BasicText(
                text = "对应功能需要先安装此数据包",
                style = TextStyle(color = Color(spec.palette.warn), fontSize = 12.sp),
            )
        }

        if (row.verify == PackManagerController.VerifyKind.Broken) {
            BasicText(
                text = "损坏：缺 / 不可读 ${row.brokenMembers.size} 个成员（${row.brokenMembers.take(3).joinToString("、")}）",
                style = TextStyle(color = Color(spec.palette.warn), fontSize = 12.sp),
            )
        }

        // 未校验档：成员在场可读，但清单缺成员摘要表；中性副文案，不显完好也不挂朱砂。
        if (row.verify == PackManagerController.VerifyKind.Unverified) {
            BasicText(
                text = "清单缺成员摘要表，成员在场但未做摘要比对",
                style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
            )
        }

        StatusRow(status)

        // 操作区：按校验 / 选中状态分派下载 · 撤选 · 重校验 · 移除 · 本地导入。
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            when {
                row.verify == PackManagerController.VerifyKind.Broken -> {
                    ActionButton("重新下载并复核", emphasized = true, onClick = onRepair)
                    ActionButton("移除", danger = true, onClick = onRemove)
                    ActionButton("本地导入", onClick = onImport)
                }
                row.verify == PackManagerController.VerifyKind.OrphanPart -> {
                    ActionButton("继续下载", emphasized = true, onClick = onDownload)
                    ActionButton("移除", danger = true, onClick = onRemove)
                    ActionButton("本地导入", onClick = onImport)
                }
                row.installed -> {
                    ActionButton("重校验", onClick = onReverify)
                    ActionButton("移除", danger = true, onClick = onRemove)
                    ActionButton("本地导入", onClick = onImport)
                }
                row.chosen -> {
                    ActionButton("撤选", onClick = onToggleChosen)
                    ActionButton("本地导入", onClick = onImport)
                }
                else -> {
                    ActionButton("下载", emphasized = true, onClick = onDownload)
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

/** 分类徽标：次阶墨底 + 次阶字，弱于标题与校验徽标。 */
@Composable
private fun CategoryChip(label: String) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.paperSunken), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 11.sp),
        )
    }
}

/** 校验徽标：完好取成功色，损坏 / 残留取朱砂，未装取次阶。 */
@Composable
private fun VerifyChip(kind: PackManagerController.VerifyKind) {
    val spec = LocalSkin.current
    val (text, color) = when (kind) {
        PackManagerController.VerifyKind.InstalledOk -> "完好" to spec.palette.success
        PackManagerController.VerifyKind.Broken -> "损坏" to spec.palette.warn
        PackManagerController.VerifyKind.OrphanPart -> "残留" to spec.palette.warn
        PackManagerController.VerifyKind.NotInstalled -> "未装" to spec.palette.textSecondary
        // 未校验：旧清单缺成员摘要表，成员在场但未做摘要比对；取提示色，不混进成功色。
        PackManagerController.VerifyKind.Unverified -> "未校验" to spec.palette.info
    }
    Box(
        Modifier
            .background(Color(color).copy(alpha = 0.16f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(text = text, style = TextStyle(color = Color(color), fontSize = 12.sp))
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
private enum class StatusKind { Installed, Active, Verifying, Failed, Cancelled, Broken, Chosen, Idle }

/** 单行状态快照：[fraction] 为下载进度 0..1，无进度阶段为 null。 */
private data class StatusLabel(
    val label: String,
    val fraction: Float?,
    val kind: StatusKind,
)

/** 状态解析：进行中进度 > 已装 / 损坏 > 已选 > 未装；进度状态机沿用 core 的 PackState。 */
private fun resolveStatus(
    row: PackManagerController.PackView,
    progress: PackProgress?,
): StatusLabel {
    val current = progress?.takeIf { it.packId == row.packId }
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
            PackState.Done -> StatusLabel("已装 · 完好", null, StatusKind.Installed)
        }
    }
    return when (row.verify) {
        PackManagerController.VerifyKind.InstalledOk -> StatusLabel("已装 · 完好", null, StatusKind.Installed)
        PackManagerController.VerifyKind.Broken ->
            StatusLabel("损坏 · 缺 ${row.brokenMembers.size} 片", null, StatusKind.Broken)
        PackManagerController.VerifyKind.OrphanPart -> StatusLabel("残留临时件", null, StatusKind.Idle)
        PackManagerController.VerifyKind.NotInstalled ->
            if (row.chosen) StatusLabel("已选，待下载", null, StatusKind.Chosen)
            else StatusLabel("未装", null, StatusKind.Idle)
        // 未校验：在场可读但无摘要表可对照；状态色回落次阶，文案不沾「完好」。
        PackManagerController.VerifyKind.Unverified ->
            StatusLabel("已装 · 未校验", null, StatusKind.Idle)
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
        StatusKind.Broken -> spec.palette.warn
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
