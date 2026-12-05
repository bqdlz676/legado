package io.legado.app.help.person.graph

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.relation.ForceBounds
import io.legado.app.core.relation.ForceEdge
import io.legado.app.core.relation.ForceLayoutResult
import io.legado.app.core.relation.ForceLayoutStepper
import io.legado.app.core.relation.ForceNode
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.person.PersonProfile
import io.legado.app.model.ReadBook
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.card.PersonPopCard
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.main.PersonDetailActivity
import io.legado.app.utils.printOnDebug
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * D14/D15 人物关系网络 · 全屏 Compose Canvas 宿主（力导向图）。
 *
 * 规格：`docs/问题清单.md:143` D14 / `:144` D15——
 *  - 数据源 = 段内共现边；每次只展示当前人物 + 直连一层，节点硬顶 [MAX_NODES]；
 *  - 交互四件：① 点节点 → 成新中心、旧一层收回、新展开一层；② 双击节点 → 弹小型气泡
 *    （名字 + 身份 + 关系类型）；③ 单指拖节点 → 整图跟力重新布局；④ 两指缩放；
 *  - 视觉：节点暖金圆环、同现边铜色细线、敌对边朱砂虚线、纸白底 + 极淡宣纸噪点；
 *  - 技术：Compose Canvas 自绘力导向，不引 cytoscape；布局内核走 core 纯 JVM 步进器
 *    [ForceLayoutStepper]，抽取走共享源工厂 [PersonGraphSources]（古籍 / 现代文同型 [Graph]）。
 *
 * 边界：本宿主只吃 [Graph] 做一层切片与绘制，不改人物数据层；档案富化沿用既有 D2 目录口径，
 * 本件不新增档案字段。
 *
 * TODO(D15 书型路由)：当前默认接古籍源 [PersonGraphSources.ancient]；现代文应按书型改走
 * [PersonGraphSources.modern]，书型判定口径归接线层，本件不猜。D15 书详情「人物」入口与
 * 阅读页人名气泡的关系图跳转，待对应入口单接线。
 */
class RelationActivity : AppCompatActivity() {

    /** 整本抽取快照：点节点换中心时从这份全量图重新切一层，不重扫正文。 */
    @Volatile
    private var lastGraph: Graph? = null

    /** 一层展示视图；null = 抽取进行中（骨架）或空态。 */
    private var viewState by mutableStateOf<HostView?>(null)

    /** 空态文案；null = 未到空态。 */
    private var emptyMessage by mutableStateOf<String?>(null)

    /** 路由透传的起始中心人物；未带时一层切片回退提及次数最高者。 */
    private var centerName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        centerName = intent.getStringExtra("name")?.takeIf { it.isNotBlank() }

        setContentView(ComposeView(this).apply {
            setContent {
                val view = viewState
                val empty = emptyMessage
                when {
                    view != null -> RelationGraphHost(
                        view = view,
                        onSwitchCenter = ::switchCenter,
                        onOpenPerson = ::openPerson,
                    )
                    empty != null -> InkEmptyState(
                        message = empty,
                        state = ComponentVisualState.EMPTY,
                        actionLabel = "重新加载",
                        onAction = ::reloadGraph,
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> RelationGraphSkeleton()
                }
            }
        })

        buildGraph()
    }

