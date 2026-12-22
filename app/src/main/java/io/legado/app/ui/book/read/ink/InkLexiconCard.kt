package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.constant.AppLog
import io.legado.app.ui.components.ToolTextField
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import io.legado.app.ui.components.ComponentTokens

/**
 * X67 查典释义卡 / 引文出处行：阅读页气泡半屏与发现页字典面板共用本套呈现，
 * 两侧只调 [InkLexiconBridge]，不复制词表、不另立排版口径。
 *
 * X109：搜索面板加「历史」「收藏」两段（持久化收口在 [InkLexiconStore]）；点条目按原词重查，
 * 历史可单条删 / 清空，收藏可取消；无历史、无收藏、持久化不可用三态各自有兜底呈现，不崩不空白。
 *
 * 视觉口径对齐气泡：绢帛磨砂底、暖金分隔、墨色正文、次级灰注；不套 MaterialTheme。
 */

/** 历史落盘停顿：连续打字的中间前缀不进历史；query 再变时本协程取消，中间态不记。 */
private const val HISTORY_SETTLE_MILLIS = 400L

/** 偏好装载中占位文案。 */
private const val READING_COPY = "读取中…"

/**
 * 查典结果面板：可选搜索框（发现页字典页用）+ 释义卡 + 历史 / 收藏两段。
 *
 * @param initialQuery 固定查询词（阅读页气泡场景）；[showSearch] 为 true 时可改查。
 * @param onSupplement 未收录时「去数据馆补齐」回调；由宿主接 [PackMissingHints] 数据馆事件。
 */
@Composable
internal fun LexiconLookupPanel(
    initialQuery: String,
    onSupplement: () -> Unit,
    modifier: Modifier = Modifier,
    showSearch: Boolean = false,
) {
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var outcome by remember(query) { mutableStateOf<LexiconOutcome?>(null) }
    // X109：历史 / 收藏快照进 Compose 状态；写库后从 Store 重读回填，不在面板内另造第二份缓存。
    // 初始读偏好移到 IO 异步回填：组合期主线程不读 SP，先落 Loading 占位，读完替换 Ok/Broken。
    var history by remember { mutableStateOf<InkLexiconStore.StoreRead<List<String>>>(InkLexiconStore.StoreRead.Loading) }
    var favorites by remember { mutableStateOf<InkLexiconStore.StoreRead<List<InkLexiconStore.Favorite>>>(InkLexiconStore.StoreRead.Loading) }
    LaunchedEffect(Unit) {
        history = withContext(Dispatchers.IO) { InkLexiconStore.readHistory() }
        favorites = withContext(Dispatchers.IO) { InkLexiconStore.readFavorites() }
    }
    // X95：查典卡文字 / 次阶随当前预设色板，不另立第二套色值。
    val palette = LocalD20Palette.current

    LaunchedEffect(query) {
        outcome = if (query.isBlank()) {
            null
        } else {
            withContext(Dispatchers.Default) {
                runCatching { InkLexiconBridge.lookup(query) }.fold(
                    onSuccess = { it },
                    onFailure = { e ->
                        // 桥接故障（索引 / 种子表掉线）与「确实未收录」区分：留痕堆栈，落 BridgeFault 态，不并入未收录。
                        AppLog.put("查典桥接异常：$query", e)
                        LexiconOutcome.BridgeFault(query, "查典桥接暂时故障，请稍后再试")
                    },
                )
            }
        }
        // 查出结果（含未收录态）即记入历史；空白词 / 桥接异常不落历史。
        // 停顿 [HISTORY_SETTLE_MILLIS] 再落盘：连续打字的中间前缀不进历史，query 再变时本协程取消、中间态不记。
        val recordable = outcome is LexiconOutcome.Found || outcome is LexiconOutcome.NotFound
        if (!query.isBlank() && recordable) {
            delay(HISTORY_SETTLE_MILLIS)
            InkLexiconStore.recordHistory(query)
            history = InkLexiconStore.readHistory()
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showSearch) {
            ToolTextField(
                label = "查字词典",
                value = query,
                onChange = { query = it.trim() },
                placeholder = "输入字 / 词 / 典故",
            )
        }
        when (val current = outcome) {
            null -> if (query.isBlank()) {
                BasicText(
                    text = "输入字 / 词 / 典故后查询；未收录条目可去数据馆补齐。",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize12,
                        color = palette.muted,
                        lineHeight = ComponentTokens.lineHeight18,
                    ),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                BasicText(
                    text = "正在查典…",
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = ComponentTokens.fontSize13,
                        color = palette.muted,
                    ),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            else -> LexiconResultCard(
                outcome = current,
                onSupplement = onSupplement,
                queryToken = query,
                onFavoriteChanged = { favorites = InkLexiconStore.readFavorites() },
            )
        }
        if (showSearch) {
            LexiconHistorySection(
                history = history,
                onPick = { query = it },
                onRemove = { token ->
                    InkLexiconStore.removeHistory(token)
                    history = InkLexiconStore.readHistory()
                },
                onClear = {
                    InkLexiconStore.clearHistory()
                    history = InkLexiconStore.readHistory()
                },
            )
            LexiconFavoriteSection(
                favorites = favorites,
                onPick = { query = it.token },
                onRemove = { token ->
                    InkLexiconStore.removeFavorite(token)
                    favorites = InkLexiconStore.readFavorites()
                },
            )
        }
    }
}

/** 释义卡：命中出词头 / 义项 / 训释 / 出处；未收录出原因清单 + 数据馆补齐入口。 */
@Composable
internal fun LexiconResultCard(
    outcome: LexiconOutcome,
    onSupplement: () -> Unit,
    modifier: Modifier = Modifier,
    queryToken: String = "",
    onFavoriteChanged: () -> Unit = {},
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when (outcome) {
            is LexiconOutcome.Found -> FoundBody(
                entry = outcome.entry,
                queryToken = queryToken,
                onFavoriteChanged = onFavoriteChanged,
            )
            is LexiconOutcome.NotFound -> NotFoundBody(outcome.token, outcome.reasons, onSupplement)
            // 桥接故障复用未收录版式呈现，原因行单独标注；与「未收录」在状态层已区分。
            is LexiconOutcome.BridgeFault -> NotFoundBody(outcome.token, listOf(outcome.reason), onSupplement)
        }
    }
}

