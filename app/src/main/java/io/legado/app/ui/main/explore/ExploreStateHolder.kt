package io.legado.app.ui.main.explore

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.help.book.isNotShelf
import io.legado.app.ui.dict.rule.DictRuleActivity
import io.legado.app.ui.main.PlaceMapActivity
import io.legado.app.ui.main.RelationActivity
import io.legado.app.utils.NetworkUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/**
 * 发现页数据装配壳：订阅书架 / 分组 / 书源只读流，经 [ExploreMappers] 纯 JVM 映射成
 * [ExploreLoadState]。页面层不直接碰 DAO；数据库订阅与映射拆分，映射函数可单测。
 *
 * 数据流口径：
 * - 书架：books 表全量（按最近阅读时间倒序），剔除未入架（isNotShelf）条目；
 * - 分组：book_groups 中用户分组（groupId >= 0），空分组由映射层剔除；
 * - 书源：已启用书源，摘要计数与最近更新时间取自 book_sources_part 视图。
 */
@Composable
fun rememberExploreLoadState(retryKey: Int = 0): ExploreLoadState {
    var state by remember { mutableStateOf<ExploreLoadState>(ExploreLoadState.Loading) }

    LaunchedEffect(retryKey) {
        state = ExploreLoadState.Loading
        combine(
            appDb.bookDao.flowAll(),
            appDb.bookGroupDao.flowSelect(),
            appDb.bookSourceDao.flowEnabled(),
        ) { books: List<Book>, groups: List<BookGroup>, sources: List<BookSourcePart> ->
            val bookRows = books
                .filter { !it.isNotShelf }
                .map { it.toBookRow() }
            val continueReading = ExploreMappers.continueReading(bookRows)
            val groupRows = groups.map { GroupRow(it.groupId, it.groupName, it.order) }
            val groupCards = ExploreMappers.buildGroups(groupRows, bookRows)
            val summary = ExploreMappers.sourceSummary(
                sources.map { SourceRow(it.enabled, it.enabledExplore, it.lastUpdateTime) },
            )
            val entries = exploreLibraryEntries()
            if (ExploreMappers.isPageEmpty(continueReading, groupCards)) {
                ExploreLoadState.Empty
            } else {
                ExploreLoadState.Content(
                    continueReading = continueReading,
                    groups = groupCards,
                    libraryEntries = entries,
                    sourceSummary = summary,
                )
            }
        }
            .flowOn(Dispatchers.Default)
            .catch { e ->
                state = if (!NetworkUtils.isAvailable()) {
                    ExploreLoadState.Offline
                } else {
                    ExploreLoadState.Error(e.message ?: "数据暂时取不到，可重试一次")
                }
            }
            .collect { state = it }
    }

    return state
}

/** Book 实体 → 映射层摊平行（字段口径与 books 表一致）。 */
private fun Book.toBookRow(): BookRow = BookRow(
    bookUrl = bookUrl,
    name = name,
    author = author,
    group = group,
    durChapterIndex = durChapterIndex,
    totalChapterNum = totalChapterNum,
    durChapterTitle = durChapterTitle,
    durChapterTime = durChapterTime,
)

/**
 * 内容库入口静态目录。
 *
 * 可达性口径（patch217 核对基线 6758e55ae6 全仓 Activity/Fragment/Manifest）：
 * - 字典：[DictRuleActivity] 字典规则管理页，已注册，无 extra；
 * - 地名：[PlaceMapActivity] 古今地图；目录级无具体实体，extra 不带 name，页面按空名兜底；
 * - 人物：[RelationActivity] 人物关系图；目录级无具体人名，name 缺省，页面回退当前书抽取；
 * - 典故 / 名物：暂无独立宿主，置灰展示现状落点，不编造跳转。
 */
private fun exploreLibraryEntries(): List<ContentLibraryEntry> = listOf(
    ContentLibraryEntry(
        key = "dict",
        title = "字典",
        subtitle = "字义 · 注音 · 释义",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(DictRuleActivity::class.java),
    ),
    ContentLibraryEntry(
        key = "place",
        title = "地名",
        subtitle = "古今地图 · 都邑山川",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(PlaceMapActivity::class.java),
    ),
    ContentLibraryEntry(
        key = "person",
        title = "人物",
        subtitle = "人物档案 · 关系图谱",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(RelationActivity::class.java),
    ),
    ContentLibraryEntry(
        key = "allusion",
        title = "典故",
        subtitle = "待接线",
        status = LibraryEntryStatus.GAP,
        target = null,
        gapNote = "典故现仅在阅读页内联气泡展示：点中典故词弹出释义与出处；独立名录页待后续接线。",
    ),
    ContentLibraryEntry(
        key = "artifact",
        title = "名物",
        subtitle = "待接线",
        status = LibraryEntryStatus.GAP,
        target = null,
        gapNote = "名物详情 Sheet 尚未接线（OpenArtifact 路由暂未接通）；现仅在阅读气泡中展示名物条目。",
    ),
)