    /** 取当前书正文 → 共享源抽取 → 一层切片；抽取 / 缓存失败回落空态，不造占位节点。 */
    private fun buildGraph() {
        val book = ReadBook.book
        if (book == null) {
            Toast.makeText(this, "先打开一本书", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        Coroutine.async {
            val text = readLocalText(book.bookUrl)
            if (text.isNullOrBlank()) {
                onUi {
                    Toast.makeText(
                        this@RelationActivity,
                        "这本是书源的书，正文还没落盘；先缓存几章或导入本地 TXT",
                        Toast.LENGTH_LONG,
                    ).show()
                    emptyMessage = "正文还没落盘，先缓存几章或导入本地 TXT"
                }
                return@async
            }
            // TODO(D15 书型路由)：现代文改 PersonGraphSources.modern()，判定口径待接线层补。
            val source = PersonGraphSources.ancient(this@RelationActivity)
            val graph = source.extract(listOf(book.name to text), book.name)
            if (graph.nodes.isEmpty()) {
                onUi {
                    Toast.makeText(
                        this@RelationActivity,
                        "没抽到稳定人名，换个书名或章节试试",
                        Toast.LENGTH_LONG,
                    ).show()
                    emptyMessage = "未抽取到稳定人物，换个章节或书目试试"
                }
                return@async
            }
            lastGraph = graph
            onUi { viewState = sliceLayer(graph, centerName) }
        }.onError {
            it.printOnDebug()
            onUi { emptyMessage = "关系图加载失败，点下方重试" }
        }
    }

    /** 空态重试：清掉空态与旧视图后重走抽取链路。 */
    private fun reloadGraph() {
        emptyMessage = null
        viewState = null
        buildGraph()
    }

    /** 单击换中心：旧一层收回，以被点节点为新中心重新展开一层。 */
    private fun switchCenter(nodeId: String) {
        val graph = lastGraph ?: return
        viewState = sliceLayer(graph, nodeId)
    }

    /** 双击气泡「进人物详情」：沿用既有 PersonDetailActivity 路由口径（姓名 + 主键 + 锚点年代）。 */
    private fun openPerson(node: HostNode) {
        val appearances = JSONArray()
        node.appearances.forEach { a ->
            appearances.put(JSONObject().apply {
                put("chapter", a.chapter)
                put("text", a.text)
            })
        }
        val personId = runCatching { PersonProfile.profileOf(node.name)?.personId }.getOrNull()
        val intent = Intent(this, PersonDetailActivity::class.java)
            .putExtra("name", node.name)
            .putExtra("appearances", appearances.toString())
        personId?.let { intent.putExtra("personId", it) }
        ContextAnchor.getYear()?.let { intent.putExtra("anchorYear", it) }
        ContextAnchor.eraLabel()?.takeIf { it.isNotBlank() }?.let { intent.putExtra("anchorLabel", it) }
        startActivity(intent)
    }

    private fun onUi(block: () -> Unit) = runOnUiThread(block)

    /** 本地 TXT 直读，够内置古籍用；书源未落盘返回 null 交空态链路。 */
    private fun readLocalText(bookUrl: String): String? {
        return runCatching {
            val uri = Uri.parse(bookUrl)
            val path = uri.path ?: return@runCatching null
            val f = File(path)
            if (!f.exists() || f.length() == 0L) return@runCatching null
            if (f.length() > 12L * 1024 * 1024) {
                f.bufferedReader().use { r ->
                    val sb = StringBuilder(1024 * 1024)
                    var line = r.readLine()
                    while (line != null && sb.length < 4_000_000) {
                        sb.append(line).append('\n')
                        line = r.readLine()
                    }
                    sb.toString()
                }
            } else {
                f.readText()
            }
        }.getOrNull()
    }
}

// ── 展示模型与一层切片（纯数据，可进 JVM 单测）─────────────────────────────────────

/** 展示节点：档案字段来自图谱层；位置由画布状态层持有，本模型不内嵌坐标。 */
private data class HostNode(
    val id: String,
    val name: String,
    val faction: String,
    val count: Int,
    val identity: String,
    val lifeSpan: String,
    val aliases: List<String>,
    val appearances: List<Appearance>,
) {
    /** 半径随提及次数归一（dp 口径，绘制侧统一转 px）：基线 9dp，每档 +0.6dp，封顶 15dp。 */
    val radiusDp: Float
        get() = NODE_RADIUS_BASE + min(count, 30) * NODE_RADIUS_PER_COUNT
}

/** 共现边（展示口径）：source/target 为节点 id，weight 为同段次数，label 为关系标签。 */
private data class HostLink(
    val source: String,
    val target: String,
    val weight: Int,
    val label: String,
)

/** 一层展开后的视图模型：中心 + 直连一层节点与内部边 + 被截断人数。 */
private data class HostView(
    val centerId: String,
    val nodes: List<HostNode>,
    val links: List<HostLink>,
    val truncatedCount: Int,
)

/**
 * 从全量 [Graph] 切「中心 + 直连一层」；中心必留，邻居按与中心连边的共现权重降序截断，
 * 超 [MAX_NODES] 的人收进截断计数，不在画布炸裂。
 */
private fun sliceLayer(graph: Graph, centerId: String?): HostView {
    if (graph.nodes.isEmpty()) return HostView("", emptyList(), emptyList(), 0)

    val center = graph.nodes.firstOrNull { it.id == centerId || it.name == centerId }
        ?: graph.nodes.maxByOrNull { it.count }
        ?: graph.nodes.first()

    val neighborEdges = graph.edges.filter { it.source == center.id || it.target == center.id }
    val neighborWeights = neighborEdges.associate { e ->
        val other = if (e.source == center.id) e.target else e.source
        other to e.weight
    }
    val orderedNeighbors = neighborEdges
        .map { if (it.source == center.id) it.target else it.source }
        .distinct()
        .sortedByDescending { neighborWeights[it] ?: 0 }

    val kept = LinkedHashSet<String>().apply { add(center.id) }
    orderedNeighbors.take(MAX_NODES - 1).forEach { kept.add(it) }

    val nodes = graph.nodes.filter { it.id in kept }.map { it.toHostNode() }
    val links = graph.edges
        .filter { it.source in kept && it.target in kept }
        .map { HostLink(it.source, it.target, it.weight, it.label) }
    val truncated = orderedNeighbors.size - (kept.size - 1)

    return HostView(center.id, nodes, links, truncated.coerceAtLeast(0))
}

private fun Node.toHostNode(): HostNode = HostNode(
    id = id,
    name = name,
    faction = faction,
    count = count,
    identity = identity,
    lifeSpan = lifeSpan,
    aliases = aliases,
    appearances = appearances,
)

// ── 力导向布局（core 步进器封装）───────────────────────────────────────────────────

/**
 * 跑一轮 core [ForceLayoutStepper] 收敛；seed 非空时以上次坐标为初始位置（拖拽松手后整图
 * 跟力重布局用），空 seed 走确定性环形初始落位。步进器拒入时回退环形坐标，不静默抛空图。
 */
private fun settlePositions(view: HostView, seed: Map<String, Offset>): Map<String, Offset> {
    if (view.nodes.isEmpty()) return emptyMap()
    val w = LAYOUT_W.toDouble()
    val h = LAYOUT_H.toDouble()
    val ring = initialRing(view, w, h)

    val nodes = view.nodes.map { n ->
        val seeded = seed[n.id]
        val (sx, sy) = seeded?.let { it.x.toDouble() to it.y.toDouble() } ?: ring[n.id]!!
        ForceNode(n.id, sx, sy)
    }
    val edges = view.links.map { ForceEdge(it.source, it.target) }
    val bounds = ForceBounds(0.0, 0.0, w, h)

    return when (val result = ForceLayoutStepper.step(
        nodes = nodes,
        edges = edges,
        bounds = bounds,
        iterations = LAYOUT_ITERATIONS,
    )) {
        is ForceLayoutResult.Stepped -> result.points.associate {
            it.id to Offset(it.x.toFloat(), it.y.toFloat())
        }
        is ForceLayoutResult.Rejected -> ring.mapValues { Offset(it.value.first.toFloat(), it.value.second.toFloat()) }
    }
}

/** 初始落环：中心落画布正中，邻居绕圈均匀分布；确定性角度，无随机态泄漏。 */
private fun initialRing(
    view: HostView,
    w: Double,
    h: Double,
): Map<String, Pair<Double, Double>> {
    val cx = w / 2.0
    val cy = h / 2.0
    val ringRadius = minOf(w, h) * 0.28
    val out = HashMap<String, Pair<Double, Double>>()
    val centerNode = view.nodes.firstOrNull { it.id == view.centerId }
    centerNode?.let { out[it.id] = cx to cy }

    val neighbors = view.nodes.filter { it.id != view.centerId }
    neighbors.forEachIndexed { i, node ->
        val angle = i * 2.0 * PI / neighbors.size
        out[node.id] = cx + ringRadius * cos(angle) to cy + ringRadius * sin(angle)
    }
    view.nodes.forEach { if (it.id !in out) out[it.id] = cx to cy }
    return out
}

// ── Compose 画布宿主 ─────────────────────────────────────────────────────────────

/**
 * 全屏力导向图画布：布局在外协程收敛，绘制在主线程；四条手势链各自挂独立 pointerInput，
 * 单击换中心 / 双击气泡 / 单指拖拽 / 双指缩放互不抢闸。
 */
@Composable
private fun RelationGraphHost(
    view: HostView,
    onSwitchCenter: (String) -> Unit,
    onOpenPerson: (HostNode) -> Unit,
) {
    // 收敛后的节点位置（逻辑坐标系 [LAYOUT_W] × [LAYOUT_H]）；key 为节点 id。
    var positions by remember(view.centerId) { mutableStateOf<Map<String, Offset>>(emptyMap()) }
    // 双指缩放倍率；1f = 逻辑坐标系原始比例。
    var zoom by remember(view.centerId) { mutableStateOf(1f) }
    // 正在被拖拽的节点 id；null = 无拖拽。
    var dragId by remember { mutableStateOf<String?>(null) }
    // 双击弹出的人物气泡节点；null = 收起。
    var popNode by remember { mutableStateOf<HostNode?>(null) }

    val textPaint = rememberTextPaint()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    // 初始布局：换中心 / 节点数变化后重跑落环 + 力导向收敛。
    LaunchedEffect(view.centerId, view.nodes.size) {
        if (view.nodes.isEmpty()) return@LaunchedEffect
        val settled = withContext(Dispatchers.Default) { settlePositions(view, emptyMap()) }
        positions = settled
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(view.centerId) {
                    detectTapGestures(
                        onTap = { offset ->
                            hitNode(offset, view, positions, size.width.toFloat(), size.height.toFloat(), zoom, density)
                                ?.let {
                                    popNode = null
                                    onSwitchCenter(it.id)
                                }
                        },
                        onDoubleTap = { offset ->
                            hitNode(offset, view, positions, size.width.toFloat(), size.height.toFloat(), zoom, density)
                                ?.let { popNode = it }
                        },
                    )
                }
                .pointerInput(view.centerId) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragId = hitNode(
                                offset, view, positions, size.width.toFloat(), size.height.toFloat(), zoom, density,
                            )?.id
                        },
                        onDrag = { change, _ ->
                            val id = dragId
                            if (id != null) {
                                val logical = screenToLogical(
                                    change.position, size.width.toFloat(), size.height.toFloat(), zoom,
                                )
                                positions = positions + (id to logical)
                            }
                        },
                        onDragEnd = {
                            val dragged = dragId
                            dragId = null
                            if (dragged != null) {
                                scope.launch(Dispatchers.Default) {
                                    val next = settlePositions(view, positions)
                                    withContext(Dispatchers.Main) { positions = next }
                                }
                            }
                        },
                        onDragCancel = { dragId = null },
                    )
                }
                .pointerInput(view.centerId) {
                    detectTransformGestures { _, _, zoomChange, _ ->
                        zoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
                    }
                },
        ) {
            // 纸白底色（token: BG_PAGE）。
            drawRect(InkTokens.BG_PAGE)
            // 极淡宣纸噪点：确定性散点，低 alpha，不抢正文视线。
            drawDust(width = size.width, height = size.height)

            val baseSx = size.width / LAYOUT_W
            val baseSy = size.height / LAYOUT_H
            val sx = baseSx * zoom
            val sy = baseSy * zoom
            // 缩放围绕画布中心，避免放大后节点甩出左上角。
            val offsetX = (size.width - LAYOUT_W * sx) / 2f
            val offsetY = (size.height - LAYOUT_H * sy) / 2f

            fun toScreen(p: Offset) = Offset(offsetX + p.x * sx, offsetY + p.y * sy)

            // 边：同现铜色细线；敌对朱砂虚线（规格 D14 视觉口径）。
            view.links.forEach { link ->
                val a = positions[link.source] ?: return@forEach
                val b = positions[link.target] ?: return@forEach
                if (link.label.contains(HOSTILE_LABEL)) {
                    drawDashedLine(
                        start = toScreen(a),
                        end = toScreen(b),
                        color = InkTokens.TEXT_ACCENT,
                        alpha = 0.7f,
                    )
                } else {
                    val width = 1.dp.toPx() + min(link.weight, 10) * 0.15f
                    drawLine(
                        color = InkTokens.BRAND_COPPER,
                        start = toScreen(a),
                        end = toScreen(b),
                        strokeWidth = width,
                        alpha = 0.5f,
                    )
                }
            }

            view.nodes.forEach { node ->
                val logical = positions[node.id] ?: Offset(
                    (LAYOUT_W / 2f),
                    (LAYOUT_H / 2f),
                )
                val pos = toScreen(logical)
                val isCenter = node.id == view.centerId
                val radius = with(density) { node.radiusDp.dp.toPx() }

                // 外层暖金辉光（token: COLOR_GLOW）。
                drawCircle(
                    color = InkTokens.COLOR_GLOW,
                    radius = radius * 1.9f,
                    center = pos,
                    alpha = 0.55f,
                )
                // 节点填充绢帛面；中心节点暖金描边，普通节点墨色细描边。
                drawCircle(
                    color = InkTokens.BG_SURFACE,
                    radius = radius,
                    center = pos,
                )
                drawCircle(
                    color = if (isCenter) InkTokens.BRAND_GOLD else InkTokens.TEXT_PRIMARY,
                    radius = radius,
                    center = pos,
                    style = Stroke(
                        width = if (isCenter) 2.dp.toPx() else 1.dp.toPx(),
                    ),
                )

                drawIntoCanvas { canvas ->
                    textPaint.color = (if (isCenter) InkTokens.TEXT_PRIMARY
                    else InkTokens.TEXT_SECONDARY).toArgb()
                    textPaint.isFakeBoldText = isCenter
                    canvas.nativeCanvas.drawText(
                        node.name,
                        pos.x,
                        pos.y + radius + TEXT_LABEL_GAP_DP.dp.toPx(),
                        textPaint,
                    )
                }
            }
        }

        // 顶部 HUD：标题 + 交互提示。
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
        ) {
            BasicText(
                text = "人 物 关 系 网",
                style = TextStyle(
                    fontSize = 15.sp,
                    color = InkTokens.TEXT_PRIMARY,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 4.sp,
                ),
            )
            BasicText(
                text = "点节点看直接关系 · 双击看人物 · 拖动重排 · 双指缩放",
                style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        // 截断角标：超节点上限按共现权重截断时说明被收掉的人数。
        if (view.truncatedCount > 0) {
            BasicText(
                text = "按共现权重截断 ${view.truncatedCount} 人",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
            )
        }

        // 双击人物气泡：复用既有 PersonPopCard 口径（名字 / 身份阵营 / 关系 / 出场摘录）。
        popNode?.let { node ->
            val relation = view.links.firstOrNull {
                it.source == node.id || it.target == node.id
            }?.label?.ifBlank { "同现" } ?: "同现"
            val quote = node.aliases.firstOrNull() ?: node.lifeSpan
            PersonPopCard(
                name = node.name,
                countryTitle = listOfNotNull(
                    node.identity.ifBlank { null },
                    node.faction.ifBlank { null },
                ).joinToString(" · "),
                relation = relation,
                quote = quote,
                visible = true,
                onDismissRequest = { popNode = null },
                onDetailClick = { onOpenPerson(node) },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp),
            )
        }
    }
}