@Composable
private fun FoundBody(
    entry: LexiconEntry,
    queryToken: String,
    onFavoriteChanged: () -> Unit,
) {
    val palette = LocalD20Palette.current
    // 标题行：词头加粗墨色，右侧类型标签（字 / 词 / 典故 / 典章 / 类书）。
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        BasicText(
            text = entry.word,
            style = TextStyle(
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = ComponentTokens.fontSize16,
                color = palette.ink,
            ),
            modifier = Modifier.weight(1f),
        )
        BasicText(
            text = entry.kind,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize10,
                color = palette.gold,
            ),
        )
    }

    if (!entry.phonetic.isNullOrBlank()) {
        BasicText(
            text = entry.phonetic.trim(),
            style = TextStyle(
                fontFamily = InkFonts.composeSansFamily,
                fontSize = ComponentTokens.fontSize10,
                color = palette.muted,
            ),
        )
    }

    entry.senses.forEach { sense ->
        BasicText(
            text = sense,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize13,
                color = palette.muted,
                lineHeight = ComponentTokens.lineHeight19,
            ),
        )
    }

    val detailLines = entry.detail.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    if (detailLines.isNotEmpty()) {
        detailLines.drop(entry.senses.size.coerceAtMost(detailLines.size)).forEach { line ->
            BasicText(
                text = line,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize12,
                    color = palette.muted,
                    lineHeight = ComponentTokens.lineHeight18,
                ),
            )
        }
    }

    // 出典锚：书名 + 行号；内核未给出处时整行隐藏，不占位不猜。
    val anchor = buildList {
        entry.book?.let { add(it) }
        entry.line?.let { add("第 $it 行") }
    }
    if (anchor.isNotEmpty()) {
        BasicText(
            text = "出典 · ${anchor.joinToString(" · ")}",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize10,
                color = palette.muted,
            ),
        )
    }

    if (entry.source.isNotBlank()) {
        BasicText(
            text = "出处 · ${entry.source}",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize10,
                color = palette.muted,
            ),
        )
    }

    // X109：命中条目可主动收藏；重查键用原查询 token（回填 lookup 复现同一结果），
    // 展示词头 / 类型取自命中条目。写库失败不翻转本地态，不伪造已藏。
    // 初始收藏态移到 IO 异步读回：组合期主线程不读 SP，读回前按未收藏占位。
    var faved by remember(queryToken) { mutableStateOf(false) }
    LaunchedEffect(queryToken) {
        faved = withContext(Dispatchers.IO) { InkLexiconStore.isFavorite(queryToken) }
    }
    Row(modifier = Modifier.padding(top = 4.dp)) {
        ActionTextButton(
            label = if (faved) "已收藏" else "收藏",
            onClick = {
                val ok = if (faved) {
                    InkLexiconStore.removeFavorite(queryToken)
                } else {
                    InkLexiconStore.addFavorite(queryToken, entry.word, entry.kind)
                }
                if (ok) {
                    faved = !faved
                    onFavoriteChanged()
                }
            },
        )
    }
}

@Composable
private fun NotFoundBody(
    token: String,
    reasons: List<String>,
    onSupplement: () -> Unit,
) {
    val palette = LocalD20Palette.current
    BasicText(
        text = "未收录「$token」",
        style = TextStyle(
            fontFamily = InkFonts.composeTitleFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = ComponentTokens.fontSize15,
            color = palette.ink,
        ),
    )
    reasons.forEach { reason ->
        BasicText(
            text = "· $reason",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize11,
                color = palette.muted,
                lineHeight = ComponentTokens.lineHeight16,
            ),
        )
    }
    Row(modifier = Modifier.padding(top = 4.dp)) {
        ActionTextButton(label = "去数据馆补齐", onClick = onSupplement)
    }
}

