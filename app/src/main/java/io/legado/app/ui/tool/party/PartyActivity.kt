package io.legado.app.ui.tool.party

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.graph.ForceLink
import io.legado.app.ui.components.graph.ForceNode
import io.legado.app.ui.components.graph.ForceGraphCanvas
import io.legado.app.ui.components.graph.RelationView
import io.legado.app.utils.printOnDebug
import org.json.JSONArray
import org.json.JSONObject

/**
 * D19 党史研究工具 · 四 Tab Compose 宿主（规格：`docs/问题清单.md:153` D19；路线 `docs/路线-D19-党史.md`）。
 *
 * 四 Tab：时间轴 / 根据地 / 长征 / 人物（行内 ⑥ 入口口径）。关键会议全景作为时间轴 Tab 内的比较卡片段；
 * 会议 Tab 归属属路线 §2.3 待裁项，本件不另立 Tab。
 *
 * 复用边界（路线 §4.3 / §4.4）：
 *  - 人物关系网只把数据层产出的 [io.legado.app.help.person.graph.Graph] 喂给 D14 既有
 *    [ForceGraphCanvas]，不造第二套力导向、不改渲染代码；
 *  - 根据地多边形 / 长征箭头的贴地形渲染归 D17 地图壳，本宿主只消费数据层条目做列表 / 卡片展示；
 *  - 反事实推演仅四渡赤水一例：场景数据进 [ChishuiGuard] 闸门，未过闸或缺标注的结论不展示；
 *    其余 16 段长征只展示，不接推演引擎。
 *
 * 合规：史料条目必带来源；缺出处条目在数据装载期已被数据层挡下；本宿主不补编地名 / 日期 / 兵力，
 * 可选字段缺失统一回落「待核」。只用公开出版物与公版信息，不引入内部 / 涉密数据。
 *
 * 数据通道：assets `topics/cpc/` 下 events / intl_events / base_areas / long_march /
 * conferences / relations / chishui_phases；在册条目逐条带来源，缺片走空态迂回，不造占位条目。
 */
class PartyActivity : AppCompatActivity() {

    /** 装配快照；null = 装载中（骨架）。 */
    private var data by mutableStateOf<PartyTopicService.TopicData?>(null)

    /** 空态 / 错误文案；null = 未到空态。 */
    private var emptyMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                val snapshot = data
                val empty = emptyMessage
                when {
                    snapshot != null -> PartyHost(data = snapshot)
                    empty != null -> InkEmptyState(
                        message = empty,
                        state = ComponentVisualState.EMPTY,
                        actionLabel = "重新加载",
                        onAction = ::reload,
                        modifier = Modifier.fillMaxSize(),
                    )
                    else -> PartySkeleton()
                }
            }
        })
        loadTopic()
    }

    /** 读 assets JSON → 纯 JVM Map/List → 门面装配；IO 协程读取，结果回主线程。 */
    private fun loadTopic() {
        Coroutine.async {
            val cpcEvents = readList("events.json", "events")
            val intlEvents = readList("intl_events.json", "events")
            val areas = readList("base_areas.json", "areas")
            val march = readList("long_march.json", "segments")
            val conferences = readList("conferences.json", "conferences")
            val relations = readObject("relations.json")
                ?.let { toPlain(it) as? Map<String, Any?> }
                ?: emptyMap<String, Any?>()
            val scenario = readObject("chishui_phases.json")
                ?.let { toPlain(it) as? Map<String, Any?> }
                ?: emptyMap<String, Any?>()
            PartyTopicService.load(
                eventsRaw = cpcEvents + intlEvents,
                areasRaw = areas,
                marchRaw = march,
                conferenceRaw = conferences,
                relationPersonRaw = PartyMaps.list(relations, "persons"),
                relationEdgeRaw = PartyMaps.list(relations, "edges"),
                scenarioRaw = scenario,
            )
        }.onSuccess { snapshot ->
            data = snapshot
        }.onError {
            it.printOnDebug()
            emptyMessage = "党史专题加载失败，点下方重试"
        }
    }

    private fun reload() {
        emptyMessage = null
        data = null
        loadTopic()
    }

    // ── assets JSON 读取（org.json → 纯 Kotlin Map/List，供纯 JVM 数据层消费） ──────────────

    private fun readObject(file: String): JSONObject? = runCatching {
        val text = assets.open("topics/cpc/$file").bufferedReader().use { it.readText() }
        JSONObject(text)
    }.getOrNull()

    private fun readList(file: String, key: String): List<Any?> {
        val obj = readObject(file) ?: return emptyList()
        val arr = obj.optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).map { toPlain(arr.opt(it)) }
    }

    private fun toPlain(value: Any?): Any? = when (value) {
        is JSONObject -> value.keys().asSequence().associateWith { k -> toPlain(value.opt(k)) }
        is JSONArray -> (0 until value.length()).map { toPlain(value.opt(it)) }
        JSONObject.NULL -> null
        else -> value
    }
}

