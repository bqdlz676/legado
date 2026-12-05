package io.legado.app.ui.tool.marx

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.legado.app.ui.components.contract.ComponentVisualState
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * D18 马克思研究工具 · 三 Tab Compose 宿主（规格：`docs/问题清单.md` D18 行）。
 *
 * 三件套：生平 Tab（[TimelineTab]）/ 概念 Tab（[ConceptTab]，复用 D14 力导向内核，
 * 只换数据）/ 行迹 Tab（[RoutesTab]，3D 地球仪贴线渲染归 D17 地图壳）。
 *
 * 数据链路：assets `topics/marx/` 目录下三份 json → org.json 递归转 [Map] → [MarxTopicService.load]；
 * 门面只吃已解析 Map，读取与容错归本宿主。合规：每条史料必带来源；excerpt 为空表示
 * 摘录待补，不编造。
 */
class MarxActivity : AppCompatActivity() {

    /** 专题快照；null = 装载中。 */
    private var topic by mutableStateOf<MarxTopicService.TopicData?>(null)

    /** 概念 id → 原条目（供 Sheet 展示前驱 / 后继标签与来源）。 */
    private var conceptIndex by mutableStateOf<Map<String, MarxConcept>>(emptyMap())

    /** 装载失败文案；null = 未到错误态。 */
    private var loadError by mutableStateOf<String?>(null)

    private var tab by mutableStateOf(0)
    private var person by mutableStateOf(MarxPerson.MARX)
    private var selectedWork by mutableStateOf<MarxWork?>(null)
    private var selectedConcept by mutableStateOf<MarxConcept?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent {
                MarxHost(
                    data = topic,
                    conceptIndex = conceptIndex,
                    loadError = loadError,
                    tab = tab,
                    person = person,
                    selectedWork = selectedWork,
                    selectedConcept = selectedConcept,
                    onTabChange = { tab = it },
                    onPersonChange = { person = it },
                    onOpenWork = { selectedWork = it },
                    onDismissWork = { selectedWork = null },
                    onSelectConcept = { selectedConcept = it }
                )
            }
        })
        loadTopic()
    }

    private fun loadTopic() {
        Coroutine.async {
            val timelineRaw = readAssetMap("topics/marx/timeline.json")
            val conceptRaw = readAssetMap("topics/marx/concepts.json")
            val routeRaw = readAssetMap("topics/marx/routes.json")
            val topicData = MarxTopicService.load(timelineRaw, conceptRaw, routeRaw)
            val concepts = MarxMaps.list(conceptRaw, "concepts").mapNotNull {
                MarxConcept.fromMap(it as? Map<String, Any?> ?: return@mapNotNull null)
            }
            withContext(Dispatchers.Main) {
                topic = topicData
                conceptIndex = concepts.associateBy { it.id }
            }
        }.onError { throwable ->
            runOnUiThread { loadError = throwable.message ?: "专题资料加载失败" }
        }
    }

    // ── assets JSON → Map（org.json 递归转换，保留数值 / 布尔 / 字符串 / null）──

    private fun readAssetMap(path: String): Map<String, Any?> {
        val text = assets.open(path).bufferedReader().use { it.readText() }
        val obj = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
        return jsonObjectToMap(obj)
    }

    private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            out[key] = jsonValue(obj.opt(key))
        }
        return out
    }

    private fun jsonArrayToList(arr: JSONArray): List<Any?> {
        val out = ArrayList<Any?>(arr.length())
        for (i in 0 until arr.length()) out.add(jsonValue(arr.opt(i)))
        return out
    }

    private fun jsonValue(value: Any?): Any? = when (value) {
        JSONObject.NULL -> null
        is JSONObject -> jsonObjectToMap(value)
        is JSONArray -> jsonArrayToList(value)
        else -> value
    }
}

// ── 宿主布局 ──────────────────────────────────────────────────────────────────────

@Composable
private fun MarxHost(
    data: MarxTopicService.TopicData?,
    conceptIndex: Map<String, MarxConcept>,
    loadError: String?,
    tab: Int,
    person: MarxPerson,
    selectedWork: MarxWork?,
    selectedConcept: MarxConcept?,
    onTabChange: (Int) -> Unit,
    onPersonChange: (MarxPerson) -> Unit,
    onOpenWork: (MarxWork) -> Unit,
    onDismissWork: () -> Unit,
    onSelectConcept: (MarxConcept?) -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(InkTokens.BG_PAGE)
            .safeDrawingPadding()
    ) {
        when {
            loadError != null -> InkEmptyState(
                message = loadError,
                state = ComponentVisualState.EMPTY,
                modifier = Modifier.align(Alignment.Center)
            )
            data == null -> HostSkeleton()
            else -> Column(Modifier.fillMaxSize()) {
                HostHeader()
                TabStrip(active = tab, onChange = onTabChange)
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    when (tab) {
                        0 -> TimelineTab(
                            bundle = data.timeline,
                            person = person,
                            onPersonChange = onPersonChange,
                            onOpenWork = onOpenWork
                        )
                        1 -> ConceptTab(
                            graph = data.concepts.graph,
                            conceptIndex = conceptIndex,
                            onSelect = onSelectConcept
                        )
                        else -> RoutesTab(data.routes)
                    }
                }
            }
        }

        selectedWork?.let { work ->
            WorkSheet(
                work = work,
                onDismiss = onDismissWork,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
        selectedConcept?.let { concept ->
            ConceptSheet(
                concept = concept,
                onDismiss = { onSelectConcept(null) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun HostHeader() {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        BasicText(
            text = "马克思研究",
            style = TextStyle(
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                color = InkTokens.TEXT_PRIMARY,
                letterSpacing = 2.sp
            )
        )
        BasicText(
            text = "生平年表 · 概念地图 · 全球行迹",
            style = TextStyle(fontSize = 10.5.sp, color = InkTokens.TEXT_TERTIARY),
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}

@Composable
private fun TabStrip(active: Int, onChange: (Int) -> Unit) {
    val titles = listOf("生平", "概念", "行迹")
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        titles.forEachIndexed { index, title ->
            val isActive = index == active
            Box(
                Modifier
                    .padding(end = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (isActive) InkTokens.BRAND_GOLD.copy(alpha = 0.18f)
                        else InkTokens.BG_SURFACE
                    )
                    .clickable { onChange(index) }
                    .padding(14.dp, 7.dp)
            ) {
                BasicText(
                    text = title,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isActive) InkTokens.TEXT_PRIMARY else InkTokens.TEXT_SECONDARY
                    )
                )
            }
        }
    }
}

@Composable
private fun HostSkeleton() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            text = "马克思专题加载中…",
            style = TextStyle(fontSize = 13.sp, color = InkTokens.TEXT_TERTIARY)
        )
    }
}
