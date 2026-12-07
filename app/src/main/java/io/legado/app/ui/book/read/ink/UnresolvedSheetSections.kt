package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.HalfSheetFallback

/**
 * 待考 Sheet 分区固定顺序（对齐原型一档案卡：缺口 → 已试源 → 候选源 → 留痕 → 备注 → 行动条）。
 *
 * 任一段无数据即省略，顺序不变；全空时由调用方落 [HalfSheetFallback.MISSING_TEXT]，
 * 不留空白态。终态角标不占正文段，由 [unresolvedBadgeText] 供头部渲染。
 */
internal enum class UnresolvedSectionKind {
    /** 待补缺口：`missingFields` 原文逐条。 */
    MISSING,

    /** 已试过的源：`triedSources` 逐条列源名 + 结果。 */
    TRIED_SOURCES,

    /** 候选源（下一步）：`nextSources` 逐条列建议源。 */
    NEXT_SOURCES,

    /** 留痕：已尝试轮次 / 最近尝试 / 现行状态，左标签右值对齐。 */
    TRAIL,

    /** 备注书证：`note` 原文。 */
    NOTE,

    /** 行动条：按终态给自愈等待 / 考据认领 / 候选复核入口文案。 */
    ACTION,
}

/**
 * 待考 Sheet 一个分区的纯数据模型（非 Composable，可进 JVM 单测）。
 *
 * @param labels 留痕段左标签列；与 [lines] 逐行对齐，其余段为空。
 */
internal data class UnresolvedSheetSection(
    val kind: UnresolvedSectionKind,
    val title: String,
    val lines: List<String>,
    val labels: List<String> = emptyList(),
)

/** 源字段分段符：台账 triedSources / nextSources 以 `|` 留痕，兼容分号与换行逐条拆开。 */
private val SOURCE_SPLIT_REGEX = Regex("[|;；\n]")

/** 自由文本（缺口 / 备注）只按换行逐条拆，不切源字段分隔符。 */
private val LINE_SPLIT_REGEX = Regex("\n")

/**
 * 装配待考 Sheet 分区（非 Composable 纯函数，可补 JVM 单测）。
 *
 * 容错口径：全部取值来自 [request] 纯数据字段，不直连单例、不持宿主引用；缺字段按规格
 * 省略对应段，不塞假数据。请求由点按管线从 core 只读台账条目打包，本函数不做回源查询。
 *
 * @param request 待考入口请求；`kind` 应为 [io.legado.app.ui.book.read.page.ReaderDetailKind.UNRESOLVED]。
 */
internal fun buildUnresolvedSections(
    request: ReaderDetailRequest,
): List<UnresolvedSheetSection> {
    val sections = mutableListOf<UnresolvedSheetSection>()

    // 待补缺口：原文逐条；整段无载才省略。
    splitLines(request.missingFields).let { missing ->
        if (missing.isNotEmpty()) {
            sections += UnresolvedSheetSection(
                kind = UnresolvedSectionKind.MISSING,
                title = "待补缺口",
                lines = missing,
            )
        }
    }

    // 已试过的源：无记录时按既有口径落一行兜底（站内名册 / 本地底表已先耗尽），不留空段。
    splitSources(request.triedSources).ifEmpty {
        listOf("站内名册 / 本地底表已先耗尽")
    }.let { tried ->
        sections += UnresolvedSheetSection(
            kind = UnresolvedSectionKind.TRIED_SOURCES,
            title = "已试过的源",
            lines = tried,
        )
    }

    // 候选源（下一步）：无候选整段省略，不造空建议。
    splitSources(request.nextSources).let { next ->
        if (next.isNotEmpty()) {
            sections += UnresolvedSheetSection(
                kind = UnresolvedSectionKind.NEXT_SOURCES,
                title = "候选源（下一步）",
                lines = next,
            )
        }
    }

    // 留痕：轮次 / 最近尝试 / 现行状态三行左标签右值；三项全无载整段省略。
    trailSection(request).let { if (it.lines.isNotEmpty()) sections += it }

    // 备注书证：无载整段省略。
    splitLines(request.note).let { notes ->
        if (notes.isNotEmpty()) {
            sections += UnresolvedSheetSection(
                kind = UnresolvedSectionKind.NOTE,
                title = "备注书证",
                lines = notes,
            )
        }
    }

    // 行动条：按终态 / 现行状态给入口文案；认领跳转通道属后续悬赏链路切片，本层只出文案。
    actionLines(request).let { actions ->
        sections += UnresolvedSheetSection(
            kind = UnresolvedSectionKind.ACTION,
            title = "",
            lines = actions,
        )
    }

    return sections
}

