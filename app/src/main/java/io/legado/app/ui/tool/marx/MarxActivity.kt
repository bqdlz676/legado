package io.legado.app.ui.tool.marx

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.timeline.topic.TimelineEntry
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkEmptyState

/**
 * D18 马克思研究工具 · 三 Tab 宿主（生平 / 概念 / 行迹）。
 *
 * 入口：发现页「马克思」卡片点击跳转本页；数据快照由 [MarxTopicData.load] 装配，
 * core 归一后的时间轴 / 行迹门面复用 `io.legado.app.core.timeline.topic` 纯内核，
 * 本宿主只持有 Tab / 浮层选中态，不持有解析逻辑。
 */
class MarxActivity : AppCompatActivity() {

    /** 主题快照；加载完成前为 null，空态由界面层兜底。 */
    private var topicData by mutableStateOf<MarxTopicData?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(ComposeView(this).apply {
            setContent { MarxScreen(data = topicData, onBack = { finish() }) }
        })
        runCatching { MarxTopicData.load(this@MarxActivity) }
            .onSuccess { topicData = it }
    }
}

/**
 * 三 Tab 页面骨架：顶栏 + Tab 选择行 + 内容区 + 三类半屏 Sheet。
 *
 * @param data 主题快照；null 时渲染既有空态组件，不造占位条目
 * @param onBack 顶栏返回回调
 */
@androidx.compose.runtime.Composable
private fun MarxScreen(data: MarxTopicData?, onBack: () -> Unit) {
    var tabIndex by mutableStateOf(0)
    var person by mutableStateOf("marx")
    var selectedYear by mutableStateOf<Int?>(null)
    var selectedConceptId by mutableStateOf<String?>(null)
    var selectedRouteId by mutableStateOf<String?>(null)
    var selectedWork by mutableStateOf<TimelineEntry?>(null)

    val snapshot = data
    if (snapshot == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            InkEmptyState(message = "马克思主题数据待核", compact = true)
        }
        return
    }

    Column(Modifier.fillMaxSize().background(InkTokens.BG_PAGE)) {
        MarxTopBar(onBack = onBack)
        MarxTabRow(tabIndex = tabIndex, onSelect = { tabIndex = it })

        when (tabIndex) {
            0 -> MarxTimelineTab(
                data = snapshot,
                person = person,
                selectedYear = selectedYear,
                onYearSelect = { selectedYear = it },
                onTogglePerson = { person = if (person == "marx") "engels" else "marx" },
                onWorkSelect = { selectedWork = it },
            )
            1 -> MarxConceptTab(
                data = snapshot,
                selectedConceptId = selectedConceptId,
                onConceptSelect = { selectedConceptId = it },
            )
            else -> MarxRoutesTab(
                data = snapshot,
                selectedRouteId = selectedRouteId,
                onRouteSelect = { selectedRouteId = it },
            )
        }
    }

    // 著作半屏 Sheet：核心概念摘要 + 原文摘录（缺考走待核文案，不脑补）。
    InkBottomSheet(
        visible = selectedWork != null,
        onDismiss = { selectedWork = null },
        title = selectedWork?.title.orEmpty(),
    ) {
        selectedWork?.let { WorkSheetContent(entry = it) }
    }

    // 概念半屏 Sheet：首提年份 / 著作 / 原文 / 前后概念标签。
    InkBottomSheet(
        visible = selectedConceptId != null,
        onDismiss = { selectedConceptId = null },
        title = snapshot.conceptById(selectedConceptId)?.label.orEmpty(),
    ) {
        snapshot.conceptById(selectedConceptId)?.let { concept ->
            ConceptSheetContent(concept = concept, concepts = snapshot.concepts)
        }
    }

    // 行迹竹简卡：起讫地点 / 年份 / 出行缘由。
    InkBottomSheet(
        visible = selectedRouteId != null,
        onDismiss = { selectedRouteId = null },
        title = "行迹",
    ) {
        snapshot.entryPoint.routeLine().segments.firstOrNull { it.id == selectedRouteId }
            ?.let { RouteSheetContent(segment = it) }
    }
}

/** 顶栏：返回 + 标题。 */
@androidx.compose.runtime.Composable
private fun MarxTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = "‹",
            style = TextStyle(
                color = InkTokens.TEXT_PRIMARY,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            ),
            modifier = Modifier
                .clickable(onClick = onBack)
                .padding(end = 12.dp),
        )
        BasicText(
            text = "马克思研究工具",
            style = TextStyle(
                color = InkTokens.TEXT_PRIMARY,
                fontSize = 18.sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
        )
    }
}

/** 三 Tab 选择行：生平 / 概念 / 行迹。 */
@androidx.compose.runtime.Composable
private fun MarxTabRow(tabIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        listOf("生平", "概念", "行迹").forEachIndexed { index, label ->
            val selected = index == tabIndex
            Box(
                modifier = Modifier
                    .padding(vertical = 6.dp)
                    .then(
                        if (selected) {
                            Modifier.border(1.dp, InkTokens.BRAND_GOLD, RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable(onClick = { onSelect(index) })
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                BasicText(
                    text = label,
                    style = TextStyle(
                        color = if (selected) InkTokens.BRAND_GOLD else InkTokens.TEXT_SECONDARY,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}
