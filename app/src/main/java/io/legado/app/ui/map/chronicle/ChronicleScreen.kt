package io.legado.app.ui.map.chronicle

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
import io.legado.app.help.SystemClockPort
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 天象 / 谶兆编年查阅器装配屏（查看 / 对比用途）。
 *
 * 职责很薄：按 [ChronicleTarget] 挂对应面板，或在目标缺失时上屏异常兜底空态；
 * 不重写任何壳层渲染 / 结算逻辑。两个面板各自持有纯 JVM 模型，规则单一源留在 core Host。
 * 颜色 / 字号取既有 token，不在此另造色值。
 */
@Composable
internal fun ChronicleScreen(
    target: ChronicleTarget?,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (target) {
            ChronicleTarget.CHRONICLE -> ChroniclePanel()
            ChronicleTarget.OMEN -> OmenPanel()
            null -> InkEmptyState(
                message = "入口未指定有效查阅面板",
                modifier = Modifier.align(Alignment.Center),
            )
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

/** 编年事件面板：录入事件与年份，对照 core 按年升序排布 / 缺年落末尾 / 拒收去重。 */
@Composable
private fun ChroniclePanel() {
    val model = remember {
        ChronicleModel(ChronicleBridge(SystemClockPort))
    }
    var view by remember { mutableStateOf(model.submitChronicle(ChronicleModel.sampleChronicle())) }
    var idText by remember { mutableStateOf("") }
    var labelText by remember { mutableStateOf("") }
    var yearText by remember { mutableStateOf("") }
    var events by remember { mutableStateOf(ChronicleModel.sampleChronicle()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ComponentTokens.space28),
    ) {
        PanelTitle("编年事件查阅")
        PanelHint("core ChronoscanHost：已知年按年升序，缺年落末尾标 Unknown；空 id / 空标签拒收，同 id 去重。")

        FieldRow(label = "标识", value = idText, placeholder = "事件标识", onChange = { idText = it })
        FieldRow(label = "事件", value = labelText, placeholder = "事件标题", onChange = { labelText = it })
        FieldRow(label = "年份", value = yearText, placeholder = "整数年，公元前记负数", onChange = { yearText = it })
        ActionRow(label = "加入事件") {
            if (idText.isNotBlank() || labelText.isNotBlank()) {
                events = events + ChronicleEventInput(idText, labelText, yearText)
                idText = ""
                labelText = ""
                yearText = ""
            }
        }
        ActionRow(label = "排布编年") {
            view = model.submitChronicle(events)
        }
        ActionRow(label = "复位") {
            events = emptyList()
            view = model.submitChronicle(emptyList())
        }

        Spacer(Modifier.height(12.dp))
        view.reason?.let { ReasonLine(it) }
        view.rows.forEach { row ->
            BasicText(
                text = "${row.yearLabel}　${row.label}",
                style = PanelText,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (view.rows.isEmpty() && view.reason == null) {
            InkEmptyState(message = "暂无编年事件", modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

/** 谶异象面板：录入段落，对照 core 征兆词命中、类别与可信度分。 */
@Composable
private fun OmenPanel() {
    val model = remember {
        ChronicleModel(ChronicleBridge(SystemClockPort))
    }
    var view by remember { mutableStateOf(model.analyzeOmen(ChronicleModel.sampleOmenText())) }
    var text by remember { mutableStateOf(ChronicleModel.sampleOmenText()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ComponentTokens.space28),
    ) {
        PanelTitle("谶兆异象查阅")
        PanelHint("core OmenreadHost：按内置征兆词表扫命中，记类别与可信度（0–100）；重叠命中贪心消解，词表缺失落 Failed。")

        FieldRow(label = "段落", value = text, placeholder = "录入含天象征兆的段落", onChange = { text = it })
        ActionRow(label = "识别异象") {
            view = model.analyzeOmen(text)
        }
        ActionRow(label = "复位") {
            text = ""
            view = model.analyzeOmen("")
        }

        Spacer(Modifier.height(12.dp))
        view.reason?.let { ReasonLine(it) }
        view.rows.forEach { row ->
            BasicText(
                text = "${row.lemma}（${row.category}）　可信度 ${row.confidence}　偏移 ${row.start}–${row.end}",
                style = PanelText,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (view.rows.isEmpty() && view.reason == null) {
            InkEmptyState(message = "本段未命中征兆词", modifier = Modifier.padding(vertical = 16.dp))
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
    BasicText(
        text = text,
        style = PanelHintStyle,
        modifier = Modifier.padding(bottom = 12.dp),
    )
}

@Composable
private fun ReasonLine(text: String) {
    BasicText(
        text = "状态：$text",
        style = TextStyle(
            color = ComponentTokens.brandCopper,
            fontSize = 13.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

@Composable
private fun FieldRow(
    label: String,
    value: String,
    placeholder: String,
    onChange: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text = "$label：", style = PanelHintStyle)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = PanelText,
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    BasicText(placeholder, style = PanelHintStyle)
                }
                inner()
            },
        )
    }
}

@Composable
private fun ActionRow(label: String, onAction: () -> Unit) {
    BasicText(
        text = label,
        style = TextStyle(
            color = ComponentTokens.colorLink,
            fontSize = 14.sp,
            fontFamily = InkFonts.composeFamily,
        ),
        modifier = Modifier
            .padding(vertical = 6.dp)
            .pointerInput(Unit) {
                detectTapGestures { onAction() }
            },
    )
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
