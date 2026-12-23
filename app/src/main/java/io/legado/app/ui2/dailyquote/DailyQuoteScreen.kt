package io.legado.app.ui2.dailyquote

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui2.skin.compose.LocalSkin
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 每日一句半屏 Sheet：当日句竖排 + 出处横排 + 收藏按钮 + 历史日历。
 *
 * 颜色全部取自 [LocalSkin] 色板；字号按规格：诗句 22sp 墨色居中，出处 12sp 石青。
 * 数据 / 收藏读写归 [DailyQuoteRepository]，本屏只持有展示态。
 */
@Composable
fun DailyQuoteScreen(
    initialDay: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val quotes = remember { DailyQuoteRepository.allQuotes() }
    var selectedDay by remember { mutableStateOf(initialDay ?: todayDayLabel()) }
    var showHistory by remember { mutableStateOf(false) }
    var favoriteDays by remember { mutableStateOf(DailyQuoteRepository.favoriteDays()) }

    val quote = quotes.firstOrNull { it.day == selectedDay }
        ?: DailyQuoteRepository.quoteForDay(selectedDay)

    Column(
        modifier
            .fillMaxSize()
            .background(Color(spec.palette.paperBase)),
    ) {
        DailyQuoteTopBar(
            showHistory = showHistory,
            onHistoryToggle = { showHistory = !showHistory },
            onBack = onBack,
        )
        if (showHistory) {
            HistoryList(
                quotes = quotes,
                selectedDay = selectedDay,
                onPick = { day ->
                    selectedDay = day
                    showHistory = false
                },
            )
        } else if (quote == null) {
            EmptyQuote()
        } else {
            QuoteContent(
                quote = quote,
                favorited = favoriteDays.contains(quote.day),
                onToggleFavorite = {
                    favoriteDays = DailyQuoteRepository.toggleFavorite(quote.day)
                },
            )
        }
    }
}

/** 顶栏：返回箭头 + 标题 + 右上历史 / 今日切换。 */
@Composable
private fun DailyQuoteTopBar(
    showHistory: Boolean,
    onHistoryToggle: () -> Unit,
    onBack: () -> Unit,
) {
    val spec = LocalSkin.current
    // W8：顶栏 / 按钮 / 空态文案全部收口资源，英文与其余语言环境不再露出中文硬串。
    val titleText = stringResource(if (showHistory) R.string.daily_quote_history else R.string.daily_quote_title)
    val historyLabel = stringResource(R.string.daily_quote_history)
    val todayLabel = stringResource(R.string.daily_quote_today)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BackButton(onBack = onBack)
        BasicText(
            text = titleText,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontWeight = FontWeight(spec.type.displayWeight),
                fontSize = 12.sp,
            ),
        )
        Box(
            Modifier
                .semantics { contentDescription = historyLabel }
                .clickable(onClick = onHistoryToggle)
                .padding(12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (showHistory) todayLabel else historyLabel,
                style = TextStyle(color = Color(spec.palette.accent), fontSize = 12.sp),
            )
        }
    }
}

/** 当日句主体：竖排诗句 → 横排出处 → 收藏按钮 → 底部小字。 */
@Composable
private fun QuoteContent(
    quote: DailyQuote,
    favorited: Boolean,
    onToggleFavorite: () -> Unit,
) {
    val spec = LocalSkin.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            quote.text.forEach { ch ->
                BasicText(
                    text = ch.toString(),
                    style = TextStyle(
                        color = Color(spec.palette.textPrimary),
                        fontSize = 22.sp,
                        fontWeight = FontWeight(spec.type.displayWeight),
                    ),
                )
            }
        }
        val sourceLine = buildString {
            append(quote.source)
            if (quote.author.isNotBlank()) {
                append(" · ")
                append(quote.author)
            }
        }
        if (sourceLine.isNotBlank()) {
            BasicText(
                text = sourceLine,
                style = TextStyle(color = Color(spec.palette.info), fontSize = 12.sp),
            )
        }
        FavoriteButton(favorited = favorited, onClick = onToggleFavorite)
        Spacer(Modifier.weight(1f))
        BasicText(
            text = stringResource(R.string.daily_quote_see_tomorrow),
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
        )
        Spacer(Modifier.height(16.dp))
    }
}

/** 收藏按钮：暖金描边；收藏态填实心金，文字随底色翻转。 */
@Composable
private fun FavoriteButton(favorited: Boolean, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val favoriteLabel = stringResource(R.string.favorite)
    val favoritedLabel = stringResource(R.string.daily_quote_favorited)
    val gold = Color(spec.palette.gold1)
    val background = if (favorited) gold else Color.Transparent
    val foreground = if (favorited) Color(spec.palette.paperBase) else gold
    Box(
        Modifier
            .semantics { contentDescription = favoriteLabel }
            .clickable(onClick = onClick)
            .background(background, RoundedCornerShape(10.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = if (favorited) favoritedLabel else favoriteLabel,
            style = TextStyle(color = foreground, fontSize = 12.sp),
        )
    }
}

/** 历史日历：竖向滚动列表按日排列，点一天回那句话。 */
@Composable
private fun HistoryList(
    quotes: List<DailyQuote>,
    selectedDay: String,
    onPick: (String) -> Unit,
) {
    val spec = LocalSkin.current
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        items(quotes, key = { it.day }) { item ->
            val selected = item.day == selectedDay
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(item.day) }
                    .background(
                        if (selected) Color(spec.palette.surfaceOverlay) else Color.Transparent,
                        RoundedCornerShape(10.dp),
                    )
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = item.day,
                    style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
                )
                Column {
                    BasicText(
                        text = item.text,
                        style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 12.sp),
                    )
                    if (item.source.isNotBlank()) {
                        BasicText(
                            text = item.source,
                            style = TextStyle(
                                color = Color(spec.palette.textTertiary),
                                fontSize = 12.sp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 清单为空兜底态：不留白、不崩。 */
@Composable
private fun EmptyQuote() {
    val spec = LocalSkin.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            text = stringResource(R.string.daily_quote_empty),
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
        )
    }
}

/** 返回箭头：线稿朝左尖角，口径同数据馆顶栏。 */
@Composable
private fun BackButton(onBack: () -> Unit) {
    val spec = LocalSkin.current
    val stroke = Color(spec.palette.strokeStrong)
    val backLabel = stringResource(R.string.back)
    Box(
        Modifier
            .size(28.dp)
            .semantics { contentDescription = backLabel }
            .clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val arm = size.height * 0.32f
            drawLine(
                color = stroke,
                start = Offset(center.x + arm, center.y - arm),
                end = Offset(center.x - arm, center.y),
                strokeWidth = 1.2.dp.toPx(),
            )
            drawLine(
                color = stroke,
                start = Offset(center.x - arm, center.y),
                end = Offset(center.x + arm, center.y + arm),
                strokeWidth = 1.2.dp.toPx(),
            )
        }
    }
}

private fun todayDayLabel(): String =
    LocalDate.now(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MM-dd"))