// ───────────────────────────── Compose 宿主 ─────────────────────────────

private enum class PartyTab(val label: String) {
    TIMELINE("时间轴"),
    AREAS("根据地"),
    MARCH("长征"),
    RELATIONS("人物"),
}

@Composable
private fun PartyHost(data: PartyTopicService.TopicData) {
    var tab by remember { mutableStateOf(PartyTab.TIMELINE) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE)
            .safeDrawingPadding(),
    ) {
        Column(Modifier.fillMaxSize()) {
            PartyHeader()
            PartyTabRow(selected = tab, onSelect = { tab = it })
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (tab) {
                    PartyTab.TIMELINE -> TimelineTab(data)
                    PartyTab.AREAS -> AreasTab(data)
                    PartyTab.MARCH -> MarchTab(data)
                    PartyTab.RELATIONS -> RelationsTab(data)
                }
            }
            PartyFooter()
        }
    }
}

@Composable
private fun PartyHeader() {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        BasicText(
            text = "党 史 研 究",
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = InkTokens.TEXT_PRIMARY,
                letterSpacing = 4.sp,
            ),
        )
        BasicText(
            text = "百年双线 · 根据地变迁 · 长征路线 · 人物关系（史料均标注出处）",
            style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun PartyTabRow(selected: PartyTab, onSelect: (PartyTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PartyTab.entries.forEach { entry ->
            val active = entry == selected
            Box(
                modifier = Modifier
                    .clickable { onSelect(entry) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                BasicText(
                    text = entry.label,
                    style = TextStyle(
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 13.sp,
                        color = if (active) InkTokens.BRAND_GOLD else InkTokens.TEXT_SECONDARY,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PartyFooter() {
    BasicText(
        text = "合规口径：仅收录公开出版物与公版信息；推演结论仅四渡赤水一例并标注非史实。",
        style = TextStyle(fontSize = 9.sp, color = InkTokens.TEXT_TERTIARY),
        modifier = Modifier.padding(16.dp, 8.dp),
    )
}

// ── 时间轴 Tab ──────────────────────────────────────────────────────────

@Composable
private fun TimelineTab(data: PartyTopicService.TopicData) {
    var eventSheet by remember { mutableStateOf<PartyEvent?>(null) }
    val allEvents = data.timeline.events
    val years = remember(allEvents) { allEvents.map { it.year }.distinct().sorted() }
    var selectedYear by remember { mutableStateOf<Int?>(null) }
    val visible = remember(allEvents, selectedYear) {
        if (selectedYear == null) allEvents else allEvents.filter { it.year == selectedYear }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val cpc = PartyTimeline.byLine(visible, EventLine.CPC)
        val international = PartyTimeline.byLine(visible, EventLine.INTERNATIONAL)

        if (allEvents.isEmpty()) {
            InkEmptyState(
                message = "时间轴条目待补",
                state = ComponentVisualState.EMPTY,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            YearScrubRow(years = years, selected = selectedYear, onSelect = { selectedYear = it })
            TimelineLineBlock(
                title = "上行 · 中共党史",
                color = InkTokens.BRAND_GOLD,
                events = cpc,
                onOpen = { eventSheet = it },
            )
            TimelineLineBlock(
                title = "下行 · 国际共运",
                color = InkTokens.BRAND_COPPER,
                events = international,
                onOpen = { eventSheet = it },
            )
            ConferenceSection(data)
        }
    }

    eventSheet?.let { event ->
        InkHalfSheet(
            visible = true,
            onDismiss = { eventSheet = null },
            title = event.title,
            source = event.source,
            content = {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                BasicText(
                    text = event.summary,
                    style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_PRIMARY),
                )
                event.place?.takeIf { it.isNotBlank() }?.let { place ->
                    BasicText(
                        text = "地点：$place",
                        style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                event.confidence?.takeIf { it.isNotBlank() }?.let { confidence ->
                    BasicText(
                        text = "口径：$confidence",
                        style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            }
        )
    }
}

/** 年代横排筛选行：点选年份切到本年条目；「全部」回落双线全量。 */
@Composable
private fun YearScrubRow(years: List<Int>, selected: Int?, onSelect: (Int?) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .clickable { onSelect(null) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            BasicText(
                text = "全部",
                style = TextStyle(
                    fontSize = 12.sp,
                    color = if (selected == null) InkTokens.BRAND_GOLD else InkTokens.TEXT_SECONDARY,
                    fontWeight = if (selected == null) FontWeight.Bold else FontWeight.Normal,
                ),
            )
        }
        years.forEach { year ->
            val active = year == selected
            Box(
                modifier = Modifier
                    .clickable { onSelect(year) }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                BasicText(
                    text = "$year",
                    style = TextStyle(
                        fontSize = 12.sp,
                        color = if (active) InkTokens.BRAND_GOLD else InkTokens.TEXT_SECONDARY,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}

@Composable
private fun TimelineLineBlock(
    title: String,
    color: androidx.compose.ui.graphics.Color,
    events: List<PartyEvent>,
    onOpen: (PartyEvent) -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = color,
            ),
        )
        if (events.isEmpty()) {
            BasicText(
                text = "本条线条目待补",
                style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_TERTIARY),
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            events.sortedBy { it.year }.forEach { event ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(event) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "${event.year}",
                        style = TextStyle(fontSize = 12.sp, color = InkTokens.BRAND_COPPER),
                        modifier = Modifier.width(44.dp),
                    )
                    BasicText(
                        text = event.title,
                        style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_PRIMARY),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }
}

/** 关键会议横排比较卡片段（④）；会议 Tab 归属待裁，暂挂时间轴 Tab 内。 */
@Composable
private fun ConferenceSection(data: PartyTopicService.TopicData) {
    if (data.conferencesEmpty) return
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        BasicText(
            text = "关键会议",
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            data.conferences.conferences.forEach { conf -> ConferenceCard(conf) }
        }
    }
}

@Composable
private fun ConferenceCard(conf: Conference) {
    Column(
        modifier = Modifier
            .width(240.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(InkTokens.BG_SURFACE)
            .padding(12.dp),
    ) {
        BasicText(
            text = conf.name,
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = InkTokens.TEXT_PRIMARY,
            ),
        )
        BasicText(
            text = listOfNotNull(
                ConferenceBoard.orPending(conf.place),
                conf.year?.toString() ?: ConferenceBoard.PENDING,
                ConferenceBoard.orPending(conf.attendees),
            ).joinToString(" · "),
            style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
            modifier = Modifier.padding(top = 3.dp),
        )
        BasicText(
            text = "决议：${ConferenceBoard.orPending(conf.resolution)}",
            style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 16.sp),
            modifier = Modifier.padding(top = 6.dp),
        )
        BasicText(
            text = "意义：${ConferenceBoard.orPending(conf.significance)}",
            style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY, lineHeight = 16.sp),
            modifier = Modifier.padding(top = 3.dp),
        )
        conf.source?.takeIf { it.isNotBlank() }?.let { source ->
            BasicText(
                text = "出处：$source",
                style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY, lineHeight = 14.sp),
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

// ── 根据地 Tab ────────────────────────────────────────────────────────────

@Composable
private fun AreasTab(data: PartyTopicService.TopicData) {
    val areas = data.areas.areas
    if (areas.isEmpty()) {
        InkEmptyState(
            message = "根据地区域待补",
            state = ComponentVisualState.EMPTY,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    val years = remember(areas) { areas.map { it.year }.distinct().sorted() }
    var selectedYear by remember { mutableStateOf(years.last()) }
    val atYear = BaseAreaLayer.areasAtYear(areas, selectedYear)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            years.forEach { year ->
                val active = year == selectedYear
                Box(
                    modifier = Modifier
                        .clickable { selectedYear = year }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    BasicText(
                        text = "$year",
                        style = TextStyle(
                            fontSize = 12.sp,
                            color = if (active) InkTokens.BRAND_GOLD else InkTokens.TEXT_SECONDARY,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        ),
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            BasicText(
                text = "当前年代：$selectedYear",
                style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_TERTIARY),
            )
        }
        if (atYear.isEmpty()) {
            InkEmptyState(
                message = "该年代无在册根据地",
                state = ComponentVisualState.EMPTY,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            atYear.forEach { area ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    BasicText(
                        text = area.name,
                        style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_PRIMARY),
                    )
                    area.note?.takeIf { it.isNotBlank() }?.let { note ->
                        BasicText(
                            text = note,
                            style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                            modifier = Modifier.padding(top = 3.dp),
                        )
                    }
                    BasicText(
                        text = "出处：${area.source}",
                        style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

// ── 长征 Tab ─────────────────────────────────────────────────────────────

@Composable
private fun MarchTab(data: PartyTopicService.TopicData) {
    var segmentSheet by remember { mutableStateOf<MarchSegment?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val segments = data.march.segments.sortedBy { it.segIndex }
        if (segments.isEmpty()) {
            InkEmptyState(
                message = "长征路线待补",
                state = ComponentVisualState.EMPTY,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            segments.forEach { segment ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { segmentSheet = segment }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "${segment.segIndex}",
                        style = TextStyle(fontSize = 12.sp, color = InkTokens.BRAND_GOLD),
                        modifier = Modifier.width(28.dp),
                    )
                    Column(Modifier.padding(start = 8.dp)) {
                        BasicText(
                            text = segment.name,
                            style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_PRIMARY),
                        )
                        BasicText(
                            text = "${segment.fromPlace} → ${segment.toPlace ?: ConferenceBoard.PENDING}",
                            style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                        )
                    }
                }
            }
            ChishuiPanel(data)
        }
    }

    segmentSheet?.let { segment ->
        InkHalfSheet(
            visible = true,
            onDismiss = { segmentSheet = null },
            title = segment.name,
            source = segment.source,
            content = {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                BasicText(
                    text = "起讫：${segment.fromPlace} → ${segment.toPlace ?: ConferenceBoard.PENDING}",
                    style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_PRIMARY),
                )
                BasicText(
                    text = "里程：${segment.mileage ?: ConferenceBoard.PENDING}　" +
                        "天数：${segment.days ?: ConferenceBoard.PENDING}　" +
                        "海拔：${segment.altitude ?: ConferenceBoard.PENDING}",
                    style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                    modifier = Modifier.padding(top = 6.dp),
                )
                BasicText(
                    text = "原始电文：${segment.telegram ?: ConferenceBoard.PENDING}",
                    style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            }
        )
    }
}

/**
 * 四渡赤水反事实特例面板：仅当场景通过 [ChishuiGuard.validate] 闸门（标注逐字一致 +
 * phase 齐备）才展示；闸门未过则整段隐藏，不把未过闸结论按史实口径呈现。
 */
@Composable
private fun ChishuiPanel(data: PartyTopicService.TopicData) {
    val scenario = data.scenario
    val guard = data.scenarioGuard
    if (scenario == null || guard == null || !guard.ok) return

    Column(Modifier.padding(16.dp, 12.dp)) {
        BasicText(
            text = "四渡赤水 · 反事实推演场景",
            style = TextStyle(
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = InkTokens.TEXT_ACCENT,
            ),
        )
        BasicText(
            text = ChishuiGuard.DISCLAIMER,
            style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_ACCENT),
            modifier = Modifier.padding(top = 4.dp),
        )
        scenario.phases.forEach { phase ->
            Column(Modifier.padding(top = 8.dp)) {
                BasicText(
                    text = phase.name,
                    style = TextStyle(fontSize = 12.sp, color = InkTokens.TEXT_PRIMARY),
                )
                if (phase.crossings.isNotEmpty()) {
                    BasicText(
                        text = "渡口：${phase.crossings.joinToString(" / ")}",
                        style = TextStyle(fontSize = 11.sp, color = InkTokens.TEXT_SECONDARY),
                    )
                }
            }
        }
        BasicText(
            text = "其余 16 段长征只作史实展示，不进入反事实推演。",
            style = TextStyle(fontSize = 10.sp, color = InkTokens.TEXT_TERTIARY),
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

// ── 人物关系 Tab ─────────────────────────────────────────────────────────

@Composable
private fun RelationsTab(data: PartyTopicService.TopicData) {
    val graph = data.relations.graph
    if (graph.nodes.isEmpty()) {
        InkEmptyState(
            message = "人物关系名册待补（核心圈 + L1 手校名单）",
            state = ComponentVisualState.EMPTY,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    val view = remember(graph) { graph.toRelationView() }
    ForceGraphCanvas(
        view = view,
        modifier = Modifier.fillMaxSize(),
        onSwitchCenter = { /* 党史名册为固定整体图，不做一层切片换中心 */ },
        onOpenPerson = { /* 党史人物详情路由待 D2 目录口径补齐，本宿主不跳转 */ },
    )
}

/** 数据层 [io.legado.app.help.person.graph.Graph] → D14 展示模型 [RelationView]；只换数据，不改渲染。 */
private fun io.legado.app.help.person.graph.Graph.toRelationView(): RelationView {
    val nodes = nodes.map { node ->
        ForceNode(
            id = node.id,
            name = node.name,
            faction = node.faction,
            count = node.count,
            identity = node.identity,
            lifeSpan = node.lifeSpan,
            aliases = node.aliases,
            x = 0f,
            y = 0f,
            prevX = 0f,
            prevY = 0f,
        )
    }
    val links = edges.map { edge ->
        ForceLink(
            source = edge.source,
            target = edge.target,
            weight = edge.weight,
            label = edge.label,
        )
    }
    return RelationView(
        centerId = nodes.firstOrNull()?.id.orEmpty(),
        nodes = nodes,
        links = links,
        truncatedCount = 0,
    )
}

/** 初始骨架：纸白底 + 居中弱提示，不空屏不崩溃。 */
@Composable
private fun PartySkeleton() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = "党史专题加载中…",
            style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_TERTIARY),
        )
    }
}
