package io.legado.app.ui.skin.spec

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 装帧规格展览装配屏（只读用途）。
 *
 * 职责很薄：挂纯 JVM [SpecBookModel]，按 [SpecFamily] 分组回显 core 快照；搜索过滤、
 * 空态 / 异常态文案由模型收口。本屏不重写任何皮肤渲染 / 度量规则，规则单一源留在 core Host。
 */
@Composable
internal fun SpecBookScreen(onBack: () -> Unit) {
    val model = remember { SpecBookModel() }
    var query by remember { mutableStateOf("") }
    val view = model.search(query)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
        ) {
            PanelTitle("装帧规格")
            PanelHint("core 皮肤装饰几何 Host 只读展览：尺寸 / 比率 / 角度 / 间距 / 孔位等快照回读自 core，仅作对照，不替换既有皮肤渲染口径。")

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(text = "搜索：", style = PanelHintStyle)
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = PanelText,
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            BasicText("规格名 / 族名 / Host 类名", style = PanelHintStyle)
                        }
                        inner()
                    },
                )
            }

            Spacer(Modifier.height(12.dp))

            val reason = view.emptyReason
            if (reason != null) {
                InkEmptyState(message = reason, modifier = Modifier.padding(vertical = 16.dp))
            } else {
                SpecFamily.entries.forEach { family ->
                    val rows = view.entries.filter { it.familyId == family.id }
                    if (rows.isNotEmpty()) {
                        FamilyHeader(family.label)
                        rows.forEach { entry -> EntryCard(entry) }
                    }
                }
            }
        }

        BasicText(
            text = "←",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 18.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .pointerInput(Unit) {
                    detectTapGestures { onBack() }
                },
        )
    }
}

/** 规格族分组头。 */
@Composable
private fun FamilyHeader(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.brandCopper,
            fontSize = 15.sp,
            fontFamily = InkFonts.composeTitleFamily,
        ),
        modifier = Modifier.padding(top = 16.dp, bottom = 6.dp),
    )
}

/** 单个 core Host 规格卡片：条目名 + Host 类名 + 状态 + 参数行。 */
@Composable
private fun EntryCard(entry: SpecEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = entry.label,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            BasicText(
                text = "  · ${entry.hostName} · ${entry.stage}",
                style = PanelHintStyle,
            )
        }
        entry.rows.forEach { row ->
            BasicText(
                text = "${row.label}：${row.value}",
                style = PanelText,
                modifier = Modifier.padding(start = 12.dp, top = 1.dp, bottom = 1.dp),
            )
        }
        entry.reason?.let {
            BasicText(
                text = "状态：$it",
                style = TextStyle(
                    color = ComponentTokens.brandCopper,
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
            )
        }
    }
}

@Composable
private fun PanelTitle(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textPrimary,
            fontSize = 18.sp,
            fontFamily = InkFonts.composeTitleFamily,
        ),
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun PanelHint(text: String) {
    BasicText(text = text, style = PanelHintStyle, modifier = Modifier.padding(bottom = 12.dp))
}

private val PanelText: TextStyle
    @Composable get() = TextStyle(
        color = ComponentTokens.textPrimary,
        fontSize = 15.sp,
        fontFamily = InkFonts.composeFamily,
    )

private val PanelHintStyle: TextStyle
    @Composable get() = TextStyle(
        color = ComponentTokens.textTertiary,
        fontSize = 13.sp,
        fontFamily = InkFonts.composeFamily,
    )
