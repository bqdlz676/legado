package io.legado.app.ui2.shelfpage.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass

/**
 * 断网横幅：专门文案 + 重试触点 + 已缓存说明。断网态不与普通错误共用一套文案，
 * 也不允许只提示离线不给出路；缓存说明明确「已缓存书籍仍可阅读」。
 */
@Composable
fun ShelfOfflineNotice(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Column(
        modifier
            .frostedGlass(cornerRadius = 16.dp)
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = "当前断网",
            style = TextStyle(
                color = Color(spec.palette.warn),
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
        BasicText(
            text = "书架仅展示已缓存书籍，联网后会自动同步更新；已缓存的书仍可正常阅读。",
            style = TextStyle(color = Color(spec.palette.textSecondary)),
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .background(Color(spec.palette.accent))
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .clickable(onClick = onRetry),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "重试连接",
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
        }
    }
}
