package io.legado.app.ui.main

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.person.DefaultPersonRouteProvider
import io.legado.app.help.person.PersonRoute
import io.legado.app.help.person.PersonRoutePoint
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui2.typo.typeface.TypographyTokens
import kotlin.math.roundToInt

/**
 * 人物一生行迹全屏地图（切片-04 §3 UI）。
 *
 * 入口由人物 Sheet「一生行迹」行拉起；数据只经 [DefaultPersonRouteProvider] 取，查无 / 库未灌
 * 返回空表，页面落空态兜底，不塞假坐标、假事迹。画布为自绘等经纬度示意投影，不接真实地图 SDK：
 * 暖金行迹折线 + 暖金圆点，点旁竖排小字「年份 · 事件」；底部横向时间轴拖动后，已行进段落朱砂；
 * 右上「全部地名」竖排列表，点一个居中高亮该点。
 *
 * 颜色 / 间距只取 [ComponentTokens]，不套 MaterialTheme、不取 colorScheme。
 */
class PersonRouteActivity : AppCompatActivity() {

    companion object {
        /** 入口 extra：人物稳定主键；可空，空时按称呼查。 */
        const val EXTRA_PERSON_ID = "personId"

        /** 入口 extra：人物称呼 / 展示名；主键为空时的回退查询键。 */
        const val EXTRA_NAME = "name"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val personId = intent.getStringExtra(EXTRA_PERSON_ID)
        val name = intent.getStringExtra(EXTRA_NAME).orEmpty()
        // 装配在进入页面前取一次：行迹表随人物固定，不在页内做异步回填；读取失败按空表兜底。
        val points = runCatching { DefaultPersonRouteProvider.routeOf(personId, name) }
            .getOrElse { emptyList() }
        setContentView(ComposeView(this).apply {
            setContent {
                PersonRouteScreen(
                    name = name,
                    points = points,
                    onBack = { finish() },
                )
            }
        })
    }
}

/** 圆点半径 / 选中放大档 / 折线宽：集中在此一处，组件内不散落魔法数。 */
private const val DOT_RADIUS_PX = 5f
private const val FOCUS_DOT_RADIUS_PX = 7f
private const val ROUTE_STROKE_PX = 3f

@Composable
private fun PersonRouteScreen(
    name: String,
    points: List<PersonRoutePoint>,
    onBack: () -> Unit,
) {
    val sorted = remember(points) { PersonRoute.sortedByYear(points) }
    val bounds = remember(sorted) { PersonRoute.fitBounds(sorted) }
    val places = remember(sorted) { PersonRoute.distinctPlaces(sorted) }

    var focusIndex by remember { mutableStateOf<Int?>(null) }
    var showPlaces by remember { mutableStateOf(false) }
    // 时间轴拖动进度 0f（生年）..1f（卒年）；未拖动时 pivot 为空，全段保持暖金。
    var fraction by remember { mutableFloatStateOf(0f) }
    var dragged by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage),
    ) {
        Column(Modifier.fillMaxSize()) {
            TopBar(
                name = name,
                placeCount = places.size,
                onBack = onBack,
                onTogglePlaces = { showPlaces = !showPlaces },
            )

            if (sorted.isEmpty() || bounds == null) {
                RouteEmptyState(Modifier.weight(1f))
            } else {
                RouteMap(
                    sorted = sorted,
                    bounds = bounds,
                    fraction = fraction,
                    dragged = dragged,
                    focusIndex = focusIndex,
                    modifier = Modifier.weight(1f),
                )
                RouteTimeline(
                    sorted = sorted,
                    fraction = fraction,
                    onFractionChange = { next ->
                        dragged = true
                        fraction = next
                    },
                )
            }
        }

        if (showPlaces && places.isNotEmpty()) {
            PlaceListPanel(
                places = places,
                sorted = sorted,
                onPick = { index ->
                    focusIndex = index
                    showPlaces = false
                },
            )
        }
    }
}

/** 顶部条：返回 + 人物名 + 全部地名开关。 */
@Composable
private fun TopBar(
    name: String,
    placeCount: Int,
    onBack: () -> Unit,
    onTogglePlaces: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        InkButton(
            text = "返回",
            onClick = onBack,
            variant = InkButtonVariant.GHOST,
        )
        BasicText(
            text = name.ifBlank { "一生行迹" },
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
            ),
        )
        InkButton(
            text = if (placeCount > 0) "全部地名 $placeCount" else "全部地名",
            onClick = onTogglePlaces,
            variant = InkButtonVariant.GHOST,
            enabled = placeCount > 0,
        )
    }
}

/** 空态：库未灌 / 无坐标兜底文案，居中落位，不白屏、不崩。 */
@Composable
private fun RouteEmptyState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            text = "暂无行迹记录",
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 14.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}

/**
 * 自绘地图槽位：折线 + 圆点 + 点旁竖排小字。投影 / 段高亮口径全走 [PersonRoute] 纯函数，
 * 本组件只持手势与状态。
 */
