package io.legado.app.ui.main

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.help.ChineseDict
import io.legado.app.help.artifact.entry.ArtifactEntry
import io.legado.app.help.artifact.seed.ArtifactSeedTable
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.person.AppearanceRecord
import io.legado.app.help.person.PersonDirectory
import io.legado.app.help.person.PersonProfile
import io.legado.app.help.person.graph.Appearance
import io.legado.app.help.person.graph.Edge
import io.legado.app.help.person.graph.Graph
import io.legado.app.help.person.graph.Node
import io.legado.app.help.person.graph.PersonGraphExtractor
import io.legado.app.help.person.ner.NerEntryRoute
import io.legado.app.model.ReadBook
import io.legado.app.ui.components.InkEmptyState
// 取色收口到组件 token：本页所有颜色只从 ComponentTokens 槽位取，禁止再内联 0x 裸色；与人物详情页同套口径。
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.utils.printOnDebug
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 人物关系图（D14）：取当前书正文抽人名与共现，Compose Canvas 自绘力导向「当前人 + 直连一层」。
 *
 * 路线：`docs/路线-D14-力导向Compose.md`——自研 Canvas、不引图库；力模型纯 Kotlin 可测，
 * 布局在协程算、绘制在主线程；一期只做一层展开，不动人物数据层。
 *
 * 旧 WebView 壳与第三方图库 JS 已随本 Compose 链路收口物理删除，本类不保留旧壳兼容层。
 */
class RelationActivity : AppCompatActivity() {

    @Volatile
    private var lastGraph: Graph? = null

    /** 文本所处年代锚点：路由 extra 优先，缺省回退共享锚点总线；无锚点为 null，不猜。 */
    @Volatile
    private var anchorYear: Int? = null

    @Volatile
    private var anchorLabel: String? = null

    /** 路由透传的当前人物名（人名气泡进关系图时带）；未带时一层切片回退提及次数最高者。 */
    private var centerName: String? = null

    /** 详情页「人物」入口透传的书卷主键（[NerEntryRoute.EXTRA_BOOK_URL]）；空 = 走阅读菜单 / 气泡链路的当前书。 */
    private var bookUrlExtra: String? = null

    /** Compose 展示态：抽取 / 缓存回填后驱动画布；空 = 骨架等待。 */
    private var viewState by mutableStateOf<RelationView?>(null)

    /** 空态文案：无正文 / 空图 / 抽取失败后置非空，挂既有 [InkEmptyState]；null = 未到空态（加载中或已出图）。 */
    private var emptyMessage by mutableStateOf<String?>(null)

    /** 整本 / 本章范围：沿用现役口径，默认整本；范围切换控件待 Compose 链路后续单补。 */
    private var scopeAll = true

    /** 中心人物关联名物（X5 接线）：内置种子表检索结果；空表交底部兜底条，不空白。 */
    private var artifactLinks by mutableStateOf<List<ArtifactEntry>>(emptyList())

    /** 名物关系折形（X8 接线）：类目 / 出处 / 名物-名物推断边；空视图交底部兜底条，不外抛。 */
    private var artifactView by mutableStateOf<ArtifactRelationView?>(null)

    /** X11：名物图谱快照（节点正名 + 推断边）；空快照交兜底条，不外抛炸关系图。 */
    private var graphSnapshot by mutableStateOf<ArtifactGraphSnapshot?>(null)

    /** X11：图谱当前锚点名物；默认首条在册名物，点邻居换锚后重算邻居 / 路径。 */
    private var graphAnchor by mutableStateOf<String?>(null)

    /** X11：锚点两跳邻居视图（按首跳关系分桶）；随锚点重算；null = 无在册名物。 */
    private var neighborView by mutableStateOf<ArtifactNeighborView?>(null)

    /** X11：锚点可达逐级路径清单；随锚点重算；空清单落兜底句，不空白。 */
    private var pathViews by mutableStateOf<List<ArtifactPathView>>(emptyList())