/** 初始加载 / 重试等待骨架：纸白底 + 居中弱提示，不空屏不崩溃。 */
@Composable
private fun RelationGraphSkeleton() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "关系图加载中…",
            style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_TERTIARY),
        )
    }
}

// ── 命中检测与绘制辅助 ───────────────────────────────────────────────────────────

/** 触点 → 逻辑坐标：先扣缩放偏移，再除以缩放后的基准比例。 */
private fun screenToLogical(
    screen: Offset,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float,
): Offset {
    val sx = canvasWidth / LAYOUT_W * zoom
    val sy = canvasHeight / LAYOUT_H * zoom
    val ox = (canvasWidth - LAYOUT_W * sx) / 2f
    val oy = (canvasHeight - LAYOUT_H * sy) / 2f
    return Offset((screen.x - ox) / sx, (screen.y - oy) / sy)
}

/** 命中检测：距节点圆心小于半径 + 触屏容错；返回最近命中节点。 */
private fun hitNode(
    offset: Offset,
    view: HostView,
    positions: Map<String, Offset>,
    canvasWidth: Float,
    canvasHeight: Float,
    zoom: Float,
    density: Density,
): HostNode? {
    val logicalOffset = screenToLogical(offset, canvasWidth, canvasHeight, zoom)
    var best: HostNode? = null
    var bestDist = Float.MAX_VALUE
    view.nodes.forEach { node ->
        val logical = positions[node.id] ?: Offset(LAYOUT_W / 2f, LAYOUT_H / 2f)
        val dist = (logical - logicalOffset).getDistance()
        val hitRadius = with(density) { node.radiusDp.dp.toPx() + HIT_TOLERANCE_DP.dp.toPx() }
        if (dist <= hitRadius && dist < bestDist) {
            best = node
            bestDist = dist
        }
    }
    return best
}

