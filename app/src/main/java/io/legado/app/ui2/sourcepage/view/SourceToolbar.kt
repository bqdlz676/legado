package io.legado.app.ui2.sourcepage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.sourcepage.state.SourceFilterMode

/**
 * 书源管理页工具条：搜索框 + 筛选三态胶囊 +「导入书源」按钮。
 * 受控输入态与筛选档位都由上层持有，本件只画控件与回调出口；颜色全取皮肤色板。
 *
 * - [query] 当前搜索串，改字回调 [onQuery]；
 * - [mode] 当前筛选档，点胶囊回调 [onModeChange]；
 * - [onImport] 点「导入书源」回调，由上层打开规则文件 / 链接导入流程。
 */
@Composable
fun SourceToolbar(
    query: String,
    onQuery: (String) -> Unit,
    mode: SourceFilterMode,
    onModeChange: (SourceFilterMode) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SearchField(query = query, onQuery = onQuery, modifier = Modifier.weight(1f))
        SourceFilterMode.entries.forEach { candidate ->
            FilterCapsule(
                label = labelOf(candidate),
                selected = candidate == mode,
                onClick = { onModeChange(candidate) },
            )
        }
        ImportButton(onImport = onImport)
    }
}

/** 搜索框：凹陷纸面 + 细墨边；占位词「搜索书源…」。 */
@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier = modifier
            .background(Color(spec.palette.paperSunken), CircleShape)
            .border(1.dp, Color(spec.palette.strokeHairline), CircleShape)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 15.sp,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            decorationBox = { inner ->
                if (query.isEmpty()) {
                    BasicText(
                        text = "搜索书源…",
                        style = TextStyle(
                            color = Color(spec.palette.textTertiary),
                            fontSize = 15.sp,
                        ),
                    )
                }
                inner()
            },
        )
    }
}

/** 筛选胶囊：选中描金边 + 金字，未选中凹陷纸面 + 次墨色。 */
@Composable
private fun FilterCapsule(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val spec = LocalSkin.current
    val background = if (selected) {
        Color(spec.palette.paperRaised)
    } else {
        Color(spec.palette.paperSunken)
    }
    val textColor = if (selected) {
        Color(spec.palette.gold1)
    } else {
        Color(spec.palette.textSecondary)
    }
    Row(
        Modifier
            .background(background, CircleShape)
            .border(
                1.dp,
                if (selected) Color(spec.palette.gold1) else Color(spec.palette.strokeHairline),
                CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        BasicText(text = label, style = TextStyle(color = textColor, fontSize = 12.sp))
    }
}

/** 导入书源按钮：描金细边浮起纸面；点击回调上层导入流程。 */
@Composable
private fun ImportButton(onImport: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .background(Color(spec.palette.paperRaised), CircleShape)
            .border(1.dp, Color(spec.palette.gold1), CircleShape)
            .clickable(onClick = onImport)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        BasicText(
            text = "导入书源",
            style = TextStyle(color = Color(spec.palette.gold1), fontSize = 13.sp),
        )
    }
}

/** 三档胶囊展示名。 */
private fun labelOf(mode: SourceFilterMode): String = when (mode) {
    SourceFilterMode.Enabled -> "启用中"
    SourceFilterMode.Disabled -> "已停用"
    SourceFilterMode.All -> "全部"
}
