package io.legado.app.ui.tool.marx

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.relation.ForceBounds
import io.legado.app.core.relation.ForceEdge
import io.legado.app.core.relation.ForceLayoutResult
import io.legado.app.core.relation.ForceLayoutStepper
import io.legado.app.core.relation.ForceNode
import io.legado.app.help.person.graph.Graph
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * D18 概念 Tab UI：力导向图（暖金圆环节点 + 铜色前驱→后继箭头）；点节点 Sheet 展开
 * 首次提出年份 + 著作 + 原文 + 前后概念标签。力导向内核复用 D14 同一套 core 纯 JVM
 * [ForceLayoutStepper] 与共享 [Graph] 模型，只换数据，不改渲染代码。
 */

private data class ConceptHostNode(
    val id: String,
    val name: String,
    val firstYear: String,
    val work: String,
    val excerpt: String
)

private data class ConceptHostLink(
    val source: String,
    val target: String,
    val label: String
)

private fun graphToHostNodes(graph: Graph): List<ConceptHostNode> = graph.nodes.map { node ->
    ConceptHostNode(
        id = node.id,
        name = node.name,
        firstYear = node.lifeSpan,
        work = node.identity,
        excerpt = node.appearances.firstOrNull()?.text.orEmpty()
    )
}

@Composable
internal fun ConceptTab(
    graph: Graph,
    conceptIndex: Map<String, MarxConcept>,
    onSelect: (MarxConcept?) -> Unit
) {
    if (graph.nodes.isEmpty()) {
        InkEmptyState(
            message = "概念地图资料待补",
            state = ComponentVisualState.EMPTY,
            modifier = Modifier.fillMaxSize()
        )
        return
    }
    val nodes = remember(graph) { graphToHostNodes(graph) }
    val links = remember(graph) {
        graph.edges.map { ConceptHostLink(it.source, it.target, it.label) }
    }
    var positions by remember(graph) { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    var zoom by remember(graph) { mutableStateOf(1f) }
    val density = LocalDensity.current
    val textPaint = rememberTextPaint()

    LaunchedEffect(graph) {
        val settled = withContext(Dispatchers.Default) {
            settleConcept(nodes, links, emptyMap())
        }
        positions = settled
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(graph) {
                    detectTapGestures { offset ->
                        hitConcept(
                            offset, nodes, positions,
                            size.width.toFloat(), size.height.toFloat(), zoom, density
                        )?.let { hit -> onSelect(conceptIndex[hit.id]) }
                    }
                }
                .pointerInput(graph) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        zoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    }
                }
        ) {
            drawRect(InkTokens.BG_PAGE)
            drawDust(width = size.width, height = size.height)

            val baseSx = size.width / LAYOUT_W
            val baseSy = size.height / LAYOUT_H
            val sx = baseSx * zoom
            val sy = baseSy * zoom
            val offsetX = (size.width - LAYOUT_W * sx) / 2f
            val offsetY = (size.height - LAYOUT_H * sy) / 2f
            fun toScreen(point: Offset) = Offset(offsetX + point.x * sx, offsetY + point.y * sy)

            links.forEach { link ->
                val a = positions[link.source] ?: return@forEach
                val b = positions[link.target] ?: return@forEach
                val screenA = toScreen(a)
                val screenB = toScreen(b)
                drawLine(
                    color = InkTokens.BRAND_COPPER,
                    start = screenA,
                    end = screenB,
                    strokeWidth = 1.dp.toPx(),
                    alpha = 0.55f
                )
                arrowHead(screenA, screenB, InkTokens.BRAND_COPPER)
            }

            nodes.forEach { node ->
                val logical = positions[node.id] ?: Offset(LAYOUT_W / 2f, LAYOUT_H / 2f)
                val pos = toScreen(logical)
                val radius = with(density) { CONCEPT_RADIUS_DP.dp.toPx() }
                drawCircle(InkTokens.COLOR_GLOW, radius = radius * 1.9f, center = pos, alpha = 0.5f)
                drawCircle(InkTokens.BG_SURFACE, radius = radius, center = pos)
                drawCircle(
                    color = InkTokens.BRAND_GOLD,
                    radius = radius,
                    center = pos,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                drawIntoCanvas { canvas ->
                    textPaint.color = InkTokens.TEXT_SECONDARY.toArgb()
                    canvas.nativeCanvas.drawText(
                        node.name,
                        pos.x,
                        pos.y + radius + TEXT_LABEL_GAP_DP.dp.toPx(),
                        textPaint
                    )
                }
            }
        }

        BasicText(
            text = "点节点看概念 · 双指缩放",
            style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_TERTIARY),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp, 12.dp)
        )
    }
}