    /** 共现兜底图（Q-796）节点上限：有出场记录人物按出场条数降序截断，超量不收进画布。 */
    // 类体内不允许 const val（编译错），改用只读属性：本值仅运行期读取，无编译期常量折叠需求。
    private val FALLBACK_MAX_NODES = 40

    /** 共现兜底图（Q-796）边数上限：按共现章数权重降序截断，防力导向图边数爆炸拖慢布局。 */
    // 同上：类体内只读属性，避免 Const 'val' is only allowed on top level 编译错。
    private val FALLBACK_MAX_EDGES = 120

    /** 关系图底部关联名物条最多列 3 条：节点图上不堆长名物清单。 */
    private val RELATION_ARTIFACT_LIMIT = 3

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        centerName = intent.getStringExtra("name")?.takeIf { it.isNotBlank() }
        // 详情页人物入口按书卷主键透传；键与 [NerEntryRoute.EXTRA_BOOK_URL] 对齐，未带时回退当前阅读书。
        bookUrlExtra = intent.getStringExtra(NerEntryRoute.EXTRA_BOOK_URL)?.takeIf { it.isNotBlank() }
        // 锚点年代：气泡路由透传优先；未带时回退共享锚点总线，供图页标注与下传人物详情。
        anchorYear = intent.getIntExtra("anchorYear", Int.MIN_VALUE)
            .takeIf { it != Int.MIN_VALUE } ?: ContextAnchor.getYear()
        anchorLabel = intent.getStringExtra("anchorLabel")?.takeIf { it.isNotBlank() }
            ?: ContextAnchor.eraLabel()

