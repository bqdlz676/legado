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
import io.legado.app.ui.main.RelationActivity
import io.legado.app.ui.main.library.AllusionIndexActivity
import io.legado.app.ui.main.library.ArtifactDetailActivity
import io.legado.app.ui.main.library.LibraryIndexActivity
import io.legado.app.ui.map.globe.host.GlobeActivity
import io.legado.app.ui.tool.relativity.RelativityLabActivity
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
            .catch {
                state = ExploreLoadState.Error(it.message ?: "数据暂时取不到，可重试一次")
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
 * 内容库入口静态目录（X71 口径；X98 典故宿主归一）。
 *
 * 可达性：
 * - 字典 / 地名：收口到馆藏分类浏览宿主 [LibraryIndexActivity]，
 *   经 extra `libraryMode` 选定模式（dict / place）；页内分类树 + 检索 + 详情半屏，
 *   数据分别由 D1 字典栈 / D3 地名栈提供，本入口不复制数据；
 * - 典故：收口到典故名录宿主 [AllusionIndexActivity]（X98 起与馆藏互跳同一宿主）；
 *   目录级进入不带 entryId，条目直达经 extra `entryId` 由馆藏互跳链路透传；
 *   数据由 D4 典故栈提供，本入口不复制数据；
 * - 人物：[RelationActivity] 人物关系图；目录级无具体人名，name 缺省，页面回退当前书抽取；
 * - 名物：[ArtifactDetailActivity] 名物名录页（D16 十八类登记 + 内存种子表），
 *   不带 artifactId 即目录模式。
 */
internal fun exploreLibraryEntries(): List<ContentLibraryEntry> = listOf(
    ContentLibraryEntry(
        key = "rss_subscribe",
        title = "订阅",
        subtitle = "RSS 订阅源 · 分组检索",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.RssSubscription,
    ),
    ContentLibraryEntry(
        key = "dict",
        title = "字典",
        subtitle = "字义 · 注音 · 释义",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(
            LibraryIndexActivity::class.java,
            extras = mapOf(LibraryIndexActivity.EXTRA_LIBRARY_MODE to "dict"),
        ),
    ),
    ContentLibraryEntry(
        key = "place",
        title = "地名",
        subtitle = "古今地图 · 都邑山川",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(
            LibraryIndexActivity::class.java,
            extras = mapOf(LibraryIndexActivity.EXTRA_LIBRARY_MODE to "place"),
        ),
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
        subtitle = "典故名录 · 本事出处",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(AllusionIndexActivity::class.java),
    ),
    ContentLibraryEntry(
        key = "artifact",
        title = "名物",
        subtitle = "名物图录 · 十八类",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(ArtifactDetailActivity::class.java),
    ),
    // 相对论专题两段入口（RELAENTRY）：演示段进地球仪壳，顶栏「相对论」签开四段序列覆盖层；
    // 实验室段进独立滑杆宿主。两处读数都回 topics/relativity 冻结数据包，本入口不复制数据。
    ContentLibraryEntry(
        key = "relativity_demo",
        title = "时空观象",
        subtitle = "相对论卫星 · 四段序列地球仪演示",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(GlobeActivity::class.java),
    ),
    ContentLibraryEntry(
        key = "relativity_lab",
        title = "相对论实验室",
        subtitle = "高度滑杆 · 双曲线与双钟对照",
        status = LibraryEntryStatus.READY,
        target = ExploreTarget.ActivityTarget(RelativityLabActivity::class.java),
    ),
)