/** 概念节点半屏 Sheet：首次提出年份 + 著作 + 原文摘录 + 前后概念标签 + 来源 / 许可。 */
@Composable
internal fun ConceptSheet(
    concept: MarxConcept,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxWidth()
            .background(InkTokens.BG_SURFACE)
            .padding(20.dp, 18.dp, 20.dp, 24.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = concept.label,
                    style = TextStyle(
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        color = InkTokens.TEXT_PRIMARY
                    ),
                    modifier = Modifier.weight(1f)
                )
                BasicText(
                    text = "关闭",
                    style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                    modifier = Modifier.clickable { onDismiss() }
                )
            }
            val year = concept.firstYear?.toString() ?: "年份待考"
            BasicText(
                text = "$year · 《${concept.work}》",
                style = TextStyle(fontSize = 10.5.sp, color = InkTokens.BRAND_COPPER),
                modifier = Modifier.padding(top = 5.dp)
            )
            BasicText(
                text = concept.excerpt?.takeIf { it.isNotBlank() } ?: "原文摘录待补",
                style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 10.dp)
            )
            if (concept.predecessors.isNotEmpty()) {
                BasicText(
                    text = "前驱：${concept.predecessors.joinToString(" / ")}",
                    style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            if (concept.successors.isNotEmpty()) {
                BasicText(
                    text = "后继：${concept.successors.joinToString(" / ")}",
                    style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
            BasicText(
                text = "来源：${concept.source}",
                style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 10.dp)
            )
            concept.license?.takeIf { it.isNotBlank() }?.let { license ->
                BasicText(
                    text = "许可：$license",
                    style = TextStyle(fontSize = 9.5.sp, color = InkTokens.TEXT_TERTIARY),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

// ── 力导向布局与命中检测（core 步进器封装，口径同 D14 宿主）──────────────────────

private fun settleConcept(
    nodes: List<ConceptHostNode>,
    links: List<ConceptHostLink>,
    seed: Map<String, Offset>
): Map<String, Offset> {
    if (nodes.isEmpty()) return emptyMap()
    val w = LAYOUT_W.toDouble()
    val h = LAYOUT_H.toDouble()
    val ring = conceptRing(nodes, w, h)

    val forceNodes = nodes.map { node ->
        val seeded = seed[node.id]
        val (sx, sy) = seeded?.let { it.x.toDouble() to it.y.toDouble() } ?: ring[node.id]!!
        ForceNode(node.id, sx, sy)
    }
    val forceEdges = links.map { ForceEdge(it.source, it.target) }
    val bounds = ForceBounds(0.0, 0.0, w, h)

    return when (val result = ForceLayoutStepper.step(
        nodes = forceNodes,
        edges = forceEdges,
        bounds = bounds,
        iterations = LAYOUT_ITERATIONS
    )) {
        is ForceLayoutResult.Stepped -> result.points.associate {
            it.id to Offset(it.x.toFloat(), it.y.toFloat())
        }
        is ForceLayoutResult.Rejected -> ring.mapValues {
            Offset(it.value.first.toFloat(), it.value.second.toFloat())
        }
    }
}

private fun conceptRing(
    nodes: List<ConceptHostNode>,
    w: Double,
    h: Double
): Map<String, Pair<Double, Double>> {
    val cx = w / 2.0
    val cy = h / 2.0
    val ringRadius = minOf(w, h) * 0.28
    val out = HashMap<String, Pair<Double, Double>>()
    nodes.forEachIndexed { index, node ->
        val angle = index * 2.0 * PI / nodes.size
        out[node.id] = cx + ringRadius * cos(angle) to cy + ringRadius * sin(angle)
    }
    return out
}

private fun screenToConcept(
    screen: Offset,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float
): Offset {
    val sx = canvasWidth / LAYOUT_W * zoom
    val sy = canvasHeight / LAYOUT_H * zoom
    val ox = (canvasWidth - LAYOUT_W * sx) / 2f
    val oy = (canvasHeight - LAYOUT_H * sy) / 2f
    return Offset((screen.x - ox) / sx, (screen.y - oy) / sy)
}

private fun hitConcept(
    offset: Offset,
    nodes: List<ConceptHostNode>,
    positions: Map<String, Offset>,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float,
    density: Density
): ConceptHostNode? {
    val logical = screenToConcept(offset, canvasWidth, canvasHeight, zoom)
    var best: ConceptHostNode? = null
    var bestDist = Float.MAX_VALUE
    nodes.forEach { node ->
        val point = positions[node.id] ?: Offset(LAYOUT_W / 2f, LAYOUT_H / 2f)
        val dist = (point - logical).getDistance()
        val hitRadius = with(density) { CONCEPT_RADIUS_DP.dp.toPx() + HIT_TOLERANCE_DP.dp.toPx() }
        if (dist <= hitRadius && dist < bestDist) {
            best = node
            bestDist = dist
        }
    }
    return best
}

// ── 绘制辅助 ──────────────────────────────────────────────────────────────────────

/** 前驱→后继箭头：以终点为顶点的两笔短线。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.arrowHead(
    from: Offset,
    to: Offset,
    color: androidx.compose.ui.graphics.Color
) {
    val delta = to - from
    val len = delta.getDistance()
    if (len < 1f) return
    val angle = atan2(delta.y, delta.x)
    val size = 6.dp.toPx()
    val wingA = Offset(
        to.x - size * cos(angle - 0.4f),
        to.y - size * sin(angle - 0.4f)
    )
    val wingB = Offset(
        to.x - size * cos(angle + 0.4f),
        to.y - size * sin(angle + 0.4f)
    )
    drawLine(color, start = wingA, end = to, strokeWidth = 1.dp.toPx(), alpha = 0.7f)
    drawLine(color, start = wingB, end = to, strokeWidth = 1.dp.toPx(), alpha = 0.7f)
}

/** 确定性宣纸噪点散点：序号正弦 / 余弦定角定位，无随机态泄漏。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDust(width: Float, height: Float) {
    repeat(DUST_COUNT) { index ->
        val angle = (index * 2.0 * PI / DUST_COUNT).toFloat()
        val x = width * (0.5f + 0.42f * cos(angle) * sin(index * 1.7f))
        val y = height * (0.5f + 0.42f * sin(angle) * cos(index * 1.3f))
        drawCircle(color = InkTokens.TEXT_TERTIARY, radius = 1.2f, center = Offset(x, y), alpha = 0.05f)
    }
}

@Composable
private fun rememberTextPaint(): Paint {
    val density = LocalDensity.current
    return remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = with(density) { 10.sp.toPx() }
        }
    }
}

/** 布局协程内使用的逻辑画布尺寸；实际绘制以 Canvas size 为准，落位比例与之一致。 */
private const val LAYOUT_W: Float = 360f
private const val LAYOUT_H: Float = 640f

/** 力导向收敛步数：core 步进器单次调用内跑完的迭代轮数。 */
private const val LAYOUT_ITERATIONS: Int = 60

/** 双指缩放倍率下限 / 上限。 */
private const val MIN_ZOOM: Float = 0.5f
private const val MAX_ZOOM: Float = 3f

/** 节点名标注与节点圆的竖向间距（dp）。 */
private const val TEXT_LABEL_GAP_DP: Int = 6

/** 触屏命中容错（dp）。 */
private const val HIT_TOLERANCE_DP: Int = 10

/** 宣纸噪点颗数。 */
private const val DUST_COUNT: Int = 28

/** 概念节点半径（dp）。 */
private const val CONCEPT_RADIUS_DP: Float = 10f
