package io.legado.app.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.PersonDupRow
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.ToolPageScaffold

/**
 * 人物详情 Compose 自绘屏（ui/main 独占；旧 `activity_person_detail.xml` + findViewById 栈已拆除）。
 *
 * 数据口径与旧页逐字对齐：档案走 D2 [io.legado.app.help.person.PersonProfile]，出场记录走
 * [io.legado.app.help.person.PersonDirectory]；本屏只做编排与点击分发，不读表、不算排序。
 * 书名回填映射由宿主异步取回后经 [bookLabels] 注入；查无书名回落兜底串，不出现空《》。
 */

/** 档案说明行：两字标签 + 取值（本名 / 字号 / 封号 / 生卒 / 别名 / 事迹 / 小传 / 谱系 / 出处）。 */
internal data class PersonNoteRow(val label: String, val value: String)

/** 出场摘要行：可跳章时带 bookUrl / order；不可跳仅展示。 */
internal data class PersonSummaryUi(
    val text: String,
    val contentDescription: String,
    val jumpable: Boolean,
    val bookUrl: String,
    val order: Int,
)

/** 出场节奏密度条：桶计数 / 总数 / 可点标记 / 桶内代表记录；分桶口径在宿主侧算好。 */
internal data class PersonRhythmUi(
    val buckets: IntArray,
    val total: Int,
    val clickable: BooleanArray,
    val reps: Array<AppearanceRecord?>,
    val chapterCount: Int,
)

/** 最近出场明细行：书名前缀按本书 / 全库两口径分；bookId 空白不可跳。 */
internal data class PersonRecentRow(
    val bookId: String,
    val chapterLabel: String,
    val summary: String?,
    val fallbackLabel: String,
    val useBookScope: Boolean,
    val jumpable: Boolean,
    val order: Int,
)

/** 同章同现行：解析名（兜底「人物#尾6位」）+ 共现章数 + 主键。 */
internal data class PersonCoRow(val display: String, val personId: String, val chapters: Int)

/** 同名分组：提示语可空；候选行取 D2 同名分组表。 */
internal data class PersonDupUi(val hint: String?, val rows: List<PersonDupRow>)

/** 整页编排模型；宿主侧一次性算好，本屏不碰 Context / DAO。 */
internal data class PersonDetailUi(
    val displayName: String,
    val lifeLine: String?,
    val metaLine: String?,
    val aliasLine: String?,
    val anchorEra: String?,
    val noteRows: List<PersonNoteRow>,
    val summary: PersonSummaryUi?,
    val rhythm: PersonRhythmUi?,
    val rhythmHint: String?,
    val recent: List<PersonRecentRow>,
    val coappear: List<PersonCoRow>,
    val dup: PersonDupUi,
    val paragraphs: List<String>,
)

