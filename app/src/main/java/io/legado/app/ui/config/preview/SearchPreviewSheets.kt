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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.host.searchfacet.FacetBucket
import io.legado.app.core.host.searchrecall.RecallHit
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant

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

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "召回排序对照") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (draft.isBlank()) {
                        io.legado.app.ui.config.settings.BasicText("每行一条：书id,档位(title/author/body),来源", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton("载入示例", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    draft = recallSampleDraft()
                }
                InkButton("排序", modifier = Modifier.weight(1f)) {
                    view = bridge.submit(RecallPreviewBridge.parseHits(draft))
                }
                InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(16.dp))
            if (view.ids.isEmpty()) {
                io.legado.app.ui.config.settings.BasicText(
                    "尚未载入召回命中；填入或载入示例后排序。",
                    TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp, fontFamily = FontFamily.Serif),
                )
            } else {
                view.ids.forEachIndexed { index, id ->
                    val score = view.scores[id] ?: 0
                    val sourceCount = view.sources[id] ?: 0
                    PreviewRow(
                        "${index + 1}. $id",
                        "得分 $score · 来源数 $sourceCount",
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            PreviewRow("状态", view.stage.toString())
            PreviewRow("标记", view.mark.toString())
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "统计",
                "命中 ${view.stats.hits} · 上榜 ${view.stats.ranked} · 非法 ${view.stats.invalid} · 来源 ${view.stats.sources}",
            )
            Spacer(Modifier.height(12.dp))
            io.legado.app.ui.config.settings.BasicText(
                "档位权重 标题 3 / 作者 2 / 正文 1；同分先比来源数，再按书 id 升序。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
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

    InkBottomSheet(visible = visible, onDismiss = onDismiss, title = "搜索分面统计") {
        Column(
            Modifier
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                textStyle = TextStyle(color = ComponentTokens.textPrimary, fontSize = 16.sp, fontFamily = FontFamily.Serif),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                decorationBox = { inner ->
                    if (draft.isBlank()) {
                        io.legado.app.ui.config.settings.BasicText("每行一条：书id,来源,分类,年份(可空)", TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp))
                    }
                    inner()
                },
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                InkButton("载入示例", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    draft = facetSampleDraft()
                }
                InkButton("统计", modifier = Modifier.weight(1f)) {
                    view = bridge.submit(FacetPreviewBridge.parseItems(draft))
                }
                InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
                    view = bridge.reset()
                }
            }
            Spacer(Modifier.height(16.dp))
            if (view.total == 0) {
                io.legado.app.ui.config.settings.BasicText(
                    "尚未载入结果条目；填入或载入示例后统计。",
                    TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp, fontFamily = FontFamily.Serif),
                )
            } else {
                BucketGroup("书源", view.sources)
                BucketGroup("分类", view.categories)
                BucketGroup("年份", view.years)
            }
            Spacer(Modifier.height(8.dp))
            PreviewRow("状态", view.stage.toString())
            PreviewRow("标记", view.mark.toString())
            view.reason?.let { PreviewRow("原因", it, accent = true) }
            PreviewRow(
                "统计",
                "条目 ${view.stats.items} · 来源桶 ${view.stats.sources} · 分类桶 ${view.stats.categories} · 年份桶 ${view.stats.years} · 非法 ${view.stats.invalid}",
            )
            Spacer(Modifier.height(12.dp))
            io.legado.app.ui.config.settings.BasicText(
                "空白来源 / 分类与缺失年份归入「未知」桶；占比四舍五入到整。",
                TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif),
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
        io.legado.app.ui.config.settings.BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp, fontFamily = FontFamily.Serif))
        io.legado.app.ui.config.settings.BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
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
