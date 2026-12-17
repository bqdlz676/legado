package io.legado.app.ui.book.read.sharecard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.ToolTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 落文 · 书摘多选清单半屏（三期：多选书摘生成多卡）。
 *
 * 数据口径：书摘条目全部取自真实划线 / 书签 DAO（[ShareCardRepository]），不编示例文本；
 * 清单态分三态——读取中 / 空态（无划线无书签，可重试）/ 失败态（可重试）。
 *
 * 交互：逐条勾选 → 题字（落款署名）取真实用户设置、无值显默认 → 确认后把选中条目入参序列
 * 交宿主起批量导出链（[ShareCardFlow.exportBatch]）；纯文本兜底由 [onCopyPlain] 收口。
 *
 * @param visible 半屏在场态；false 不组合遮罩与控件。
 * @param bookUrl 当前书 URL（高亮匹配段）。
 * @param bookName 当前书名（书签匹配段）。
 * @param bookAuthor 当前作者（书签匹配段）。
 * @param watermark 初始水印配置。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onExport 确认导出：回传选中书摘入参与水印配置（题字已并入署名槽）。
 * @param onCopyPlain 复制纯文本兜底：选中条目的纯文本交宿主剪贴板收口。
 */
@Composable
fun ShareCardExcerptPickerSheet(
    visible: Boolean,
    bookUrl: String,
    bookName: String,
    bookAuthor: String,
    watermark: ShareWatermarkConfig,
    onDismiss: () -> Unit,
    onExport: (List<ShareCardInput>, ShareWatermarkConfig) -> Unit,
    onCopyPlain: (String) -> Unit,
) {
    if (!visible) return

    var excerpts by remember { mutableStateOf<List<ShareExcerpt>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    val selected = remember { mutableStateOf<Set<String>>(LinkedHashSet()) }
    var inscription by remember { mutableStateOf(ShareCardSettings.inscription()) }

    LaunchedEffect(bookUrl, bookName, bookAuthor, reloadTick) {
        val result = withContext(Dispatchers.IO) {
            runCatching { ShareCardRepository.loadExcerpts(bookUrl, bookName, bookAuthor) }
        }
        result.onSuccess { excerpts = it }
            .onFailure { loadError = it.message ?: "读取书摘失败" }
        loading = false
    }

    fun toggle(uid: String) {
        val next = LinkedHashSet(selected.value)
        if (!next.remove(uid)) next.add(uid)
        selected.value = next
    }

    val selectedExcerpts = excerpts.filter { it.uid in selected.value }
    val selectedInputs = selectedExcerpts.map { it.input }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    loading -> BasicText(
                        text = "正在读取划线与书签…",
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 14.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )

                    loadError != null -> InkEmptyState(
                        message = loadError ?: "读取书摘失败",
                        actionLabel = "重试",
                        onAction = {
                            loading = true
                            loadError = null
                            reloadTick++
                        },
                    )

                    excerpts.isEmpty() -> InkEmptyState(
                        message = "暂无划线或书签，无可摘内容",
                        actionLabel = "重试",
                        onAction = {
                            loading = true
                            reloadTick++
                        },
                    )

                    else -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        excerpts.forEach { excerpt ->
                            ExcerptRow(
                                excerpt = excerpt,
                                checked = excerpt.uid in selected.value,
                                onToggle = { toggle(excerpt.uid) },
                            )
                        }
                    }
                }

                // 题字 / 署名：真实用户设置回填；留空回落默认题字。
                ToolTextField(
                    label = "题字 / 署名",
                    value = inscription,
                    onChange = { inscription = it },
                    placeholder = ShareCardSettings.DEFAULT_INSCRIPTION,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    InkButton(
                        text = "复制文字",
                        onClick = { onCopyPlain(plainText(selectedExcerpts)) },
                        variant = InkButtonVariant.SECONDARY,
                        enabled = selectedExcerpts.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    )
                    InkButton(
                        text = "生成分享卡",
                        onClick = {
                            ShareCardSettings.setInscription(inscription)
                            val config = watermark.copy(
                                stampText = inscription.trim().ifBlank { ShareCardSettings.inscription() },
                            )
                            onExport(selectedInputs, config)
                        },
                        variant = InkButtonVariant.PRIMARY,
                        enabled = selectedExcerpts.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    )
}

/** 单条书摘行：勾选框 + 摘录正文 + 出处标注。 */
@Composable
private fun ExcerptRow(
    excerpt: ShareExcerpt,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) ComponentTokens.brandGold else ComponentTokens.bgPage),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                BasicText(
                    text = "✓",
                    // R78：金底对勾取深墨前景（金底 8.06），不再压纸白（2.01 不达标）。
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 13.sp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                text = excerpt.input.excerpt,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                text = listOfNotNull(
                    excerpt.sourceLabel,
                    excerpt.input.bookTitle.ifBlank { null },
                    excerpt.input.chapterTitle.ifBlank { null },
                ).joinToString(" · "),
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 选中条目纯文本拼装：书名 / 章节 / 正文，缺段不落空分隔符（无障碍与剪贴板兜底通道）。 */
private fun plainText(items: List<ShareExcerpt>): String = buildString {
    items.forEachIndexed { index, excerpt ->
        if (index > 0) append('\n')
        append("《").append(excerpt.input.bookTitle).append("》")
        if (excerpt.input.chapterTitle.isNotBlank()) {
            append('\n').append(excerpt.input.chapterTitle)
        }
        append('\n').append(excerpt.input.excerpt)
    }
}
