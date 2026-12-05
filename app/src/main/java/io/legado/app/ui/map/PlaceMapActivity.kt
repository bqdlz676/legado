package io.legado.app.ui.map

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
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
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.map.shell.MapEntryRequest
import io.legado.app.ui.map.shell.MapLayer
import io.legado.app.ui.map.shell.MapRegion
import io.legado.app.ui.map.shell.MapShellCatalog
import io.legado.app.ui.map.shell.MapShellState
import io.legado.app.ui.map.shell.MapEntrySource
import io.legado.app.ui.map.shell.MapViewMode
import io.legado.app.ui.map.shell.resetToModern
import io.legado.app.ui.map.shell.resolveEntry
import io.legado.app.ui.map.shell.setEra
import io.legado.app.ui.map.shell.switchRegion
import io.legado.app.ui.map.shell.switchView
import io.legado.app.ui.map.shell.toggleLayer
import kotlin.math.roundToInt

/**
 * D17 地图统一壳宿主（规格：`docs/问题清单.md` D17 段，行 150）。
 *
 * 一个 Activity 挂两套地域视图：中国模式（2D 地图 + 3D 沙盘）共用 18 朝代图层；
 * 世界模式（2D 世界地图 + 3D 地球仪）挂 5 时段滑条。右上角 🌐 在中国 ↔ 世界之间切换；
 * 壳状态与流转全部走纯 JVM [MapShellState] / [MapShellCatalog] / [resolveEntry]，
 * 本类只负责把 Intent extras 装配成 [MapEntryRequest]，再把壳态绑到 Compose 界面上。
 *
 * 职责边界：本壳只提供入口到视图的路由与壳态装配；行迹线坐标归 D18，党史多边形 /
 * phase 归 D19，战役档案归战役卡入口本身。2D Leaflet / 3D 沙盘 / 3D 地球仪的真实渲染
 * 后端由既有 `ui/map/sandbox`、`ui/map/globe` 切片接入，当前视口为壳态占位画板。
 */
class PlaceMapActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val request = MapEntryRequest(
            source = intent.getStringExtra(EXTRA_SOURCE)?.let { raw ->
                runCatching { MapEntrySource.valueOf(raw) }.getOrNull()
            } ?: MapEntrySource.PLACE_BUBBLE,
            placeName = intent.getStringExtra(EXTRA_PLACE_NAME)
                ?: intent.getStringExtra(LEGACY_NAME),
            campaignId = intent.getStringExtra(EXTRA_CAMPAIGN_ID)
                ?: intent.getStringExtra(LEGACY_CAMPAIGN),
            world = intent.getBooleanExtra(EXTRA_WORLD, false),
        )
        val initialState = resolveEntry(request)

        setContent {
            PlaceMapShellHost(initialState = initialState, onBack = { finish() })
        }
    }

    companion object {
        /** 入口源（[MapEntrySource] 枚举名）；缺省按阅读页地名气泡兜底。 */
        const val EXTRA_SOURCE: String = "entrySource"

        /** 聚焦地名（气泡 / 行迹 / 本书地理 / 底栏地名列表选中项）。 */
        const val EXTRA_PLACE_NAME: String = "placeName"

        /** 战役档案 id（战役卡片入口）。 */
        const val EXTRA_CAMPAIGN_ID: String = "campaignId"

        /** 调用方判定的世界地名提示；未明示时按中国模式兜底。 */
        const val EXTRA_WORLD: String = "world"

        // —— 旧入口透传键兼容（legacy WebView 地图宿主遗留 extra）——
        private const val LEGACY_NAME: String = "name"
        private const val LEGACY_CAMPAIGN: String = "campaign"
    }
}

/**
 * 壳 Compose 宿主：状态提升在本组件内，所有流转调用壳层纯函数，不在这里写业务规则。
 *
 * 视图位 chips / 朝代时段 chips / 图层 chips 都从 [MapShellCatalog] 取目录；不可用图层
 * 与越界视图位由壳函数过滤，界面层不重复判合法性。
 */