@Composable
private fun RouteMap(
    sorted: List<PersonRoutePoint>,
    bounds: PersonRoute.RouteBounds,
    fraction: Float,
    dragged: Boolean,
    focusIndex: Int?,
    modifier: Modifier = Modifier,
) {
    var mapSize by remember { mutableStateOf(Size.Zero) }
    val padPx = ComponentTokens.spaceMd.value

    val projected = remember(sorted, bounds, mapSize, padPx) {
        if (mapSize.width <= 0f || mapSize.height <= 0f) {
            emptyList()
        } else {
            sorted.mapNotNull { p ->
                PersonRoute.project(p, bounds, mapSize.width, mapSize.height, padPx)
            }
        }
    }

    val pivotYear = if (dragged && sorted.size >= 2) {
        lerpYear(sorted.first().year, sorted.last().year, fraction)
    } else {
        null
    }
    val elapsed = remember(sorted, pivotYear) { PersonRoute.elapsedPointIndices(sorted, pivotYear) }

    // 选中点居中平移：把焦点点位移到地图槽位中心；无焦点时不平移。
    val focusOffset = remember(projected, focusIndex, mapSize) {
        val focus = focusIndex?.let { projected.getOrNull(it) } ?: return@remember Offset.Zero
        Offset(
            mapSize.width / 2f - focus.x,
            mapSize.height / 2f - focus.y,
        )
    }

    Box(modifier.onSizeChanged { mapSize = Size(it.width.toFloat(), it.height.toFloat()) }) {
        Canvas(Modifier.fillMaxSize()) {
            if (projected.size != sorted.size) return@Canvas
            // 折线：已行进段朱砂，其余暖金；相邻两点同属已行进段才落朱砂。
            for (i in 1 until projected.size) {
                val a = projected[i - 1]
                val b = projected[i]
                val color = if (PersonRoute.isEdgeElapsed(elapsed, i - 1, i)) {
                    ComponentTokens.textAccent
                } else {
                    ComponentTokens.brandGold
                }
                drawLine(
                    color = color,
                    start = Offset(a.x + focusOffset.x, a.y + focusOffset.y),
                    end = Offset(b.x + focusOffset.x, b.y + focusOffset.y),
                    strokeWidth = ROUTE_STROKE_PX,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
            }
            // 圆点：焦点点放大并落朱砂，其余暖金。
            projected.forEachIndexed { i, p ->
                val isFocus = i == focusIndex
                drawCircle(
                    color = if (isFocus) ComponentTokens.textAccent else ComponentTokens.brandGold,
                    radius = if (isFocus) FOCUS_DOT_RADIUS_PX else DOT_RADIUS_PX,
                    center = Offset(p.x + focusOffset.x, p.y + focusOffset.y),
                )
            }
        }

        // 点旁竖排小字：年份 · 事件；整体旋转 90° 落点位右侧，不压折线主线。
        sorted.forEachIndexed { i, p ->
            val slot = projected.getOrNull(i) ?: return@forEachIndexed
            BasicText(
                text = "${PersonRoute.yearLabel(p.year)} · ${p.event.trim()}",
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (slot.x + focusOffset.x + ComponentTokens.spaceXs.value).roundToInt(),
                            (slot.y + focusOffset.y).roundToInt(),
                        )
                    }
                    .graphicsLayer { rotationZ = 90f },
            )
        }
    }
}

/** 底部横向时间轴：左端生年、右端卒年；拖动改进度，已行进段随之上朱砂。 */
@Composable
private fun RouteTimeline(
    sorted: List<PersonRoutePoint>,
    fraction: Float,
    onFractionChange: (Float) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        BasicText(
            text = PersonRoute.yearLabel(sorted.first().year),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
        Box(
            Modifier
                .weight(1f)
                .height(24.dp)
                .pointerInput(sorted.size) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        val width = size.width.toFloat().takeIf { it > 0f }
                            ?: return@detectHorizontalDragGestures
                        // dragAmount 为单轴 Float（非 Offset），不可取 .x/.y。
                        val next = fraction + dragAmount / width
                        onFractionChange(next.coerceIn(0f, 1f))
                    }
                },
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(ComponentTokens.bgSurface),
            )
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .background(ComponentTokens.brandGold),
            )
        }
        BasicText(
            text = PersonRoute.yearLabel(sorted.last().year),
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
            ),
        )
    }
}

/** 右上地名竖排列表面板：点地名 → 居中高亮该点。 */
@Composable
private fun PlaceListPanel(
    places: List<String>,
    sorted: List<PersonRoutePoint>,
    onPick: (Int) -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgOverlay)
            .padding(ComponentTokens.spaceMd),
    ) {
        Column(
            Modifier
                .align(Alignment.TopEnd)
                .width(180.dp)
                .background(ComponentTokens.bgSurface)
                .padding(ComponentTokens.spaceSm)
                .verticalScroll(rememberScrollState()),
        ) {
            BasicText(
                text = "全部地名",
                style = TextStyle(
                    color = ComponentTokens.stoneBlue,
                    fontSize = 14.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.TITLE),
                ),
                modifier = Modifier.padding(bottom = ComponentTokens.spaceXs),
            )
            places.forEach { place ->
                val index = sorted.indexOfFirst { it.placeName.trim() == place }
                val row = Modifier
                    .fillMaxWidth()
                    .padding(vertical = ComponentTokens.spaceXs)
                BasicText(
                    text = place,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                    modifier = if (index >= 0) row.clickable { onPick(index) } else row,
                )
            }
        }
    }
}

/** 年份区间线性插值：生年 → 卒年按 fraction 取整；同年份退化到该年。 */
private fun lerpYear(from: Int, to: Int, fraction: Float): Int {
    if (from == to) return from
    val span = to - from
    return from + (span * fraction).roundToInt()
}