@Composable
internal fun PersonDetailScreen(
    ui: PersonDetailUi,
    bookLabels: Map<String, String>,
    onBack: () -> Unit,
    onOpenBook: (bookUrl: String, order: Int) -> Unit,
    onOpenPerson: (name: String, personId: String?) -> Unit,
) {
    ToolPageScaffold(title = "人物详情", onBack = onBack) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // 档案头区：本名 / 注音·生卒 / 朝代·身份 / 称谓
            item {
                Spacer(Modifier.height(10.dp))
                BasicText(
                    text = ui.displayName,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.06.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                ui.lifeLine?.let { line ->
                    Spacer(Modifier.height(8.dp))
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                }
                ui.metaLine?.let { line ->
                    Spacer(Modifier.height(6.dp))
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 13.5.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
                ui.aliasLine?.let { line ->
                    Spacer(Modifier.height(6.dp))
                    BasicText(
                        text = line,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(ComponentTokens.colorDivider),
                )
            }

            // 所处年代（文本锚点）
            ui.anchorEra?.let { era ->
                item { InfoLine("所处年代　$era") }
            }

            // 档案说明行
            items(ui.noteRows) { row ->
                InfoLine("${row.label}　${row.value}")
            }

            // 出场摘要
            ui.summary?.let { summary ->
                item {
                    SummaryLine(
                        text = summary.text,
                        contentDescription = summary.contentDescription,
                        clickable = summary.jumpable,
                        onClick = { onOpenBook(summary.bookUrl, summary.order) },
                    )
                }
            }

            // 出场节奏密度条（本书范围）；全库口径只给一句说明，不压跨书章序
            ui.rhythm?.let { rhythm ->
                item {
                    SectionTitle("出场节奏")
                    RhythmBar(
                        rhythm = rhythm,
                        onBucketClick = { index ->
                            val rep = rhythm.reps.getOrNull(index) ?: return@RhythmBar
                            if (rep.bookId.isBlank()) return@RhythmBar
                            onOpenBook(rep.bookId, rep.order)
                        },
                    )
                }
            }
            ui.rhythmHint?.let { hint ->
                item { InfoLine(hint) }
            }

            // 最近出场
            if (ui.recent.isNotEmpty()) {
                item { SectionTitle("最近出场") }
                items(ui.recent.size) { index ->
                    val row = ui.recent[index]
                    val resolvedName = bookLabels[row.bookId]?.takeIf { it.isNotBlank() }
                    val prefix = when {
                        row.useBookScope -> ""
                        resolvedName != null -> "《$resolvedName》"
                        else -> "《${row.fallbackLabel}》"
                    }
                    val text = when {
                        prefix.isEmpty() && row.summary != null ->
                            "${row.chapterLabel} · ${row.summary}"
                        prefix.isEmpty() -> row.chapterLabel
                        row.summary != null -> "$prefix${row.chapterLabel} · ${row.summary}"
                        else -> "$prefix${row.chapterLabel}"
                    }
                    SummaryLine(
                        text = text,
                        contentDescription = if (row.jumpable) "查看该书该章" else "无可跳转章节",
                        clickable = row.jumpable,
                        onClick = { onOpenBook(row.bookId, row.order) },
                    )
                }
            }

            // 同章同现
            if (ui.coappear.isNotEmpty()) {
                item { SectionTitle("同章同现") }
                items(ui.coappear.size) { index ->
                    val co = ui.coappear[index]
                    SummaryLine(
                        text = "${co.display} · 共现 ${co.chapters} 章",
                        contentDescription = "查看 ${co.display}",
                        clickable = true,
                        onClick = { onOpenPerson(co.display, co.personId) },
                    )
                }
            }

            // 同名分组
            item { SectionTitle("同名的其他人物") }
            ui.dup.hint?.let { hint -> item { InfoLine(hint) } }
            items(ui.dup.rows) { dupRow ->
                SummaryLine(
                    text = "${dupRow.name} · ${dupRow.tag()}",
                    contentDescription = "查看 ${dupRow.name}",
                    clickable = true,
                    onClick = { onOpenPerson(dupRow.name, null) },
                )
            }

            // 出场段落
            item {
                SectionTitle("出场段落")
                if (ui.paragraphs.isEmpty()) {
                    InfoLine("本书未记到可直接定位的段落。")
                } else {
                    ui.paragraphs.forEach { paragraph ->
                        InfoLine(paragraph)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    BasicText(
        text = title,
        style = TextStyle(
            color = ComponentTokens.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Serif,
        ),
        modifier = Modifier.padding(top = 18.dp, bottom = 4.dp),
    )
}

@Composable
private fun InfoLine(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textSecondary,
            fontSize = 14.5.sp,
            fontFamily = FontFamily.Serif,
            lineHeight = 16.sp,
        ),
        modifier = Modifier.padding(vertical = 10.dp),
    )
}

@Composable
private fun SummaryLine(
    text: String,
    contentDescription: String,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    val gestureModifier = if (clickable) {
        Modifier.pointerInput(Unit) { detectTapGestures(onTap = { onClick() }) }
    } else {
        Modifier
    }
    Box(
        modifier = gestureModifier
            .fillMaxWidth()
            .semantics { this.contentDescription = contentDescription }
            .padding(vertical = 10.dp),
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.5.sp,
                fontFamily = FontFamily.Serif,
                lineHeight = 16.sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun RhythmBar(rhythm: PersonRhythmUi, onBucketClick: (Int) -> Unit) {
    val buckets = rhythm.buckets
    if (buckets.isEmpty() || rhythm.total <= 0) return
    val max = buckets.maxOrNull() ?: 0
    if (max <= 0) return

    val density = androidx.compose.ui.platform.LocalDensity.current
    val barHeight = 36.dp
    val gap = 1.5.dp
    val radius = 6.dp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeight)
            .clip(RoundedCornerShape(radius))
            .background(ComponentTokens.colorDivider)
            .pointerInput(buckets.size) {
                detectTapGestures { offset ->
                    val n = buckets.size
                    if (n == 0 || size.width == 0) return@detectTapGestures
                    val barW = size.width.toFloat() / n
                    val idx = (offset.x / barW).toInt().coerceIn(0, n - 1)
                    val clickable = idx < rhythm.clickable.size && rhythm.clickable[idx]
                    if (clickable) onBucketClick(idx)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val n = buckets.size
            val gapPx = with(density) { gap.toPx() }
            val radiusPx = with(density) { radius.toPx() }
            val barW = (w - gapPx * (n - 1)) / n
            if (barW <= 0f) return@Canvas
            val topPad = with(density) { 4.dp.toPx() }
            val bottomPad = topPad
            val usableH = h - topPad - bottomPad
            val minBarH = usableH * 0.3f

            buckets.forEachIndexed { i, count ->
                if (count <= 0) return@forEachIndexed
                val densityRatio = count.toFloat() / max
                val barH = minBarH + usableH * 0.7f * densityRatio
                val left = i * (barW + gapPx)
                val top = h - bottomPad - barH
                val alpha = (120 + 135 * densityRatio).toInt().coerceIn(120, 255)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            ComponentTokens.brandGold,
                            ComponentTokens.brandCopper,
                        ),
                    ),
                    topLeft = androidx.compose.ui.geometry.Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(barW, barH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(radiusPx, radiusPx),
                    alpha = alpha / 255f,
                )
            }
        }
    }
}
