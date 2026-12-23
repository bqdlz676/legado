package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.data.entities.Bookmark
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.RuleSub
import io.legado.app.ui.book.info.edit.BookInfoEditScreen
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.components.list.RssArticleVariant
import io.legado.app.ui.main.ReplayDeck
import io.legado.app.ui.main.battle.BattleScreen
import io.legado.app.ui.main.library.LibraryBrowseScreen
import io.legado.app.ui.main.library.LibraryMode
import io.legado.app.ui.main.marks.MarkEntry
import io.legado.app.ui.main.marks.MarksScreen
import io.legado.app.ui.main.splash.X40SplashScene
import io.legado.app.ui.rss.article.ink.RssSortShell
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.source.manage.ink.RssSourceManageShell
import io.legado.app.ui.rss.subscription.RuleSubScreen
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · C 组（差账 §5 缺口主界面，八个尚未出帧的 Compose 宿主 / 壳）。
 *
 * 出帧口径与 [ScreensSnapshotPartB] 一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covC_` 前缀，避免与既有帧重名。
 *
 * 覆盖界面：RSS 源管理壳 / RSS 文章排序壳 / 规则订阅列表 / 战役沙盘宿主 / 启动引导场景 /
 * 标注笔记列表 / 典籍藏书浏览 / 书籍信息编辑。文案取《左传》《洛神赋》古典篇目，仅出帧用。
 */
class CoverageSnapshotPartC {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** RSS 源管理壳 · 就绪常态：两个启用源（经史 / 别集分组），空选择态，回调全部空 lambda。 */
    @Test
    fun covC_rssSourceManageShell() {
        val sources = listOf(
            RssSource(
                sourceUrl = "r37://zuozhuan",
                sourceName = "春秋左传",
                sourceGroup = "经史",
                enabled = true,
            ),
            RssSource(
                sourceUrl = "r37://taohuayuan",
                sourceName = "陶靖节集",
                sourceGroup = "别集",
                enabled = true,
            ),
        )
        val selection = SelectionState<RssSource>(keyOf = { it.sourceUrl })
        paparazzi.snapshot {
            RssSourceManageShell(
                sources = sources,
                loading = false,
                errorMessage = null,
                offline = false,
                selection = selection,
                mainSelectionAction = SelectionAction(id = 1, label = "删除", danger = true, onClick = {}),
                selectionActions = listOf(SelectionAction(id = 2, label = "分组", onClick = {})),
                onToggleSelect = {},
                onAdd = {},
                onImportLocal = {},
                onImportOnline = {},
                onImportQr = {},
                onGroupManage = {},
                onImportDefault = {},
                onEdit = {},
                onToggleEnable = {},
                onTop = {},
                onBottom = {},
                onMove = { _, _ -> },
                onDelete = {},
                onReload = {},
                onRetry = {},
                onQueryChange = {},
            )
        }
    }

    /** RSS 文章排序壳 · 就绪常态：两个分类条 + 两条书卷文章，上图下文变体，未收藏。 */
    @Test
    fun covC_rssSortArticles() {
        val articles = listOf(
            RssArticle(
                origin = "r37://zuozhuan",
                sort = "隐公元年",
                title = "郑伯克段于鄢",
                link = "r37://zuozhuan/yin",
                pubDate = "隐公元年 · 春",
                description = "郑伯克段于鄢，初郑武公娶于申，曰武姜。",
                image = null,
                type = 0,
            ),
            RssArticle(
                origin = "r37://luoshenfu",
                sort = "全篇",
                title = "洛神赋并序",
                link = "r37://luoshenfu/zhi",
                pubDate = "建安二十一年 · 冬",
                description = "翩若惊鸿，婉若游龙，荣曜秋菊，华茂春松。",
                image = null,
                type = 0,
            ),
        )
        paparazzi.snapshot {
            RssSortShell(
                title = "订阅文章",
                tabs = listOf("全部" to "all", "经史" to "jing"),
                selectedIndex = 0,
                onSelectTab = {},
                articles = articles,
                favorited = emptySet(),
                variant = RssArticleVariant.TOP_IMAGE_COMPACT,
                loading = false,
                errorMessage = null,
                searchVisible = false,
                searchQuery = "",
                onSearchQueryChange = {},
                onSearchSubmit = {},
                actions = listOf(RssTopAction(label = "刷新", onClick = {})),
                onArticleClick = {},
                onReachBottom = {},
                onRefresh = {},
                onBack = {},
            )
        }
    }

    /** 规则订阅列表 · 就绪常态：一条书源规则订阅，顶栏新增入口，回调全部空 lambda。 */
    @Test
    fun covC_ruleSubscriptions() {
        val rules = listOf(
            RuleSub(
                id = 1L,
                name = "左传辑佚",
                url = "r37://rule/zuozhuan",
                type = 0,
            ),
        )
        paparazzi.snapshot {
            RuleSubScreen(
                rules = rules,
                addLabel = "新增订阅",
                onBack = {},
                onAdd = {},
                onOpen = {},
                onEdit = {},
                onDelete = {},
                onReorder = { _, _ -> },
            )
        }
    }

    /** 战役沙盘宿主 · 空册兜底态：deck 回合 / 相位 / 台账全空，概览头取古典战役名，不出地理资产。 */
    @Test
    fun covC_battleHost() {
        val deck = ReplayDeck(
            cards = emptyList(),
            keyframes = emptyList(),
            outcomeLabel = null,
            warnings = emptyList(),
            events = emptyList(),
        )
        paparazzi.snapshot {
            BattleScreen(
                deck = deck,
                headerText = "长勺之战 · 齐鲁对峙",
                def = null,
            )
        }
    }

    /** 启动引导场景 · 静帧直出：墨爆 / 绢帛展开首帧，收口回调空挂，不挂跳转。 */
    @Test
    fun covC_splashLaunch() {
        paparazzi.snapshot {
            X40SplashScene(onFinish = {})
        }
    }

    /** 标注笔记列表 · 就绪常态：一条书签摘录（《洛神赋》篇目），非失败态，回调全部空 lambda。 */
    @Test
    fun covC_marksList() {
        val entries = listOf(
            MarkEntry.BookmarkEntry(
                Bookmark(
                    time = 1700000000000L,
                    bookName = "洛神赋",
                    bookAuthor = "曹植",
                    chapterIndex = 0,
                    chapterPos = 0,
                    chapterName = "全篇",
                    bookText = "翩若惊鸿，婉若游龙，荣曜秋菊，华茂春松。",
                    content = "",
                ),
            ),
        )
        paparazzi.snapshot {
            MarksScreen(
                entries = entries,
                loadFailed = false,
                onBack = {},
                onOpen = {},
                onDelete = {},
                onBatchDelete = {},
                onExport = {},
                onRetry = {},
            )
        }
    }

    /** 典籍藏书浏览 · 地名目录态：分类条 + 内置目录条目，深链主键留空，回调全部空 lambda。 */
    @Test
    fun covC_libraryBrowse() {
        paparazzi.snapshot {
            LibraryBrowseScreen(
                mode = LibraryMode.PLACE,
                onBack = {},
                onOpenPlace = {},
            )
        }
    }

    /** 书籍信息编辑 · 草稿态：书名 / 作者 / 简介就位，封面链接空，类型选首档，回调全部空 lambda。 */
    @Test
    fun covC_bookInfoEdit() {
        paparazzi.snapshot {
            BookInfoEditScreen(
                bookName = "洛神赋",
                bookAuthor = "曹植",
                bookTypeIndex = 0,
                coverUrl = "",
                bookIntro = "翩若惊鸿，婉若游龙，荣曜秋菊，华茂春松。",
                onNameChange = {},
                onAuthorChange = {},
                onTypeChange = {},
                onCoverUrlChange = {},
                onIntroChange = {},
                onPickCover = {},
                onSelectCover = {},
                onRefreshCover = {},
                onSave = {},
                onBack = {},
            )
        }
    }
}
