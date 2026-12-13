package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.poem.DailyPoemProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 书架「每日一诗」卡片（Y-04 三项之一）。
 *
 * 〔为什么挂书架槽〕每日一诗是日常复访抓手，放在书架页眉之下、书卷栅格之上，首屏可见；
 * 发现页 / 设置页不另开入口，避免同一功能多处分发。
 *
 * 〔缺数据确定性表现〕首帧先用 [DailyPoemProvider.fallback] 兜底诗占位，不在首帧空卡；
 * 后台 IO 线程解析语料，成功回填当日诗，失败 / 缺件 / 解析异常仍停留在兜底诗，不空白、不留待办。
 * 作者 / 朝代在语料里缺校订时对应行整行隐藏，不留空标签。
 */
@Composable
fun DailyPoemCard(modifier: Modifier = Modifier) {
    var poem by remember { mutableStateOf(DailyPoemProvider.fallback()) }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { DailyPoemProvider.today() }
        poem = loaded
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ShelfTokens.CARD_RADIUS_DP.dp))
            .background(ShelfTokens.bgSurface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(12.dp)
                    .background(ShelfTokens.brandGold, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = "每日一诗",
                style = TextStyle(
                    color = ShelfTokens.brandCopper,
                    fontSize = 12.sp,
                    fontFamily = ShelfTokens.serifBody,
                    letterSpacing = 2.sp,
                ),
            )
            Spacer(Modifier.weight(1f))
            if (poem.dynasty.isNotBlank()) {
                BasicText(
                    text = poem.dynasty,
                    style = TextStyle(
                        color = ShelfTokens.textTertiary,
                        fontSize = 11.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                )
            }
        }
        BasicText(
            text = poem.title,
            style = TextStyle(
                color = ShelfTokens.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = ShelfTokens.serifTitle,
            ),
        )
        BasicText(
            text = poem.body,
            style = TextStyle(
                color = ShelfTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = ShelfTokens.serifBody,
                lineHeight = 22.sp,
            ),
        )
        if (poem.author.isNotBlank()) {
            BasicText(
                text = "${poem.author} 撰",
                style = TextStyle(
                    color = ShelfTokens.textTertiary,
                    fontSize = 11.sp,
                    fontFamily = ShelfTokens.serifBody,
                ),
            )
        }
        // 局部级失败：语料缺件回落到内置备用篇（fromAsset=false），主体书架栅格仍可用，
        // 按裁定 §二.5 落 96dp 提示块，不弹整页大卡。
        if (!poem.fromAsset) {
            ShelfLocalFailureHint(message = "备用篇 · 诗卷语料暂缺")
        }
    }
}
