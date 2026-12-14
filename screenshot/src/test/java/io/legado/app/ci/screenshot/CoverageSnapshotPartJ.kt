package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.ui.book.audio.AudioPlayStage
import io.legado.app.ui.book.audio.resolveAudioPlayStage
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.book.source.manage.BookSourceSort
import io.legado.app.ui.book.source.manage.ManageSheet
import io.legado.app.ui.book.source.manage.SourceManageActions
import io.legado.app.ui.book.source.manage.SourceManageCallbacks
import io.legado.app.ui.book.source.manage.SourceManageScreen
import io.legado.app.ui.book.source.manage.SourceManageUiState
import io.legado.app.ui.book.source.manage.SourcePreset
import io.legado.app.ui.book.toc.TocListItem
import io.legado.app.ui.book.toc.TocListState
import io.legado.app.ui.main.bookshelf.BooksealBridge
import io.legado.app.ui.main.bookshelf.BooksealSheet
import io.legado.app.ui.tool.cpc.CpcMarchNodeView
import io.legado.app.ui.tool.cpc.CpcMarchSegmentView
import io.legado.app.ui.tool.marx.MarxChapterGroup
import io.legado.app.ui.tool.marx.MarxChapterView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · J 组（音频播放就绪态 / 目录卷分组列表 / 长征段半屏 / 马哲章节半屏 /
 * 书源离线横幅 / 藏书印落印态）。
 *
 * 出帧口径与既有 C / D / E / F / G / H / I 批一致：只灌纯展示模型与空回调，不起 ViewModel /
 * Room / 网络 / 路由 / 平台服务；形参名 / 类型 / 必填逐项对齐主源签名，不猜默认值。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成；方法名统一 `covJ_` 前缀，避免与既有帧重名。
 *
 * 断言口径：本模块类路径未装配 compose ui-test，Paparazzi 不暴露渲染树根访问器，无法帧后
 * 做节点树文本遍历；每帧断言钉死该帧上屏文本 / 节点背后的纯数据派生结果（状态枚举、条目数、
 * 章数、处置标记、快照印面），不止于「不崩溃」。颜色只走被测件自身 token / palette，
 * 测试件不内联 hex、不另起主题体系。
 */
class CoverageSnapshotPartJ {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ─────────────────────── 帧 1 · 音频播放页就绪态 ───────────────────────