/** 留痕段：轮次 / 最近尝试 / 现行状态；三项全无载返空段，有缺项的单格显「—」兜底。 */
private fun trailSection(request: ReaderDetailRequest): UnresolvedSheetSection {
    val attempts = request.attempts
    val lastAttempt = request.lastAttempt?.takeIf { it.isNotBlank() }
    val status = request.status?.takeIf { it.isNotBlank() }
        ?: request.terminalState?.takeIf { it.isNotBlank() }
    if (attempts == null && lastAttempt == null && status == null) {
        return UnresolvedSheetSection(
            kind = UnresolvedSectionKind.TRAIL,
            title = "留痕信息",
            lines = emptyList(),
        )
    }
    val lines = listOf(
        attempts?.toString() ?: HalfSheetFallback.MISSING_TEXT,
        lastAttempt ?: "尚未联网复测",
        status ?: HalfSheetFallback.MISSING_TEXT,
    )
    return UnresolvedSheetSection(
        kind = UnresolvedSectionKind.TRAIL,
        title = "留痕信息",
        lines = lines,
        labels = listOf("已尝试轮次", "最近尝试", "现行状态"),
    )
}

/** 行动条文案：候选态优先；其次按终态分流；状态缺失回落「等待后台复核」。 */
private fun actionLines(request: ReaderDetailRequest): List<String> {
    if (request.status.equals("SOLVED-CANDIDATE", ignoreCase = true)) {
        return listOf("复核中，暂不入词条库")
    }
    return when (request.terminalState) {
        TERMINAL_EXHAUSTED -> listOf("去考据页认领 →")
        TERMINAL_EXEMPT, TERMINAL_NOISE -> listOf("本条已留痕，不再重试")
        TERMINAL_RESOLVED -> listOf("查看完整档案")
        TERMINAL_UNREACHABLE -> listOf("等待后台复核")
        else -> listOf("等待后台复核")
    }
}

/**
 * 头部终态角标文案：候选态优先标「复核中」；其次按终态映射；都无载回落现行状态串，
 * 仍无载返回 null（头部不渲染角标）。
 */
internal fun unresolvedBadgeText(request: ReaderDetailRequest): String? {
    if (request.status.equals("SOLVED-CANDIDATE", ignoreCase = true)) {
        return "复核中 · 候选待核"
    }
    return when (request.terminalState) {
        TERMINAL_RESOLVED -> "已解 · 主表在册"
        TERMINAL_UNREACHABLE -> "待外部源复核 · B 档"
        TERMINAL_EXHAUSTED -> "源尽待人工 · C 档"
        TERMINAL_EXEMPT -> "豁免留痕"
        TERMINAL_NOISE -> "噪声留痕"
        else -> request.status?.takeIf { it.isNotBlank() }
    }
}

/** 源串逐条拆分（`|` / 分号 / 换行）；空白条目剔除。 */
private fun splitSources(raw: String?): List<String> =
    raw?.split(SOURCE_SPLIT_REGEX)?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

/** 自由文本按换行逐条拆分；空白条目剔除。 */
private fun splitLines(raw: String?): List<String> =
    raw?.split(LINE_SPLIT_REGEX)?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

// ── 终态枚举名常量（与 core `TerminalState` 枚举名逐字对齐；本层不引 core 类型，保持纯 JVM 可测） ──

private const val TERMINAL_RESOLVED = "RESOLVED"
private const val TERMINAL_UNREACHABLE = "UNREACHABLE"
private const val TERMINAL_EXHAUSTED = "EXHAUSTED"
private const val TERMINAL_EXEMPT = "EXEMPT"
private const val TERMINAL_NOISE = "NOISE"

// ── 渲染层（Composable 只做渲染，装配口径全在上面的纯函数）─────────────────────────

/**
 * 按分区固定顺序渲染待考档案卡：段间云灰 1px 分隔线，色基取组件令牌，不内联 hex。
 * 留痕段左标签右值对齐；行动条段无标题，文案按普通行渲染。
 */
@Composable
internal fun UnresolvedSheetSectionList(
    sections: List<UnresolvedSheetSection>,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        sections.forEachIndexed { index, section ->
            if (index > 0) UnresolvedDivider()
            Column(Modifier.padding(vertical = 10.dp)) {
                if (section.title.isNotBlank()) {
                    BasicText(
                        text = section.title,
                        style = TextStyle(
                            color = ComponentTokens.stoneBlue,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                section.lines.forEachIndexed { lineIndex, line ->
                    val label = section.labels.getOrNull(lineIndex)
                    if (label != null) {
                        TrailRow(label = label, value = line)
                    } else {
                        BasicText(
                            text = line,
                            style = TextStyle(
                                color = ComponentTokens.textPrimary,
                                fontSize = 16.sp,
                                fontFamily = FontFamily.Serif,
                                lineHeight = 26.sp,
                            ),
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 留痕行：左标签列固定宽对齐，右值占满剩余行宽。 */
@Composable
private fun TrailRow(
    label: String,
    value: String,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
                lineHeight = 26.sp,
            ),
            modifier = Modifier.width(72.dp).padding(end = 12.dp),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = FontFamily.Serif,
                lineHeight = 26.sp,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/** 段间云灰 1px 分隔线；宽 / 色均走组件令牌，不写内联色值。 */
@Composable
private fun UnresolvedDivider() {
    Canvas(Modifier.fillMaxWidth().height(1.dp)) {
        drawLine(
            color = ComponentTokens.colorDivider,
            start = Offset(0f, 0.5f),
            end = Offset(size.width, 0.5f),
            strokeWidth = 1.dp.toPx(),
        )
    }
}
