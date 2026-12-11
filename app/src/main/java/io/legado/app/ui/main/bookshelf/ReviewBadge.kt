package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.study.ReviewReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 书架复习微标（Y-04 复习提醒的首页落点）。
 *
 * 〔为什么放书架页眉〕复习提醒需要一个常驻可见的轻量落点；底栏角标既有的是未读数口径，
 * 不复用、不挤占，微标单独挂在书架页眉册数旁，点击行为归后续批次，本件只做计数展示。
 *
 * 〔缺数据确定性表现〕
 *  - 开关关闭（[ReviewReminder.isEnabled] = false）：整体不渲染，不留空槽；
 *  - 无阅读记录 / 表异常：[ReviewReminder.dueCount] 兜底返 0，微标显示「待复习 0」，不崩、不空白；
 *  - 计数在 IO 线程算，首帧不阻塞主线程。
 */
@Composable
fun ReviewBadge(modifier: Modifier = Modifier) {
    // 开关关闭时整条隐藏；开关是偏好同步值，首帧读一次即可，变化后回到书架槽重组会再读。
    if (!ReviewReminder.isEnabled()) return
    var count by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        count = withContext(Dispatchers.IO) { ReviewReminder.dueCount() }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .background(
                    if (count > 0) ShelfTokens.brandGold else ShelfTokens.textTertiary,
                    RoundedCornerShape(50),
                ),
        )
        // 4dp：金点与「待复习 N」的行内基线微距；点是有色标记，不是独立元素，拉开会让标签脱组。
        Spacer(Modifier.width(4.dp))
        BasicText(
            text = "待复习 $count",
            style = androidx.compose.ui.text.TextStyle(
                color = ShelfTokens.textTertiaryReadable,
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }
}