/**
 * X109 历史段：标题 + 清空（非空时）；条目点击按原词重查，行尾单条删除。
 * 三态：读写异常出「暂不可用」；空表出「暂无查典历史」；正常出条目行。
 */
@Composable
private fun LexiconHistorySection(
    history: InkLexiconStore.StoreRead<List<String>>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            D20SectionTitle("历史", modifier = Modifier.weight(1f))
            if (history is InkLexiconStore.StoreRead.Ok && history.items.isNotEmpty()) {
                ActionTextButton(label = "清空", onClick = onClear)
            }
        }
        when (history) {
            is InkLexiconStore.StoreRead.Loading -> GuideText(READING_COPY)
            is InkLexiconStore.StoreRead.Broken -> GuideText("历史暂不可用，稍后再试")
            is InkLexiconStore.StoreRead.Ok -> {
                if (history.items.isEmpty()) {
                    GuideText("暂无查典历史")
                } else {
                    history.items.forEach { token ->
                        Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            InkIconButton(
                                onClick = { onPick(token) },
                                modifier = Modifier.weight(1f),
                            ) {
                                BasicText(
                                    text = token,
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = ComponentTokens.fontSize13,
                                        color = LocalD20Palette.current.ink,
                                    ),
                                )
                            }
                            ActionTextButton(label = "删除", onClick = { onRemove(token) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * X109 收藏段：条目点击按收藏时的 token 重查；行尾取消收藏。
 * 三态：读写异常出「暂不可用」；空表出「暂无收藏条目」；正常出条目行（词头 + 类型标签）。
 */
@Composable
private fun LexiconFavoriteSection(
    favorites: InkLexiconStore.StoreRead<List<InkLexiconStore.Favorite>>,
    onPick: (InkLexiconStore.Favorite) -> Unit,
    onRemove: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        D20SectionTitle("收藏")
        when (favorites) {
            is InkLexiconStore.StoreRead.Loading -> GuideText(READING_COPY)
            is InkLexiconStore.StoreRead.Broken -> GuideText("收藏暂不可用，稍后再试")
            is InkLexiconStore.StoreRead.Ok -> {
                if (favorites.items.isEmpty()) {
                    GuideText("暂无收藏条目")
                } else {
                    favorites.items.forEach { fav ->
                        Row(
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            InkIconButton(
                                onClick = { onPick(fav) },
                                modifier = Modifier.weight(1f),
                            ) {
                                BasicText(
                                    text = fav.label,
                                    style = TextStyle(
                                        fontFamily = InkFonts.composeFamily,
                                        fontSize = ComponentTokens.fontSize13,
                                        color = LocalD20Palette.current.ink,
                                    ),
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                                if (fav.kind.isNotBlank()) {
                                    BasicText(
                                        text = fav.kind,
                                        style = TextStyle(
                                            fontFamily = InkFonts.composeFamily,
                                            fontSize = ComponentTokens.fontSize10,
                                            color = LocalD20Palette.current.gold,
                                        ),
                                    )
                                }
                            }
                            ActionTextButton(label = "取消收藏", onClick = { onRemove(fav.token) })
                        }
                    }
                }
            }
        }
    }
}

/** 次级灰注兜底文案：空表 / 不可用统一走这一行，不出空白槽位。 */
@Composable
private fun GuideText(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = ComponentTokens.fontSize12,
            color = LocalD20Palette.current.muted,
            lineHeight = ComponentTokens.lineHeight18,
        ),
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

/** 引文出处行：已定位才渲染；不可考时不出任何硬标文字（无出处不硬标）。 */
@Composable
internal fun QuoteAttributionRow(outcome: QuoteOutcome, modifier: Modifier = Modifier) {
    val palette = LocalD20Palette.current
    when (outcome) {
        is QuoteOutcome.Located -> {
            val a = outcome.attribution
            val parts = buildList {
                add("《${a.bookTitle}》")
                if (a.volume.isNotBlank()) add(a.volume)
                if (a.chapterLabel.isNotBlank()) add(a.chapterLabel)
                if (a.chapterTitle.isNotBlank()) add(a.chapterTitle)
            }
            BasicText(
                text = "出处 · ${parts.joinToString(" · ")}",
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize10,
                    color = palette.muted,
                ),
                modifier = modifier,
            )
        }
        is QuoteOutcome.Unattributed -> Unit
    }
}

@Composable
private fun ActionTextButton(label: String, onClick: () -> Unit) {
    val palette = LocalD20Palette.current
    InkIconButton(onClick = onClick) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = ComponentTokens.fontSize12,
                color = palette.gold,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }
}