        setContentView(ComposeView(this).apply {
            setContent {
                val view = viewState
                val empty = emptyMessage
                when {
                    view != null -> Box(Modifier.fillMaxSize()) {
                        RelationGraphCanvas(
                            view = view,
                            onSwitchCenter = ::switchCenter,
                            onOpenPerson = ::openPerson,
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                // 底部条背板取绢帛面 token：旧深黑半透明条是旧深色壳遗留，纸底主题下与人物详情卡面统一为 bgSurface；适用条件：仅作面板底色，不用于画布绘制层。
                                .background(ComponentTokens.bgSurface)
                                .padding(12.dp),
                        ) {
                            // X11：名物脉络面板（锚点 / 两跳邻居分桶 / 逐级路径）；无在册名物时面板不占行。
                            ArtifactGraphPanel(
                                neighborView = neighborView,
                                paths = pathViews,
                                anchorLabel = anchorLabel,
                                onNeighborClick = ::switchArtifactAnchor,
                            )
                            BasicText(
                                text = artifactStripText(),
                                // 底部名物条正文：二级墨色 token，纸底上可读；适用条件：条内概述文案，主名级内容才用 textPrimary。
                                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 12.sp),
                            )
                        }
                    }
                    // 抽取失败 / 空图 / 无正文：既有空态组件占位，带重试入口；骨架只在加载期出现，不长驻。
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

    /**
     * 书卷解析：详情页人物入口按 [NerEntryRoute.EXTRA_BOOK_URL] 透传的书卷主键查本地库；
     * 查无 / 未透传时回退 [ReadBook.book] 当前阅读书。两类来源都为空时返回 null，由 [buildGraph] 收束页面。
     */
    private fun resolveBook(): Book? {
        val url = bookUrlExtra
        if (!url.isNullOrBlank()) {
            runCatching { appDb.bookDao.getBook(url) }.getOrNull()?.let { return it }
        }
        return ReadBook.book
    }

    private fun buildGraph() {
        val book = resolveBook()
        if (book == null) {
            Toast.makeText(this, "先打开一本书", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        Coroutine.async {
            // D2 人物目录是纯 JVM 内存索引，无 Context 预热；抽取器与图谱模型均在 help.person.graph 包
            val text0 = readLocalText(book.bookUrl)
            val text = if (scopeAll || text0.isNullOrBlank()) text0
            else chapterTextOf(book, text0)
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
            // 同一本书同一段正文，抽一次就落盘；第二次进关系图直接读，不再整本重扫
            val key = cacheKey(book.bookUrl, scopeAll, text)
            val cached = readGraphCache(key)
            val graph = if (cached != null) {
                // 缓存里只有抽取快照，节点档案仍按 D2 现目录富化一遍；
                // 渲染用富化后重序列化的口径，避免落盘旧缓存把旧档案字段带回页面
                enrichGraph(graphFromJson(cached, book.name))
            } else {
                val extracted = PersonGraphExtractor.extract(this@RelationActivity, listOf(book.name to text), book.name)
                // 抽取只负责人名 / 共现；阵营、身份、生卒、称谓以 D2 档案为准覆盖富化
                val enriched = enrichGraph(extracted)
                writeGraphCache(key, toJson(enriched))
                enriched
            }
            // Q-796 兜底：缓存 JSON / 抽取链路都出空图时，用整本出场表自建共现图；
            // 原两条路径优先级不变（缓存 JSON > 抽取器），本兜底只在节点为空时最后介入，不回写缓存、不改原装配口径。
            val assembled = if (graph.nodes.isEmpty()) {
                buildGraphFromAppearances(book.name)?.let { enrichGraph(it) } ?: graph
            } else {
                graph
            }
            lastGraph = assembled
            if (assembled.nodes.isEmpty()) {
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
            onUi {
                // 一层切片：当前人 + 直连一层；超 60 人按共现权重截断（规则见 RelationLayerSelect）。
                viewState = RelationLayerSelect.select(assembled, centerName)
                // 中心人物（路由透传名缺省时取一层首节点）关联名物检索；空表由底部条兜底。
                val center = centerName ?: assembled.nodes.firstOrNull()?.name
                artifactLinks = artifactLinksFor(center)
                // X8：在名单之上折出名物类目 / 出处 / 推断关系边；桥内异常退兜底视图。
                val builtView = ArtifactRelationBridge.build(artifactLinks)
                artifactView = builtView
                // X11：推断边折成图谱快照；锚点默认首条在册名物，邻居分桶 / 逐级路径随锚点重算。
                graphSnapshot = ArtifactGraphProjection.buildSnapshot(artifactLinks, builtView.links)
                reloadArtifactGraph()
            }
        }.onError {
            it.printOnDebug()
            onUi { emptyMessage = "关系图加载失败，点下方重试" }
        }
    }

    /** 空态重试：清掉空态与旧视图后重走抽取 / 缓存链路；重试期间回到加载骨架，不出常驻空态。 */
    private fun reloadGraph() {
        emptyMessage = null
        viewState = null
        // X11：重抽前清旧名物脉络，防上一本书的快照 / 锚点残留进新图。
        graphSnapshot = null
        graphAnchor = null
        neighborView = null
        pathViews = emptyList()
        buildGraph()
    }

    /** 单击换中心：旧一层收回，以被点节点为新中心重新展开一层（路线 §三.3 ①）。 */
    private fun switchCenter(node: ForceNode) {
        val graph = lastGraph ?: return
        viewState = RelationLayerSelect.switchCenter(graph, node.id)
    }

    /** 双击进人物详情：沿用现役 PersonDetailActivity 路由口径（同名主键 + 锚点年代透传）。 */
    private fun openPerson(node: ForceNode) {
        val graph = lastGraph
        val source = graph?.nodes?.firstOrNull { it.id == node.id || it.name == node.name }
        val arr = JSONArray()
        source?.appearances?.forEach { a ->
            val o = JSONObject()
            o.put("chapter", a.chapter)
            o.put("text", a.text)
            arr.put(o)
        }
        // 同名消歧：把 D2 主键一并带到详情页，详情页按主键精确定位同名者；
        // 图页所持锚点年代继续下传，详情页据此标注所处年代。
        val personId = PersonProfile.profileOf(node.name)?.personId
        val intent = Intent(this, PersonDetailActivity::class.java)
            .putExtra("name", node.name)
            .putExtra("appearances", arr.toString())
        personId?.let { intent.putExtra("personId", it) }
        anchorYear?.let { intent.putExtra("anchorYear", it) }
        anchorLabel?.let { intent.putExtra("anchorLabel", it) }
        startActivity(intent)
    }

    /** 用 D2 档案批量富化图谱节点；抽取器产出的共现次数与出场段落原样保留。 */
    private fun enrichGraph(graph: Graph): Graph =
        graph.copy(nodes = graph.nodes.map { enrichNode(it) })

    private fun enrichNode(node: Node): Node {
        val d2 = PersonProfile.profileOf(node.name) ?: return node
        val calls = buildList {
            d2.courtesyName?.let { add("字 $it") }
            d2.styleName?.let { add("号 $it") }
            addAll(d2.titles)
            addAll(d2.aliases)
        }.filter { it.isNotBlank() }.distinct()
        val span = formatLifeSpan(d2.birthYear, d2.deathYear)
        return node.copy(
            faction = d2.nationality.takeIf { it.isNotBlank() && it != "?" } ?: node.faction,
            identity = d2.identity.takeIf { it.isNotBlank() } ?: node.identity,
            lifeSpan = if (span != "生卒无载") span else node.lifeSpan,
            aliases = calls.ifEmpty { node.aliases },
        )
    }

    /**
     * 出场表兜底装配（Q-796）：JSON 缓存与抽取链路均出空图时，用整本出场表自建共现图。
     * 只读出场表：节点 = 有出场记录的在册人物（出场条数降序取前 [FALLBACK_MAX_NODES]）；
     * 边 = 共现章数 ≥1 的直连对（权重 = 共现章数，降序取前 [FALLBACK_MAX_EDGES]）。
     * 不写出场表、不写图谱缓存；档案富化仍交既有 [enrichGraph]。返回 null 表示出场表无可建图人物。
     */
    private fun buildGraphFromAppearances(bookName: String): Graph? {
        // 出场登记只收档案命中的 personId（扫描器未命中即跳过），故遍历在册档案核对出场记录即可覆盖全表，无需在档案侧新增枚举入口。
        val persons = PersonDirectory.allRecords().map { profile ->
            val records = runCatching { PersonDirectory.appearancesOf(profile.personId) }
                .getOrElse { emptyList() }
            profile to records
        }.filter { it.second.isNotEmpty() }
        // 出场表为空：返回 null 交回既有空态文案，不新增空白态、不造占位节点。
        if (persons.isEmpty()) return null
        // 节点按出场条数降序截断；同数按 personId 升序定序，结果不依赖 Map 遍历序。
        val kept = persons
            .sortedWith(
                compareByDescending<Pair<PersonProfile, List<AppearanceRecord>>> { it.second.size }
                    .thenBy { it.first.personId },
            )
            .take(FALLBACK_MAX_NODES)
        val nodeById = kept.associate { (profile, records) ->
            // 档案本名缺失时用 personId 尾 6 位兜底，不猜名、不补约字；短 id takeLast(6) 自然取全串。
            val name = profile.name.takeIf { it.isNotBlank() }
                ?: "人物#${profile.personId.takeLast(6)}"
            val appearances = records.take(2).map { Appearance(it.chapterTitle, it.line) }
            profile.personId to Node(
                id = profile.personId,
                name = name,
                faction = "",
                count = records.size,
                appearances = appearances,
            )
        }
        // 共现边：对每个保留人物查同章同现；端点不在保留节点集内的边丢弃，避免悬空端点。
        val edgeSeen = HashSet<String>()
        val edges = ArrayList<Edge>()
        for ((profile, _) in kept) {
            val co = runCatching { PersonDirectory.coAppearedPersonIds(profile.personId, FALLBACK_MAX_NODES) }
                .getOrElse { emptyList() }
            for ((otherId, chapters) in co) {
                // 共现章数 ≥1 才成边；共现查询按非空章集返回，此处为兜底口径再挡一道 0 章。
                if (chapters < 1) continue
                if (otherId !in nodeById) continue
                // 无向边去重：两人互查各返回一次，按键序拼接的键只留一条，不画双向重边。
                val key = if (profile.personId < otherId) "${profile.personId}::$otherId" else "$otherId::${profile.personId}"
                if (!edgeSeen.add(key)) continue
                edges.add(Edge(profile.personId, otherId, chapters, "同现", emptyList()))
            }
        }
        // 边按权重（共现章数）降序截断；同权按 source/target 升序定序，结果确定。
        val sortedEdges = edges
            .sortedWith(
                compareByDescending<Edge> { it.weight }
                    .thenBy { it.source }
                    .thenBy { it.target },
            )
            .take(FALLBACK_MAX_EDGES)
        return Graph(nodeById.values.toList(), sortedEdges, bookName)
    }

    /**
     * X11：按当前锚点重算两跳邻居分桶与逐级路径；快照为空 / 锚点缺失时清空视图并落兜底条。
     * 锚点不在节点表内（换书 / 快照刷新）回退首条在册名物，不保留悬空锚点。
     */
    private fun reloadArtifactGraph() {
        val snapshot = graphSnapshot
        if (snapshot == null || snapshot.nodes.isEmpty()) {
            neighborView = null
            pathViews = emptyList()
            graphAnchor = null
            return
        }
        val anchor = graphAnchor?.takeIf { it in snapshot.nodes } ?: snapshot.nodes.first()
        graphAnchor = anchor
        neighborView = ArtifactGraphProjection.neighborsOf(snapshot, anchor)
        pathViews = ArtifactGraphProjection.pathsFrom(snapshot, anchor)
    }

    /** X11：点邻居名物换锚点：旧脉络收回，以被点节点为新锚点重算邻居 / 路径（可连续走链）。 */
    private fun switchArtifactAnchor(name: String) {
        graphAnchor = name
        reloadArtifactGraph()
    }

    /**
     * 中心人物关联名物检索（X5 接线）：内置种子名物表按本名逐字 / 别名 / 摘要 / 释义 / 出处
     * 句中含称谓命中；异常退空表，交底部兜底条，不外抛炸关系图。
     */
    private fun artifactLinksFor(name: String?): List<ArtifactEntry> = runCatching {
        val term = name?.trim()?.takeIf { it.length >= 2 } ?: return@runCatching emptyList()
        ArtifactSeedTable.entries.flatMap { it.value }.filter { entry ->
            entry.name == term || entry.aliases.contains(term) ||
                entry.headline.contains(term) || entry.body.contains(term) || entry.source.contains(term)
        }
    }.getOrElse { emptyList() }

    /**
     * 底部名物条文案（X8）：在册名物名单一行 + 推断关系牵连一行；
     * 无在册名物 / 桥接异常落既有兜底文案，不空白、不崩。关系标签取内核四类中文 wire（同指 / 上下位 / 共现 / 引证）。
     */
    private fun artifactStripText(): String {
        val view = artifactView ?: return "暂无在册名物关联"
        if (view.items.isEmpty()) return view.emptyReason ?: "暂无在册名物关联"
        val names = view.items.take(RELATION_ARTIFACT_LIMIT).joinToString(" · ") { it.entry.name }
        val relations = view.links.take(RELATION_ARTIFACT_LIMIT)
            .joinToString("；") { "${it.leftName}⇄${it.rightName}·${it.kind.wire}" }
        return buildString {
            append("关联名物　").append(names)
            if (relations.isNotEmpty()) append("\n牵连　").append(relations)
        }
    }

    /**
     * X11：名物脉络面板（底部条之上）。展示锚点名物、两跳邻居分桶（关系 wire + 跳数）、
     * 逐级路径（链长 + 成句）；邻居名可点换锚点，链路可连续走。锚点年代取共享锚点总线透传标签，
     * 无锚点落「年代未载」，不猜年份。邻居 / 路径查询异常由投影件收口为兜底理由行，不外抛。
     */
    @Composable
    private fun ArtifactGraphPanel(
        neighborView: ArtifactNeighborView?,
        paths: List<ArtifactPathView>,
        anchorLabel: String?,
        onNeighborClick: (String) -> Unit,
    ) {
        val view = neighborView ?: return
        val era = anchorLabel?.takeIf { it.isNotBlank() } ?: "年代未载"
        BasicText(
            text = "所处年代　$era",
            // 年代标签：二级墨色，标签层级低于锚点主名；适用条件：面板内说明性前缀，不承担主信息可读级。
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 11.sp),
            modifier = Modifier.padding(bottom = 4.dp),
        )
        BasicText(
            text = "锚点　${view.anchor}",
            // 锚点主名：主字墨色 token，节点主名级别；适用条件：面板内首行主信息，点击换锚能力原样保留。
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 12.sp),
            modifier = Modifier.padding(bottom = 4.dp),
        )

        val reason = view.fallbackReason
        if (reason != null) {
            BasicText(
                text = "脉络　$reason",
                // 兜底理由行：三级辅助墨色，弱化不抢主信息；适用条件：投影件收口的异常 / 缺数据理由文案。
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
            )
            return
        }

        view.buckets.forEach { bucket ->
            BasicText(
                text = "${bucket.relationWire}（${bucket.neighbors.size}）",
                // 关系分桶小标题：二级墨色，标签层级低于锚点主名；适用条件：分桶分组前缀，不含可点节点名。
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 11.sp),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
            bucket.neighbors.forEach { neighbor ->
                BasicText(
                    text = "· ${neighbor.name}（${neighbor.hops}跳）",
                    // 可点邻居名：主字墨色，与详情页邻居行同层级；适用条件：可连续走链的节点名，点击回调不改。
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 11.sp),
                    modifier = Modifier
                        .padding(bottom = 2.dp)
                        .clickable { onNeighborClick(neighbor.name) },
                )
            }
        }

        if (paths.isEmpty()) {
            BasicText(
                text = "暂无可达牵连路径",
                // 空路径兜底句：三级辅助墨色；适用条件：邻居 / 路径为空时的占位文案，原文案照旧、不留白屏。
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
                modifier = Modifier.padding(top = 4.dp),
            )
            return
        }
        paths.forEach { path ->
            BasicText(
                text = "链 ${path.length} 跳　${path.sentence}",
                // 逐级路径成句：主字墨色；适用条件：可达路径主句，链长与成句原样透传不缩写。
                style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 11.sp),
                modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
            )
            path.candidates.forEach { candidate ->
                BasicText(
                    text = "另途　${candidate.sentence}（${candidate.length}跳）",
                    // 另途候选句：三级辅助墨色、字号最小一档；适用条件：主句之外的备选路径，层级低于主句。
                    style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 10.sp),
                    modifier = Modifier.padding(bottom = 2.dp),
                )
            }
        }
    }

    /** 生卒年格式化：公元前用「前 N」，生卒双全都算岁数；无载标「?」。 */
    private fun formatLifeSpan(birth: Int?, death: Int?): String {
        if (birth == null && death == null) return "生卒无载"
        val b = fmtYear(birth)
        val d = fmtYear(death)
        return if (birth != null && death != null) "$b — $d（${death - birth}岁）" else "$b — $d"
    }

    private fun fmtYear(y: Int?): String =
        y?.let { if (it <= 0) "前${1 - it}" else "$it" } ?: "?"

    private fun onUi(block: () -> Unit) {
        runOnUiThread(block)
    }

    /** 本地 TXT 直读，够内置古籍用 */
    private fun readLocalText(bookUrl: String): String? {
        return runCatching {
            val uri = Uri.parse(bookUrl)
            val path = uri.path ?: return null
            val f = File(path)
            if (!f.exists() || f.length() == 0L) return null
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

    /** 取当前阅读位置的本章正文 */
    private fun chapterTextOf(book: io.legado.app.data.entities.Book, full: String): String {
        return runCatching {
            val ch = book.durChapterTitle?.takeIf { it.isNotBlank() } ?: return@runCatching full
            val idx = full.indexOf(ch)
            if (idx < 0) full else full.substring(idx, minOf(full.length, idx + 4000))
        }.getOrDefault(full)
    }

    /** 书 + 范围 + 正文指纹，正文只取首尾各 200 字算散列，避免整本 hashCode 拖时间 */
    private fun cacheKey(bookUrl: String?, all: Boolean, text: String): String {
        val sig = text.length.toString() + text.take(200) + text.takeLast(200)
        return "${bookUrl.hashCode()}_${all}_${sig.hashCode()}"
    }

    private fun cacheDir(): File = File(filesDir, "rel_graph").apply { if (!exists()) mkdirs() }

    private fun readGraphCache(key: String): String? = runCatching {
        val f = File(cacheDir(), "$key.json")
        if (!f.exists()) null else f.readText()
    }.getOrNull()

    private fun writeGraphCache(key: String, json: String) {
        runCatching {
            val dir = cacheDir()
            // 只留最近 40 份，免得越积越多
            val files = dir.listFiles()?.sortedBy { it.lastModified() } ?: emptyList()
            if (files.size > 40) files.take(files.size - 40).forEach { it.delete() }
            File(dir, "$key.json").writeText(json)
        }
    }

    /** 缓存里只有 JSON，还原出图谱供点节点打开人物详情 */
    private fun graphFromJson(json: String, source: String): Graph {
        val nodes = ArrayList<Node>()
        val edges = ArrayList<Edge>()
        runCatching {
            val root = JSONObject(json)
            val na = root.optJSONArray("nodes") ?: JSONArray()
            for (i in 0 until na.length()) {
                val o = na.getJSONObject(i)
                val ap = ArrayList<Appearance>()
                o.optJSONArray("appearances")?.let { arr ->
                    for (j in 0 until arr.length()) {
                        val a = arr.getJSONObject(j)
                        ap.add(
                            Appearance(
                                a.optString("chapter"),
                                a.optString("text"),
                            ),
                        )
                    }
                }
                val al = ArrayList<String>()
                o.optJSONArray("aliases")?.let { arr ->
                    for (j in 0 until arr.length()) al.add(arr.getString(j))
                }
                nodes.add(
                    Node(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        faction = o.optString("faction"),
                        count = o.optInt("count"),
                        appearances = ap,
                        identity = o.optString("identity"),
                        lifeSpan = o.optString("lifeSpan"),
                        aliases = al,
                    ),
                )
            }
            val ea = root.optJSONArray("edges") ?: JSONArray()
            for (i in 0 until ea.length()) {
                val o = ea.getJSONObject(i)
                edges.add(
                    Edge(
                        source = o.optString("source"),
                        target = o.optString("target"),
                        weight = o.optInt("weight"),
                        label = o.optString("label"),
                        chapters = emptyList(),
                    ),
                )
            }
        }
        return Graph(nodes, edges, source)
    }

    private fun toJson(graph: Graph): String {
        val root = JSONObject()
        root.put("source", graph.source)
        anchorLabel?.takeIf { it.isNotBlank() }?.let { root.put("anchorLabel", it) }
        val nodeArr = JSONArray()
        graph.nodes.forEach { n ->
            val o = JSONObject()
            o.put("id", n.id)
            o.put("name", n.name)
            o.put("faction", n.faction)
            o.put("count", n.count)
            o.put("identity", n.identity)
            o.put("lifeSpan", n.lifeSpan)
            val al = JSONArray()
            n.aliases.forEach { al.put(it) }
            o.put("aliases", al)
            // 注音走通用字库词级 / 字级读音；D2 冻结 API 不含拼音，旧 PersonPinyin 随扁平栈断开
            o.put("pinyin", ChineseDict.pinyinOfWord(this@RelationActivity, n.name))
            val ap = JSONArray()
            n.appearances.take(2).forEach { a ->
                val ao = JSONObject()
                ao.put("chapter", a.chapter)
                ao.put("text", a.text)
                ap.put(ao)
            }
            o.put("appearances", ap)
            nodeArr.put(o)
        }
        root.put("nodes", nodeArr)
        val edgeArr = JSONArray()
        graph.edges.forEach { e ->
            val o = JSONObject()
            o.put("source", e.source)
            o.put("target", e.target)
            o.put("weight", e.weight)
            o.put("label", e.label)
            edgeArr.put(o)
        }
        root.put("edges", edgeArr)
        return root.toString()
    }
}
