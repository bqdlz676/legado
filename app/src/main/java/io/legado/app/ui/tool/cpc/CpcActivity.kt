package io.legado.app.ui.tool.cpc

import android.os.Bundle
import androidx.activity.addCallback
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.InkEmptyState

/**
 * D19 党史研究工具 · 三 Tab 宿主（年表 / 根据地 / 路线）。
 *
 * 入口：发现页「党史」卡片点击跳转本页；数据快照由 [CpcTopicData.load] 装配，
 * core 归一后的时间轴 / 行迹门面复用 `io.legado.app.core.timeline.topic` 纯内核，
 * 本宿主只持有 Tab / 浮层选中态，不持有解析逻辑。
 */
class CpcActivity : AppCompatActivity() {

    /** 主题快照；加载完成前为 null，空态由界面层兜底。 */
    private var topicData by mutableStateOf<CpcTopicData?>(null)

    /** 章节导航快照；落点 / 已读走纯函数迁移，不经屏内 remember。 */
    private var chapterState by mutableStateOf<CpcChapterState?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val savedIndex = savedInstanceState?.getInt(KEY_CHAPTER_INDEX, -1)?.takeIf { it >= 0 }
        setContentView(ComposeView(this).apply {
            setContent {
                CpcScreen(
                    data = topicData, chapterState = chapterState,
                    onSectionSelect = { i -> chapterState = chapterState?.copy(sectionIndex = i) },
                    onSegmentSelect = ::onSegmentSelect, onBack = ::handleBack,
                )
            }
        })
        onBackPressedDispatcher.addCallback(this) { handleBack() }
        runCatching { CpcTopicData.load(this@CpcActivity) }.onSuccess { data ->
            topicData = data
            chapterState = restoreCpcChapterState(savedIndex, data.marchSegments.size)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        chapterState?.let { outState.putInt(KEY_CHAPTER_INDEX, it.currentIndex) }
    }

    /** 长征段选中 / 收口：id 经清单映射序号，夹紧口径与纯函数一致。 */
    private fun onSegmentSelect(id: String?) {
        val state = chapterState ?: return
        val segments = topicData?.marchSegments.orEmpty()
        chapterState = if (id == null) state.closeSheet() else
            state.selectChapter(segments.indexOfFirst { it.id == id }.coerceAtLeast(0)).openChapter(id)
    }

    /** 返回归约：先关浮层，无浮层才 finish 回入口。 */
    private fun handleBack() {
        val state = chapterState ?: run { finish(); return }
        when (val back = state.onBack()) {
            is CpcChapterBack.DismissSheet -> chapterState = back.state
            CpcChapterBack.Exit -> finish()
        }
    }

    companion object {
        private const val KEY_CHAPTER_INDEX = "cpc_chapter_index"
    }
}

/**
 * 三 Tab 页面骨架：顶栏 + Tab 选择行 + 内容区 + 三类半屏 Sheet。
 *
 * @param data 主题快照；null 时渲染既有空态组件，不造占位条目
 * @param onBack 顶栏返回回调
 */
@androidx.compose.runtime.Composable
private fun CpcScreen(
    data: CpcTopicData?,
    chapterState: CpcChapterState?,
    onSectionSelect: (Int) -> Unit,
    onSegmentSelect: (String?) -> Unit,
    onBack: () -> Unit,
) {
    var selectedEventId by mutableStateOf<String?>(null)
    var selectedAreaId by mutableStateOf<String?>(null)
    var selectedPhaseId by mutableStateOf<String?>(null)
    val sectionIndex = chapterState?.sectionIndex ?: 0

    val snapshot = data
    if (snapshot == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            InkEmptyState(message = "党史主题数据待核", compact = true)
        }
        return
    }

    Column(Modifier.fillMaxSize().background(InkTokens.BG_PAGE)) {
        CpcTopBar(onBack = onBack)
        CpcTabRow(tabIndex = sectionIndex, onSelect = onSectionSelect)

        when (sectionIndex) {
            0 -> CpcTimelineTab(
                data = snapshot,
                selectedEventId = selectedEventId,
                onEventSelect = { selectedEventId = it },
            )
            1 -> CpcSectionTab(
                data = snapshot,
                selectedAreaId = selectedAreaId,
                onAreaSelect = { selectedAreaId = it },
            )
            else -> CpcRoutesTab(
                data = snapshot,
                selectedPhaseId = selectedPhaseId,
                selectedSegmentId = chapterState?.openChapterId,
                onPhaseSelect = { selectedPhaseId = it },
                onSegmentSelect = onSegmentSelect,
            )
        }
    }

    // 年表半屏 Sheet：年月日 / 地点 / 摘要 / 出处（缺考走待核文案，不脑补）。
    InkBottomSheet(
        visible = selectedEventId != null,
        onDismiss = { selectedEventId = null },
        title = snapshot.eventById(selectedEventId)?.title.orEmpty(),
    ) {
        snapshot.eventById(selectedEventId)?.let { EventSheetContent(entry = it) }
    }

    // 根据地半屏 Sheet：建立年份 / 层级 / 圈定口径 / 出处置信度。
    InkBottomSheet(
        visible = selectedAreaId != null,
        onDismiss = { selectedAreaId = null },
        title = snapshot.areaById(selectedAreaId)?.name.orEmpty(),
    ) {
        snapshot.areaById(selectedAreaId)?.let { area -> AreaSheetContent(area = area) }
    }

    // 赤水阶段半屏 Sheet：起讫日期 / 渡口 / 部队 / 意图结果 / 推演声明。
    InkBottomSheet(
        visible = selectedPhaseId != null,
        onDismiss = { selectedPhaseId = null },
        title = snapshot.phaseById(selectedPhaseId)?.name.orEmpty(),
    ) {
        snapshot.phaseById(selectedPhaseId)?.let { phase -> PhaseSheetContent(phase = phase) }
    }
}

/** 顶栏：返回 + 标题。 */
@androidx.compose.runtime.Composable
private fun CpcTopBar(onBack: () -> Unit) {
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
            text = "党史研究工具",
            style = TextStyle(
                color = InkTokens.TEXT_PRIMARY,
                fontSize = 18.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            ),
        )
    }
}

/** 三 Tab 选择行：年表 / 根据地 / 路线。 */
@androidx.compose.runtime.Composable
private fun CpcTabRow(tabIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        listOf("年表", "根据地", "路线").forEachIndexed { index, label ->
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
                        fontFamily = InkFonts.composeFamily,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    ),
                )
            }
        }
    }
}