/** 敌对边朱砂虚线：手动分段落线，不依赖平台 PathEffect；线宽 1dp，段 6dp / 隙 4dp。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDashedLine(
    start: Offset,
    end: Offset,
    color: androidx.compose.ui.graphics.Color,
    alpha: Float,
) {
    val delta = end - start
    val len = delta.getDistance()
    if (len < 1f) return
    val unit = Offset(delta.x / len, delta.y / len)
    var t = 0f
    val dash = DASH_LEN_DP.dp.toPx()
    val gap = DASH_GAP_DP.dp.toPx()
    while (t < len) {
        val t2 = minOf(t + dash, len)
        drawLine(
            color = color,
            start = Offset(start.x + unit.x * t, start.y + unit.y * t),
            end = Offset(start.x + unit.x * t2, start.y + unit.y * t2),
            strokeWidth = 1.dp.toPx(),
            alpha = alpha,
        )
        t = t2 + gap
    }
}

/** 确定性噪点散点：序号正弦 / 余弦定角定位，无随机态泄漏。 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDust(width: Float, height: Float) {
    repeat(DUST_COUNT) { i ->
        val angle = (i * 2.0 * PI / DUST_COUNT).toFloat()
        val x = width * (0.5f + 0.42f * cos(angle) * sin(i * 1.7f))
        val y = height * (0.5f + 0.42f * sin(angle) * cos(i * 1.3f))
        drawCircle(color = InkTokens.TEXT_TERTIARY, radius = 1.2f, center = Offset(x, y), alpha = 0.05f)
    }
}

/** 文字画笔跨帧复用；必须在 Composable 作用域持有，不能进 Canvas 绘制 lambda。 */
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

