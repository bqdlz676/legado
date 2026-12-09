package io.legado.app.ui.map.projroute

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.port.ClockPort
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 地图投影 / 巡游路径查看器装配屏（查看 / 对比用途）。
 *
 * 职责很薄：按 [ProjRouteTarget] 挂对应面板，或在目标缺失时上屏异常兜底空态；
 * 不重写任何壳层渲染 / 结算逻辑。两个面板各自持有纯 JVM 模型，规则单一源留在 core Host。
 * 颜色 / 字号取既有 token，不在此另造色值。
 */
@Composable
internal fun ProjRouteScreen(
    target: ProjRouteTarget?,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        when (target) {
            ProjRouteTarget.PROJ -> ProjPanel()
            ProjRouteTarget.ROUTE -> RoutePanel()
            null -> InkEmptyState(
                message = "入口未指定有效查看面板",
                modifier = Modifier.align(Alignment.Center),
            )
        }

        BasicText(
            text = "←",
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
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

/** 投影换算面板：经纬 ↔ 世界像素正反算对照 core MercprojHost。 */
@Composable
private fun ProjPanel() {
    val model = remember {
        ProjRouteModel(ProjRouteBridge(ClockPort { System.currentTimeMillis() }))
    }
    var fwdView by remember { mutableStateOf(model.forward("116.4", "39.9", "2")) }
    var backView by remember { mutableStateOf(model.back("512", "512", "2")) }
    var lonText by remember { mutableStateOf("116.4") }
    var latText by remember { mutableStateOf("39.9") }
    var zoomText by remember { mutableStateOf("2") }
    var xText by remember { mutableStateOf("512") }
    var yText by remember { mutableStateOf("512") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
    ) {
        PanelTitle("墨卡托投影换算")
        PanelHint("core MercprojHost：Web Mercator 正反算；经度 [-180,180]、纬度 [-85,85]，缩放档 0–20，越界落 Failed，高纬降级。")

        FieldRow(label = "经度", value = lonText, placeholder = "十进制度", onChange = { lonText = it })
        FieldRow(label = "纬度", value = latText, placeholder = "十进制度", onChange = { latText = it })
        FieldRow(label = "缩放档", value = zoomText, placeholder = "0–20", onChange = { zoomText = it })
        ActionRow(label = "正算 经纬 → 像素") {
            fwdView = model.forward(lonText, latText, zoomText)
        }
        ProjResultLine(fwdView, fwd = true)

        Spacer(Modifier.height(12.dp))
        FieldRow(label = "像素 x", value = xText, placeholder = "世界像素", onChange = { xText = it })
        FieldRow(label = "像素 y", value = yText, placeholder = "世界像素", onChange = { yText = it })
        ActionRow(label = "反算 像素 → 经纬") {
            backView = model.back(xText, yText, zoomText)
        }
        ProjResultLine(backView, fwd = false)
    }
}

/** 巡游路径面板：航点成线、游标前进与缩放钳制对照 core MapRouteHost。 */
@Composable
private fun RoutePanel() {
    val model = remember {
        ProjRouteModel(ProjRouteBridge(ClockPort { System.currentTimeMillis() }))
    }
    var view by remember { mutableStateOf(model.loadRoute(ProjRouteModel.sampleRoute())) }
    var idText by remember { mutableStateOf("") }
    var xText by remember { mutableStateOf("") }
    var yText by remember { mutableStateOf("") }
    var waypoints by remember { mutableStateOf(ProjRouteModel.sampleRoute()) }
    var zoomText by remember { mutableStateOf("1.0") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
    ) {
        PanelTitle("巡游路径")
        PanelHint("core MapRouteHost：归一化坐标 [0,1] 越界丢弃，同 id 去重；不足两点成线为空；游标逐点前进，缩放钳在 [0.3,4.0]。")

        FieldRow(label = "航点", value = idText, placeholder = "标识", onChange = { idText = it })
        FieldRow(label = "x", value = xText, placeholder = "0–1", onChange = { xText = it })
        FieldRow(label = "y", value = yText, placeholder = "0–1", onChange = { yText = it })
        ActionRow(label = "加入航点") {
            if (idText.isNotBlank()) {
                waypoints = waypoints + RouteInput(idText, xText, yText)
                idText = ""
                xText = ""
                yText = ""
            }
        }
        ActionRow(label = "装载路线") {
            view = model.loadRoute(waypoints)
        }
        ActionRow(label = "前进下一程") {
            view = model.advance()
        }
        FieldRow(label = "缩放", value = zoomText, placeholder = "0.3–4.0", onChange = { zoomText = it })
        ActionRow(label = "设置缩放") {
            view = model.setZoom(zoomText)
        }

        Spacer(Modifier.height(12.dp))
        view.reason?.let { ReasonLine(it) }
        view.rows.forEachIndexed { index, row ->
            BasicText(
                text = "${if (index == view.cursor) "▶" else "　"} ${row.id}　x ${row.x}　y ${row.y}",
                style = PanelText,
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
        if (view.rows.isEmpty() && view.reason == null) {
            InkEmptyState(message = "暂无巡游航点", modifier = Modifier.padding(vertical = 16.dp))
        }
    }
}

@Composable
private fun ProjResultLine(view: ProjView, fwd: Boolean) {
    view.reason?.let { ReasonLine(it) }
    val text = if (fwd) {
        "世界像素　x ${view.x}　y ${view.y}"
    } else {
        "微度经纬　经度 ${view.lonMicro}　纬度 ${view.latMicro}"
    }
    BasicText(
        text = text,
        style = PanelText,
        modifier = Modifier.padding(vertical = 2.dp),
    )
}

@Composable
private fun PanelTitle(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            color = ComponentTokens.textPrimary,
            fontSize = 18.sp,
            fontFamily = FontFamily.Serif,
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
            fontFamily = FontFamily.Serif,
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
            fontFamily = FontFamily.Serif,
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
        fontFamily = FontFamily.Serif,
    )

private val PanelHintStyle: TextStyle
    @Composable get() = TextStyle(
        color = ComponentTokens.textTertiary,
        fontSize = 13.sp,
        fontFamily = FontFamily.Serif,
    )
