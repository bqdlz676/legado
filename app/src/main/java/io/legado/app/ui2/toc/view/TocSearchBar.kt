package io.legado.app.ui2.toc.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 目录搜索框：自绘输入框（BasicTextField + BasicText 占位文案）。
 * 输入变化回调 [onChange]；关键词非空时右侧出现清空按钮，点击回调 [onClear]。
 * 本组件只收集关键词，不做匹配；匹配口径在 state 层 [filter]。颜色取自皮肤色板。
 */
@Composable
fun TocSearchBar(
    keyword: String,
    onChange: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .background(Color(spec.palette.paperSunken), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = keyword,
            onValueChange = onChange,
            singleLine = true,
            textStyle = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 15.sp,
            ),
            modifier = Modifier.weight(1f),
            decorationBox = { innerTextField ->
                if (keyword.isEmpty()) {
                    BasicText(
                        text = "搜索章节…",
                        style = TextStyle(
                            color = Color(spec.palette.textTertiary),
                            fontSize = 15.sp,
                        ),
                    )
                }
                innerTextField()
            },
        )
        if (keyword.isNotEmpty()) {
            Box(
                Modifier
                    .clickable(onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                BasicText(
                    text = "✕",
                    style = TextStyle(
                        color = Color(spec.palette.textSecondary),
                        fontSize = 14.sp,
                    ),
                )
            }
        }
    }
}