/** 一层节点硬顶（规格 D14：≤30 节点）。 */
private const val MAX_NODES: Int = 30

/** 力导向收敛步数：core 步进器单次调用内跑完的迭代轮数。 */
private const val LAYOUT_ITERATIONS: Int = 60

/** 敌对关系标签判据：抽取器产出的敌对标签均含「敌对」二字（古籍「敌对」；现代文「敌对」「追赶/敌对」）。 */
private const val HOSTILE_LABEL: String = "敌对"

/** 双指缩放倍率下限 / 上限。 */
private const val MIN_ZOOM: Float = 0.5f
private const val MAX_ZOOM: Float = 3f

/** 节点名标注与节点圆的竖向间距（dp）。 */
private const val TEXT_LABEL_GAP_DP: Int = 6

/** 触屏命中容错（dp）。 */
private const val HIT_TOLERANCE_DP: Int = 10

/** 宣纸噪点颗数。 */
private const val DUST_COUNT: Int = 28

/** 敌对虚线段长（dp）。 */
private const val DASH_LEN_DP: Int = 6

/** 敌对虚线间隙（dp）。 */
private const val DASH_GAP_DP: Int = 4

/** 节点半径基线（dp）。 */
private const val NODE_RADIUS_BASE: Float = 9f

/** 半径随 count 每档增量（dp）。 */
private const val NODE_RADIUS_PER_COUNT: Float = 0.6f