@Composable
private fun PlaceMapShellHost(initialState: MapShellState, onBack: () -> Unit) {
    var state by remember { mutableStateOf(initialState) }
    // 双指捏合视距占位系数：真实缩放档位随渲染后端落地（TODO 接 sandbox / globe 相机 rig）。
    var zoom by remember { mutableStateOf(1f) }

    Column(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .padding(16.dp),
    ) {
        ShellTopBar(
            region = state.region,
            partyMode = state.partyMode,
            onToggleRegion = {
                val next = if (state.region == MapRegion.CHINA) MapRegion.WORLD else MapRegion.CHINA
                state = switchRegion(state, next)
            },
            onBack = onBack,
        )

        Spacer(Modifier.height(12.dp))

        ViewportPlaceholder(
            region = state.region,
            view = state.view,
            placeName = state.placeName,
            campaignId = state.campaignId,
            zoom = zoom,
            onPinchZoom = { factor -> zoom = (zoom * factor).coerceIn(0.25f, 4f) },
        )

        Spacer(Modifier.height(12.dp))

        ViewModeRow(
            views = state.allowedViews,
            current = state.view,
            onSelect = { state = switchView(state, it) },
        )

        Spacer(Modifier.height(10.dp))

        EraRow(
            region = state.region,
            eraIndex = state.eraIndex,
            onPick = { index -> state = if (index == MapShellCatalog.MODERN_BASELINE) resetToModern(state) else setEra(state, index) },
        )

        Spacer(Modifier.height(10.dp))

        LayerRow(
            region = state.region,
            active = state.layers,
            onToggle = { state = toggleLayer(state, it) },
        )
    }
}

@Composable
private fun ShellTopBar(
    region: MapRegion,
    partyMode: Boolean,
    onToggleRegion: () -> Unit,
    onBack: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "←",
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
                modifier = Modifier
                    .clickable(onClick = onBack)
                    .padding(end = 12.dp),
            )
            BasicText(
                text = "舆图 · ${region.label}",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            if (partyMode) {
                Spacer(Modifier.width(8.dp))
                BasicText(
                    text = "党史模式",
                    style = TextStyle(color = ComponentTokens.brandCopper, fontSize = 11.sp),
                )
            }
        }

        // 右上角 🌐：中国 ↔ 世界切换（D17 ①）。
        BasicText(
            text = "🌐",
            style = TextStyle(fontSize = 20.sp),
            modifier = Modifier.clickable(onClick = onToggleRegion),
        )
    }
}

@Composable
private fun ViewportPlaceholder(
    region: MapRegion,
    view: MapViewMode,
    placeName: String?,
    campaignId: String?,
    zoom: Float,
    onPinchZoom: (Float) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(ComponentTokens.bgSurface)
            .pointerInput(Unit) {
                detectTransformGestures { _, _, _, zoomChange -> onPinchZoom(zoomChange) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = "${region.label} · ${view.label}",
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            val focus = placeName?.takeIf { it.isNotBlank() }
                ?: campaignId?.takeIf { it.isNotBlank() }
            if (focus != null) {
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = "聚焦：$focus",
                    style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                )
            }
            Spacer(Modifier.height(6.dp))
            BasicText(
                text = "视距 ×${zoom.roundToInt()}（双指捏合缩放；渲染后端接线 TODO）",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
            )
        }
    }
}

@Composable
private fun ViewModeRow(
    views: List<MapViewMode>,
    current: MapViewMode,
    onSelect: (MapViewMode) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        views.forEach { mode ->
            ShellChip(
                label = mode.label,
                selected = mode == current,
                onClick = { onSelect(mode) },
            )
        }
    }
}

@Composable
private fun EraRow(
    region: MapRegion,
    eraIndex: Int,
    onPick: (Int) -> Unit,
) {
    val eras = MapShellCatalog.eras(region)
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ShellChip(
            label = "今",
            selected = eraIndex == MapShellCatalog.MODERN_BASELINE,
            onClick = { onPick(MapShellCatalog.MODERN_BASELINE) },
        )
        eras.forEachIndexed { index, label ->
            ShellChip(
                label = label,
                selected = eraIndex == index,
                onClick = { onPick(index) },
            )
        }
    }
}

@Composable
private fun LayerRow(
    region: MapRegion,
    active: Set<MapLayer>,
    onToggle: (MapLayer) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MapLayer.entries.filter { MapShellCatalog.isApplicable(it, region) }.forEach { layer ->
            ShellChip(
                label = layer.label,
                selected = layer in active,
                onClick = { onToggle(layer) },
            )
        }
    }
}

@Composable
private fun ShellChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(
                if (selected) ComponentTokens.brandGold else ComponentTokens.bgOverlay,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = if (selected) ComponentTokens.bgPage else ComponentTokens.textSecondary,
                fontSize = 12.sp,
            ),
        )
    }
}
