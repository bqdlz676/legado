package io.legado.app.ui.map.inspect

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
import io.legado.app.core.host.battleloss.Verdict
import io.legado.app.help.SystemClockPort
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 星图天象与战役域对照面板装配屏（查看 / 对比用途）。
 *
 * 职责很薄：按 [AstroInspectTarget] 挂对应面板，或在目标缺失时上屏异常兜底空态；
 * 不重写任何壳层渲染 / 结算逻辑。三个面板各自持有纯 JVM 模型，规则单一源留在 core Host。
 * 颜色 / 字号取既有 token，不在此另造色值。
 */
@Composable
internal fun AstroInspectScreen(
    target: AstroInspectTarget?,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (target) {
            AstroInspectTarget.MARK -> MarkInspectPanel()
            AstroInspectTarget.LOSS -> LossInspectPanel()
            AstroInspectTarget.RANK -> RankInspectPanel()
            null -> InkEmptyState(
                message = "入口未指定有效对照面板",
                modifier = Modifier.align(Alignment.Center),
            )
        }

        BasicText(
            text = "←",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 18.sp,
                fontFamily = InkFonts.composeTitleFamily,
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

/** 星等外观对照面板：录入星标星等，对照 core 半径档 / 透明度档 / 可见性（6.5 等阈值）。 */
@Composable
private fun MarkInspectPanel() {
    val model = remember { MarkInspectModel() }
    var view by remember { mutableStateOf(model.reset()) }
    var idText by remember { mutableStateOf("") }
    var magText by remember { mutableStateOf("") }
    var stars by remember { mutableStateOf(MarkInspectModel.sample()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
    ) {
        PanelTitle("星等外观对照")
        PanelHint("core AstromarkHost：星等 → 半径档 / 透明度档 / 可见性；暗于 6.5 等不可见。与地球仪壳层直径 px 插值口径不同，仅作对照。")

        FieldRow(label = "星标", value = idText, placeholder = "标识", onChange = { idText = it })
        FieldRow(label = "星等", value = magText, placeholder = "如 3.5", onChange = { magText = it })
        ActionRow(label = "加入对照") {
            if (idText.isNotBlank() || magText.isNotBlank()) {
                stars = stars + StarInput(idText, magText)
                idText = ""
                magText = ""
            }
        }
        ActionRow(label = "提交映射") {
            view = model.submit(stars)
        }
        ActionRow(label = "复位") {
            view = model.reset()
        }

        Spacer(Modifier.height(12.dp))
        view.reason?.let { ReasonLine(it) }
        view.rows.forEach { row ->
            BasicText(
                text = "${row.id}  ${row.magTenths / 10.0}等  半径 ${row.radius}  透明度 ${row.opacity}  ${if (row.visible) "可见" else "不可见"}",
                style = PanelText,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (view.rows.isEmpty() && view.reason == null) {
            InkEmptyState(message = "暂无对照条目", modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

/** 战损推演面板：录入双方兵力 / 战力系数，对照 core 平方律胜方余量与败方归零。 */
@Composable
private fun LossInspectPanel() {
    val model = remember { LossInspectModel(LossInspectBridge(SystemClockPort)) }
    var view by remember { mutableStateOf(LossInspectView(null, null, null, 0.0, 0.0, 0, 0, 0)) }
    var aForce by remember { mutableStateOf(LossInspectModel.sample().aForceText) }
    var bForce by remember { mutableStateOf(LossInspectModel.sample().bForceText) }
    var aPower by remember { mutableStateOf(LossInspectModel.sample().aPowerText) }
    var bPower by remember { mutableStateOf(LossInspectModel.sample().bPowerText) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
    ) {
        PanelTitle("战损推演")
        PanelHint("core BattlelossHost：兰彻斯特平方律，胜方开方余量、败方归零。与既有 CombatResolver 损耗池分摊口径不同，互不替换。")

        FieldRow(label = "甲方兵力", value = aForce, placeholder = "整数", onChange = { aForce = it })
        FieldRow(label = "乙方兵力", value = bForce, placeholder = "整数", onChange = { bForce = it })
        FieldRow(label = "甲方战力", value = aPower, placeholder = "正数", onChange = { aPower = it })
        FieldRow(label = "乙方战力", value = bPower, placeholder = "正数", onChange = { bPower = it })
        ActionRow(label = "推演") {
            view = model.estimate(LossInput(aForce, bForce, aPower, bPower))
        }
        ActionRow(label = "复位") {
            view = LossInspectView(null, null, null, 0.0, 0.0, 0, 0, 0)
        }

        Spacer(Modifier.height(12.dp))
        view.reason?.let { ReasonLine(it) }
        view.verdict?.let { verdict ->
            BasicText(
                text = "判定：${verdictLabel(verdict)}；甲余 ${fmt(view.aRemaining)}，乙余 ${fmt(view.bRemaining)}",
                style = PanelText,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}

/** 战功榜面板：录入斩获 / 支援 / 存活，对照 core 加权排序、同分破平、上限 32 行。 */
@Composable
private fun RankInspectPanel() {
    val model = remember { RankInspectModel(RankInspectBridge(SystemClockPort)) }
    var view by remember { mutableStateOf(RankInspectView(null, null, emptyList(), 0, 0, 0, 0)) }
    var idText by remember { mutableStateOf("") }
    var killsText by remember { mutableStateOf("") }
    var assistsText by remember { mutableStateOf("") }
    var survivedText by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf(RankInspectModel.sample()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
    ) {
        PanelTitle("战功榜")
        PanelHint("core BattlerankHost：斩获 ×3.0 + 支援 ×1.0 + 存活 ×2.0；同分先比存活、再比斩获、最后标识升序；上限 32 行。")

        FieldRow(label = "单位", value = idText, placeholder = "标识", onChange = { idText = it })
        FieldRow(label = "斩获", value = killsText, placeholder = "整数", onChange = { killsText = it })
        FieldRow(label = "支援", value = assistsText, placeholder = "整数", onChange = { assistsText = it })
        FieldRow(label = "存活", value = survivedText, placeholder = "整数", onChange = { survivedText = it })
        ActionRow(label = "加入记录") {
            if (idText.isNotBlank()) {
                entries = entries + RankEntryInput(idText, killsText, assistsText, survivedText)
                idText = ""
                killsText = ""
                assistsText = ""
                survivedText = ""
            }
        }
        ActionRow(label = "排序") {
            view = model.rank(entries)
        }

        Spacer(Modifier.height(12.dp))
        view.reason?.let { ReasonLine(it) }
        view.rows.forEach { row ->
            BasicText(
                text = "#${row.rank}  ${row.id}  分 ${fmt(row.score)}（斩获 ${row.kills} / 支援 ${row.assists} / 存活 ${row.survived}）",
                style = PanelText,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (view.clipped > 0) {
            BasicText(
                text = "已截断：超出上限 ${view.clipped} 行（全量 ${view.total} 行）",
                style = PanelHintStyle,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (view.rows.isEmpty() && view.reason == null) {
            InkEmptyState(message = "暂无排名记录", modifier = Modifier.padding(vertical = 16.dp))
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

private fun verdictLabel(verdict: Verdict): String = when (verdict) {
    Verdict.AWon -> "甲胜"
    Verdict.BWon -> "乙胜"
    Verdict.Draw -> "势均力敌"
}

private fun fmt(value: Double): String = String.format("%.2f", value)