    /**
     * 音频播放页就绪态：宿主观察真值（有书、章节数 > 0、非加载、会话活动）经纯函数
     * [resolveAudioPlayStage] 解析落 [AudioPlayStage.READY]；不接 AudioPlayService /
     * ViewModel / 歌词 View 回调。
     *
     * 锚点：
     *  - 页面档位枚举 `AudioPlayStage`：app/src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt:71
     *  - 就绪态纯推导 `resolveAudioPlayStage`：AudioPlayScreen.kt:82
     *  - 播放页只读快照 `AudioPlayUiState`：AudioPlayScreen.kt:144
     */
    @Test
    fun covJ_audioPlayReady() {
        val stage = resolveAudioPlayStage(
            hasBook = true,
            chapterCount = 12,
            loading = false,
            active = true,
        )

        // 断言：有书 + 章节数 12 + 非加载 + 会话活动 → 落 READY 就绪态。
        assertEquals(AudioPlayStage.READY, stage)
        assertTrue("就绪态不应为加载档", stage != AudioPlayStage.LOADING)

        paparazzi.snapshot {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                BasicText(
                    text = "音频播放页 · 就绪态",
                    style = TextStyle(
                        color = InkTokens.TEXT_PRIMARY,
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                BasicText(
                    text = "章节 12 · 会话活动",
                    style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                )
            }
        }
    }

    // ─────────────────────── 帧 2 · 目录页按卷分组列表 ───────────────────────

    /**
     * 目录页卷分组列表：两卷五章灌入 [TocListState]，默认全展开，[TocListState.showNormal]
     * 回显可见条目；卷条目挂接章数派生，章节条目挂接父卷下标。无 Compose 目录屏，
     * 本帧走状态模型纯函数口径。
     *
     * 锚点：
     *  - 目录状态模型 `TocListState`：app/src/main/java/io/legado/app/ui/book/toc/TocListState.kt:7
     *  - 章节 / 卷灌入 `setFullChapters`：TocListState.kt:40
     *  - 常规态可见条目 `showNormal`：TocListState.kt:96
     *  - 卷 / 章条目模型 `TocListItem`：app/src/main/java/io/legado/app/ui/book/toc/TocListItem.kt:11
     */
    @Test
    fun covJ_tocVolumeGroups() {
        val chapters = listOf(
            BookChapter(index = 0, title = "第一卷 · 肇建", isVolume = true, bookUrl = "toc-demo"),
            BookChapter(index = 1, title = "第一章 建安", bookUrl = "toc-demo"),
            BookChapter(index = 2, title = "第二章 延康", bookUrl = "toc-demo"),
            BookChapter(index = 3, title = "第二卷 · 经略", isVolume = true, bookUrl = "toc-demo"),
            BookChapter(index = 4, title = "第三章 黄初", bookUrl = "toc-demo"),
        )
        val state = TocListState()
        state.setFullChapters(chapters = chapters, reverseOrder = false, currentChapterIndex = 1)
        val visible = state.showNormal(currentChapterIndex = 1)
        val volumes = visible.filterIsInstance<TocListItem.Volume>()

        // 断言：五章全部上屏；两卷条目就位；首卷挂接两章，次卷挂接一章。
        assertEquals(5, visible.size)
        assertEquals(2, volumes.size)
        assertEquals(2, volumes.first().chapterCount)
        assertEquals(1, volumes.last().chapterCount)

        paparazzi.snapshot {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                visible.forEach { item ->
                    when (item) {
                        is TocListItem.Volume -> BasicText(
                            text = "▾ ${item.chapter.title}（${item.chapterCount} 章）",
                            style = TextStyle(
                                color = InkTokens.TEXT_PRIMARY,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Serif,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        is TocListItem.Chapter -> BasicText(
                            text = "　${item.chapter.title}",
                            style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp),
                        )
                    }
                }
            }
        }
    }

    // ─────────────────────── 帧 3 · 党史长征段半屏内容 ───────────────────────

    /**
     * 党史长征段半屏内容：一段两节点长征段（年份 / 起讫 / 节点清单）灌入
     * [CpcMarchSegmentView]；节点数与节点摘要由挂接清单派生，兵力文案回读节点快照。
     * SegmentSheetContent 为宿主内部件，本帧走等效状态模型口径。
     *
     * 锚点：
     *  - 长征段条目模型 `CpcMarchSegmentView`：app/src/main/java/io/legado/app/ui/tool/cpc/CpcTopicData.kt:121
     *  - 段内节点数派生 `nodeCount`：CpcTopicData.kt:133
     *  - 段内节点条目模型 `CpcMarchNodeView`：CpcTopicData.kt:93
     *  - 段半屏内容件 `SegmentSheetContent`：app/src/main/java/io/legado/app/ui/tool/cpc/CpcRoutesTab.kt:271
     */
    @Test
    fun covJ_cpcSegmentSheet() {
        val segment = CpcMarchSegmentView(
            id = "long-march-3",
            segIndex = 3,
            name = "金沙江段",
            year = 1935,
            fromPlace = "遵义",
            toPlace = "皎平渡",
            nodes = listOf(
                CpcMarchNodeView(
                    id = "n1",
                    date = "1935-01",
                    place = "遵义",
                    event = "遵义会议",
                    troopsText = "兵力未知",
                    branch = "一军团",
                    source = "long_march.json",
                    confidence = "明载",
                ),
                CpcMarchNodeView(
                    id = "n2",
                    date = "1935-05",
                    place = "皎平渡",
                    event = "巧渡金沙江",
                    troopsText = "三万余人",
                    branch = "干部团",
                    source = "long_march.json",
                    confidence = "明载",
                ),
            ),
            source = "long_march.json",
            confidence = "明载",
        )

        // 断言：段内两节点；两条节点摘要就位；首节点地名遵义上屏。
        assertEquals(2, segment.nodeCount)
        assertEquals(2, segment.nodeSummaries.size)
        assertEquals("遵义", segment.nodes.first().place)

        paparazzi.snapshot {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                BasicText(
                    text = segment.name,
                    style = TextStyle(
                        color = InkTokens.TEXT_PRIMARY,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                BasicText(
                    text = "${segment.year} 年 · ${segment.fromPlace} → ${segment.toPlace} · ${segment.nodeCount} 节点",
                    style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 11.sp),
                )
                segment.nodes.forEachIndexed { index, node ->
                    BasicText(
                        text = "${index + 1}. ${node.place ?: node.event ?: node.id} · 兵力：${node.troopsText}",
                        style = TextStyle(color = InkTokens.TEXT_TERTIARY, fontSize = 10.sp),
                    )
                }
            }
        }
    }

    // ─────────────────────── 帧 4 · 马哲章节半屏内容 + 卷折叠章数 ───────────────────────

    /**
     * 马哲章节半屏内容：同一卷名下三章灌入 [MarxChapterGroup]；卷内章数由章节清单派生，
     * 卷折叠后卷头仍回显该章数。ChapterSheetContent 为宿主内部件，本帧走等效状态模型口径。
     *
     * 锚点：
     *  - 章节条目模型 `MarxChapterView`：app/src/main/java/io/legado/app/ui/tool/marx/MarxTopicData.kt:58
     *  - 卷分组条目模型 `MarxChapterGroup`：MarxTopicData.kt:77
     *  - 卷内章数派生 `chapterCount`：MarxTopicData.kt:83
     *  - 章节半屏内容件 `ChapterSheetContent`：app/src/main/java/io/legado/app/ui/tool/marx/MarxTimelineTab.kt:291
     */
    @Test
    fun covJ_marxChapterSheet() {
        val chapters = listOf(
            MarxChapterView(
                id = "m1",
                ordinal = 1,
                title = "费尔巴哈论",
                work = "德意志意识形态",
                year = 1845,
                place = "布鲁塞尔",
            ),
            MarxChapterView(
                id = "m2",
                ordinal = 2,
                title = "分工与所有制",
                work = "德意志意识形态",
                year = 1845,
                place = "布鲁塞尔",
            ),
            MarxChapterView(
                id = "m3",
                ordinal = 3,
                title = "唯物史观提纲",
                work = "德意志意识形态",
                year = 1846,
                place = "布鲁塞尔",
            ),
        )
        val group = MarxChapterGroup(
            work = "德意志意识形态",
            workLabel = "德意志意识形态",
            chapters = chapters,
        )

        // 断言：卷内三章；卷折叠后卷头章数仍为 3；首章标题上屏。
        assertEquals(3, group.chapterCount)
        assertEquals(3, group.chapters.size)
        assertEquals("费尔巴哈论", group.chapters.first().title)

        paparazzi.snapshot {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                BasicText(
                    text = "${group.workLabel}（${group.chapterCount} 章）",
                    style = TextStyle(
                        color = InkTokens.TEXT_PRIMARY,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                group.chapters.forEach { chapter ->
                    BasicText(
                        text = "${chapter.ordinal}. ${chapter.title}",
                        style = TextStyle(color = InkTokens.TEXT_SECONDARY, fontSize = 12.sp),
                    )
                }
            }
        }
    }

    // ─────────────────────── 帧 5 · 书源管理屏离线横幅 ───────────────────────

    /**
     * 书源管理屏离线横幅：离线标记 + 已有缓存条目同框，[SourceManageUiState.showOfflineBanner]
     * 推导为真；列表非空才出轻提示条，离线空库仍走整页 OFFLINE 档（本帧不复刻）。
     *
     * 锚点：
     *  - 管理页整页状态 `SourceManageUiState`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageState.kt:109
     *  - 离线横幅可见性纯推导 `showOfflineBanner`：SourceManageState.kt:162
     *  - 可见条目表 `items`：SourceManageState.kt:121
     *  - 管理屏 state-only 重载 `SourceManageScreen`：app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt:168
     */
    @Test
    fun covJ_offlineBannerSource() {
        val sources = listOf(
            BookSourcePart(
                bookSourceUrl = "https://lanting.example/source",
                bookSourceName = "兰亭辑源",
                bookSourceGroup = "经史",
                enabled = true,
            ),
            BookSourcePart(
                bookSourceUrl = "https://taoyuan.example/source",
                bookSourceName = "陶靖节源",
                bookSourceGroup = "别集",
                enabled = true,
            ),
        )
        val state = SourceManageUiState(loading = false, offline = true, items = sources)

        // 断言：离线 + 列表非空 → 横幅可见；两条缓存条目就位。
        assertTrue("离线且有缓存条目时应出离线横幅", state.showOfflineBanner)
        assertEquals(2, state.items.size)

        paparazzi.snapshot {
            SourceManageScreen(
                state = state,
                callbacks = NoopManageCallbacks,
                actions = NoopManageActions,
            )
        }
    }

    // ─────────────────────── 帧 6 · 藏书印 Sheet 展开态 ───────────────────────

    /**
     * 藏书印 Sheet 展开态：桥接 25mm 印面后落印，core 状态机迁出 Empty 落 Ready；
     * 快照印面非空、边长 25mm、处置标记 STAMPED。Sheet 本体在场展开，回调空挂。
     *
     * 锚点：
     *  - 藏书印接线桥 `BooksealBridge`：app/src/main/java/io/legado/app/ui/main/bookshelf/BooksealBridge.kt:21
     *  - 设尺寸 `setSize`：BooksealBridge.kt:26
     *  - 落印 `stamp`：BooksealBridge.kt:34
     *  - 宿主四态枚举 `BooksealStage`：core/src/main/java/io/legado/app/core/host/bookseal/BooksealModel.kt:70
     *  - 藏书印半屏件 `BooksealSheet`：app/src/main/java/io/legado/app/ui/main/bookshelf/BooksealSheet.kt:46
     */
    @Test
    fun covJ_booksealSheet() {
        val bridge = BooksealBridge()
        bridge.setSize(25f)
        bridge.stamp()

        // 断言：落印后迁出 Empty；印面快照非空；边长 25mm；处置标记为 STAMPED。
        assertTrue("落印后阶段不应停留在 Empty", bridge.stage() != BooksealStage.Empty)
        assertNotNull("落印后快照应带印面", bridge.snapshot().impression)
        assertEquals(25f, bridge.snapshot().impression!!.sizeMm, 0f)
        assertEquals(BooksealRole.STAMPED, bridge.lastMark())

        paparazzi.snapshot {
            BooksealSheet(
                visible = true,
                onDismiss = {},
            )
        }
    }
}

// ─────────────────────────── 空回调桩 ───────────────────────────
// 〔为什么桩实现落本文件〕管理屏 state-only 重载把副作用出口收口到回调接口；帧内不接 VM，
// 用空实现桩替代真实分支，方法签名与接口逐条对齐，不做任何 mock / 反射 / 私有字段回填。

private object NoopManageCallbacks : SourceManageCallbacks {
    override fun onQueryChange(text: String) = Unit
    override fun onOpenSheet(sheet: ManageSheet) = Unit
    override fun onCloseSheet() = Unit
    override fun onSelectPreset(preset: SourcePreset, groupName: String?) = Unit
    override fun onSetCheckStatusFilter(index: Int) = Unit
    override fun onRetry() = Unit
    override fun hostLabelOf(sourceUrl: String): String = ""
    override fun onToggleSelect(sourceUrl: String) = Unit
    override fun onToggleEnable(enable: Boolean, source: BookSourcePart) = Unit
    override fun onDismissToast(id: Long) = Unit
    override fun onSelectAll() = Unit
    override fun onDeleteSelection() = Unit
    override fun onSetSort(sort: BookSourceSort) = Unit
    override fun onToggleAscending() = Unit
    override fun onToggleGroupByDomain() = Unit
    override fun onToggleShowCheckStatus() = Unit
    override fun onToggleShowBookshelfCount() = Unit
    override fun onToggleBlockSourceNavigation() = Unit
    override fun onDeleteGroup(group: String) = Unit
    override fun onRenameGroup(oldGroup: String, newGroup: String?) = Unit
    override fun onAddGroup(group: String) = Unit
    override fun cachedImportUrls(): List<String> = emptyList()
    override fun onRemoveCachedImportUrl(url: String) = Unit
    override fun onRememberImportUrl(url: String) = Unit
    override fun onTopSource(sources: List<BookSourcePart>) = Unit
    override fun onBottomSource(sources: List<BookSourcePart>) = Unit
    override fun onToggleExplore(enable: Boolean, source: BookSourcePart) = Unit
    override fun onDeleteSource(source: BookSourcePart) = Unit
    override fun onEnableSelection() = Unit
    override fun onDisableSelection() = Unit
    override fun onRevertSelection() = Unit
    override fun onEnableSelectExplore() = Unit
    override fun onDisableSelectExplore() = Unit
    override fun onAddToGroups(selection: List<BookSourcePart>, group: String) = Unit
    override fun onRemoveFromGroups(selection: List<BookSourcePart>, group: String) = Unit
    override fun onSelectCheckedInterval() = Unit
}

private object NoopManageActions : SourceManageActions {
    override fun onBack() = Unit
    override fun onAddSource() = Unit
    override fun onAddJsSource() = Unit
    override fun onImportLocal() = Unit
    override fun onImportOnline(url: String?) = Unit
    override fun onImportQr() = Unit
    override fun onEdit(source: BookSourcePart) = Unit
    override fun onDebug(source: BookSourcePart) = Unit
    override fun onSearch(source: BookSourcePart) = Unit
    override fun onLogin(source: BookSourcePart) = Unit
    override fun onExport(selection: List<BookSourcePart>) = Unit
    override fun onShare(selection: List<BookSourcePart>) = Unit
    override fun onCheckSource(keyword: String) = Unit
    override fun onShowCheckConfig() = Unit
    override fun onHelp() = Unit
    override fun onCopyText(text: String) = Unit
    override fun onPassphraseShare(url: String) = Unit
    override fun onStopCheck() = Unit
}
