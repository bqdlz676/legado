package io.legado.app.ui.config.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.core.host.searchfacet.FacetBucket
import io.legado.app.core.host.searchrecall.RecallHit
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.config.settings.BasicText

/**
 * 搜索与推荐域两个只读预览面板（查看型入口，不接既有搜索结果流）。
 *
 * 面板内状态全部由 [RecallPreviewBridge] / [FacetPreviewBridge] 委托 core Host 产出；
 * 本文件只做输入收集与结果上屏，不就地复制召回排序或分面规则。
 */

/** 多源召回排序对照：草稿命中清单 → core 档位加权排序，榜单 / 得分 / 来源数 / 四态上屏。 */
@Composable
fun RecallPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { RecallPreviewBridge() }
    var draft by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.recall_preview_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (draft.isBlank()) {
                        BasicText(stringResource(R.string.recall_hint_draft), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(stringResource(R.string.recall_action_sample), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    draft = recallSampleDraft()
                }
                InkButton(stringResource(R.string.recall_action_rank), modifier = Modifier.weight(1f)) {
                    view = bridge.submit(RecallPreviewBridge.parseHits(draft))
                }
                InkButton(stringResource(R.string.recall_action_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(16.dp))
            if (view.ids.isEmpty()) {
                BasicText(
                    stringResource(R.string.recall_empty_draft),
                    TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
                )
            } else {
                view.ids.forEachIndexed { index, id ->
                    val score = view.scores[id] ?: 0
                    val sourceCount = view.sources[id] ?: 0
                    PreviewRow(
                        "${index + 1}. $id",
                        "${stringResource(R.string.recall_label_score)} $score · ${stringResource(R.string.recall_label_sources)} $sourceCount",
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            PreviewRow(stringResource(R.string.search_preview_label_stage), view.stage.toString())
            PreviewRow(stringResource(R.string.search_preview_label_mark), view.mark.toString())
            view.reason?.let { PreviewRow(stringResource(R.string.search_preview_label_reason), it, accent = true) }
            PreviewRow(
                stringResource(R.string.search_preview_label_stats),
                stringResource(R.string.recall_stats, view.stats.hits, view.stats.ranked, view.stats.invalid, view.stats.sources),
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.recall_rule_legend),
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

/** 三档分面统计对照：草稿条目 → core 来源 / 分类 / 年份桶计数与整数百分比。 */
@Composable
fun FacetPreviewSheet(visible: Boolean, onDismiss: () -> Unit) {
    val bridge = remember { FacetPreviewBridge() }
    var draft by remember { mutableStateOf("") }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = stringResource(R.string.facet_preview_title)) {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = InkFonts.composeFamily),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (draft.isBlank()) {
                        BasicText(stringResource(R.string.facet_hint_draft), TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton(stringResource(R.string.facet_action_sample), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    draft = facetSampleDraft()
                }
                InkButton(stringResource(R.string.facet_action_compile), modifier = Modifier.weight(1f)) {
                    view = bridge.submit(FacetPreviewBridge.parseItems(draft))
                }
                InkButton(stringResource(R.string.facet_action_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(16.dp))
            if (view.total == 0) {
                BasicText(
                    stringResource(R.string.facet_empty_draft),
                    TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp, fontFamily = InkFonts.composeFamily),
                )
            } else {
                BucketGroup(stringResource(R.string.facet_label_sources), view.sources)
                BucketGroup(stringResource(R.string.facet_label_categories), view.categories)
                BucketGroup(stringResource(R.string.facet_label_years), view.years)
            }
            Spacer(Modifier.height(8.dp))
            PreviewRow(stringResource(R.string.search_preview_label_stage), view.stage.toString())
            PreviewRow(stringResource(R.string.search_preview_label_mark), view.mark.toString())
            view.reason?.let { PreviewRow(stringResource(R.string.search_preview_label_reason), it, accent = true) }
            PreviewRow(
                stringResource(R.string.search_preview_label_stats),
                stringResource(R.string.facet_stats, view.stats.items, view.stats.sources, view.stats.categories, view.stats.years, view.stats.invalid),
            )
            Spacer(Modifier.height(12.dp))
            BasicText(
                stringResource(R.string.facet_rule_legend),
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
            )
        }
    }
}

@Composable
private fun BucketGroup(label: String, buckets: List<FacetBucket>) {
    PreviewRow(label, buckets.joinToString("、") { "${it.label} ${it.count}（${it.percent}%）" }.ifEmpty { "—" })
}

/** 面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun PreviewRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = InkFonts.composeFamily))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

private fun recallSampleDraft(): String = RecallPreviewBridge.sampleHits.joinToString("\n") { hit: RecallHit ->
    "${hit.bookId},${hit.field.name.lowercase()},${hit.source}"
}

private fun facetSampleDraft(): String = FacetPreviewBridge.sampleItems.joinToString("\n") { item ->
    "${item.bookId},${item.source},${item.category},${item.year ?: ""}"
}
