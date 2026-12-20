package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.view.menu.MenuItemImpl
import androidx.core.view.doOnLayout
import androidx.core.view.get
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.size
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.compose.ui.platform.ComposeView
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.util.Xml
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import com.jaredrummler.android.colorpicker.ColorPickerDialogListener
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.TtsSegment
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.constant.Status
import io.legado.app.data.appDb
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.replaceBookAfterSourceChange
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.Bookmark
import io.legado.app.data.entities.rule.ReviewRule
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.HanConv
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.HighlightColors
import io.legado.app.help.HighlightStyle
import io.legado.app.help.HighlightStyles
import io.legado.app.help.IntentData
import io.legado.app.help.TTS
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.book.isMobi
import io.legado.app.help.book.removeType
import io.legado.app.help.book.update
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReadTipConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.AllusionDict
import io.legado.app.help.ChineseDict
import io.legado.app.help.EnDict
import io.legado.app.help.annot.AnnotationKeywordRouter
import io.legado.app.help.annot.AnnotationProvider
import io.legado.app.ui.book.read.annot.AnnotationBarState
import io.legado.app.ui.book.read.annot.AnnotationBottomBar
import io.legado.app.ui.book.read.annot.AnnotationEditionPanel
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.getSourceType
import io.legado.app.help.storage.Backup
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.model.ParagraphTtsStart
import io.legado.app.model.ParagraphTtsStopped
import io.legado.app.model.analyzeRule.AnalyzeRule
import io.legado.app.model.analyzeRule.AnalyzeRule.Companion.setChapter
import io.legado.app.model.analyzeRule.AnalyzeRule.Companion.setCoroutineContext
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.model.analyzeRule.ReviewRuleParser
import io.legado.app.model.jsSource.JsSourceReview
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.isJsonObject
import io.legado.app.model.localBook.EpubFile
import io.legado.app.model.localBook.MobiFile
import io.legado.app.receiver.NetworkChangedListener
import io.legado.app.receiver.TimeBatteryReceiver
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.bookmark.BookmarkDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.changesource.ChangeChapterSourceDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.read.config.AutoReadDialog
import io.legado.app.ui.main.PaintActivity
import io.legado.app.ui.main.RelationActivity
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.BG_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.REVIEW_ICON_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.TEXT_ACCENT_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.TEXT_COLOR
import io.legado.app.ui.book.read.config.BgTextConfigDialog.Companion.UNDERLINE_COLOR
import io.legado.app.ui.book.read.config.MoreConfigDialog
import io.legado.app.ui.book.read.config.ReadAloudDialog
import io.legado.app.ui.book.read.config.ReaderMenuConfigDialog
import io.legado.app.ui.book.read.config.ReadStyleDialog
import io.legado.app.ui.book.read.config.TextSelectMenuConfigDialog
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TITLE_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TITLE_NUMBER_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TIP_COLOR
import io.legado.app.ui.book.read.config.TipConfigDialog.Companion.TIP_DIVIDER_COLOR
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.book.read.page.InkView
import io.legado.app.ui.book.read.page.InkMoodView
import io.legado.app.ui.book.read.page.ReadView
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.tts.TtsReaderHost
import io.legado.app.ui.book.read.ink.PackMissingHintConnector
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import io.legado.app.ui.book.read.ink.InkPageTurnSheet
import io.legado.app.ui.book.read.ink.InkReaderMenuBridge
import io.legado.app.ui.book.read.ink.ReaderBottomToolbar
import io.legado.app.ui.book.read.ink.ReaderActionRow
import io.legado.app.ui.book.read.ink.ReaderBrightnessPanel
import io.legado.app.ui.book.read.ink.ReaderChromeLoadState
import io.legado.app.ui.book.read.ink.ReaderSheetOverlay
import io.legado.app.ui.book.read.ink.ReaderSheetState
import io.legado.app.ui.book.read.ink.ReaderStateOverlay
import io.legado.app.ui.book.read.ink.ReaderTopBar
import io.legado.app.ui.book.read.ink.ReaderTopActionRow
import io.legado.app.ui.components.HalfSheetAnchors
import io.legado.app.ui.components.ReaderSnapshot
import io.legado.app.ui.book.read.page.delegate.ScrollPageDelegate
import io.legado.app.ui.book.read.page.entities.PageDirection
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.paragraph.ParagraphItem
import io.legado.app.ui.book.read.paragraph.ParagraphReadView
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.book.read.page.provider.LayoutProgressListener
import io.legado.app.ui.book.searchContent.SearchContentActivity
import io.legado.app.ui.book.searchContent.ContentSearchAnchor
import io.legado.app.ui.book.searchContent.ContentSearchAnchorException
import io.legado.app.ui.book.searchContent.SearchResult
import io.legado.app.model.SourceCallBack
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.book.toc.rule.TxtTocRuleDialog
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.highlight.HighlightRuleActivity
import io.legado.app.ui.highlight.edit.HighlightRuleEditDialog
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.replace.ReplaceRuleActivity
import io.legado.app.ui.replace.edit.ReplaceEditActivity
import io.legado.app.ui.widget.PopupAction
import io.legado.app.ui.widget.dialog.PhotoDialog
import io.legado.app.ui.widget.popupActionMenu
import io.legado.app.utils.ACache
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.Debounce
import io.legado.app.utils.LogUtils
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.dismissDialogFragment
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.hexString
import io.legado.app.utils.iconItemOnLongClick
import io.legado.app.utils.invisible
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isTrue
import io.legado.app.utils.launch
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.openUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.sysScreenOffTime
import io.legado.app.utils.throttle
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import com.script.rhino.runScriptWithContext
import io.legado.app.model.analyzeRule.AnalyzeUrl.Companion.paramPattern
import io.legado.app.ui.login.SourceLoginJsExtensions
import io.legado.app.ui.association.ImportBookSourceDialog
import java.io.File
import java.io.StringReader
import org.xmlpull.v1.XmlPullParser

/**
 * 阅读界面
 */
class ReadBookActivity : BaseReadBookActivity(),
    View.OnTouchListener,
    ReadView.CallBack,
    TextActionMenu.CallBack,
    ContentTextView.CallBack,
    ReadMenu.CallBack,
    SearchMenu.CallBack,
    ReadAloudDialog.CallBack,
    ChangeBookSourceDialog.CallBack,
    ChangeChapterSourceDialog.CallBack,
    ReadBook.CallBack,
    AutoReadDialog.CallBack,
    TxtTocRuleDialog.CallBack,
    ColorPickerDialogListener,
    HighlightStyleDialog.StyleHost,
    LayoutProgressListener {

    private val tocActivity =
        registerForActivityResult(TocActivityResult()) {
            it?.let {
                val highlightLayoutTitleLength =
                    (it[TocActivityResult.HIGHLIGHT_LAYOUT_TITLE_LENGTH_INDEX] as Int)
                        .takeUnless { titleLength ->
                            titleLength == TocActivityResult.NO_HIGHLIGHT_LAYOUT_TITLE_LENGTH
                        }
                viewModel.openChapter(
                    it[0] as Int,
                    it[1] as Int,
                    highlightLayoutTitleLength,
                    (it[TocActivityResult.HIGHLIGHT_ANCHOR_TEXT_INDEX] as String)
                        .takeIf(String::isNotEmpty),
                    pdfPageIndex = (it[TocActivityResult.PDF_PAGE_INDEX] as Int).takeIf { page -> page >= 0 }
                )
            }
        }
    private val sourceEditActivity =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upBookSource {
                    resetReviewSummaryState()
                    ReadBook.loadContent(resetPageOffset = false)
                    upMenuView()
                }
            }
        }
    private val replaceActivity =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (it.resultCode == RESULT_OK) {
                viewModel.replaceRuleChanged()
            }
        }
    private val searchContentActivity =
        registerForActivityResult(StartActivityContract(SearchContentActivity::class.java)) {
            val data = it.data ?: return@registerForActivityResult
            val key = data.getLongExtra("key", System.currentTimeMillis())
            val index = data.getIntExtra("index", 0)
            val searchResult = IntentData.get<SearchResult>("searchResult$key")
            val searchResultList = IntentData.get<List<SearchResult>>("searchResultList$key")
            if (searchResult != null && searchResultList != null) {
                viewModel.searchContentQuery = searchResult.query
                searchMenu.upSearchResultList(searchResultList)
                isShowingSearchResult = true
                viewModel.searchResultIndex = index
                searchMenu.updateSearchResultIndex(index)
                searchMenu.selectedSearchResult?.let { currentResult ->
                    ReadBook.saveCurrentBookProgress() //退出全文搜索恢复此时进度
                    skipToSearch(currentResult)
                    showActionMenu()
                }
            }
        }
    private val bookInfoActivity =
        registerForActivityResult(StartActivityContract(BookInfoActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                setResult(RESULT_DELETED)
                super.finish()
            } else {
                ReadBook.loadOrUpContent()
            }
        }
    private val selectImageDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            ACache.get().put(AppConst.imagePathKey, uri.toString())
            viewModel.saveImage(it.value, uri)
        }
    }
    private var menu: Menu? = null
    private var backupJob: Job? = null
    private var bookmarkJob: Job? = null
    private var replacePreviewJob: Job? = null
    private var openSearchJob: Job? = null
    private var searchJumpJob: Job? = null
    private var searchJumpGeneration = 0L
    private var replacePreviewGeneration = 0L
    private val bookmarkToggleMutex = Mutex()
    private var bookmarkTogglePending = false
    private var bookmarkBookKey: Pair<String, String>? = null
    private var bookmarks: List<Bookmark> = emptyList()
    private var tts: TTS? = null
    val textActionMenu: TextActionMenu by lazy {
        TextActionMenu(this, this)
    }

    /**
     * B1 点字详情半屏状态持有者：请求与开合前后快照在此收口；Sheet 覆盖层只读宿主状态，
     * 不滚动正文、不改写选中 / 下划线。Compose 覆盖层在 [onActivityCreated] 挂载。
     */
    private val readerSheetState = ReaderSheetState()

    // ── Compose 壳镜像：章 / 页 / 进度 / 日夜真值仍在 ReadBook / ReadBookConfig / AppConfig，
    // 这里只做组合回灌；不新增 VM 依赖，回调从本 Activity 既有方法透传。 ──
    /** 顶栏 / 底工具条在场态（菜单开合）。 */
    private var chromeMenuVisible by mutableStateOf(false)
    /** 顶栏书名镜像。 */
    private var chromeBookTitle by mutableStateOf("")
    /** 顶栏章节名镜像。 */
    private var chromeChapterTitle by mutableStateOf("")
    /** 底工具条进度 0..1 镜像。 */
    private var chromeProgressFraction by mutableStateOf(0f)
    /** 夜间档镜像。 */
    private var chromeNightActive by mutableStateOf(AppConfig.isNightTheme)
    /** 字号 / 行距排版半屏在场态。 */
    private var chromeTypePanelVisible by mutableStateOf(false)
    /** 翻页方式选择半屏在场态。 */
    private var chromePageTurnVisible by mutableStateOf(false)
    // ── 旧菜单遗留条目壳镜像（章导航 / 搜索 / 自动翻页 / 替换 / 备忘 / 亮度 / 链接 / 书源 / 自定义）──
    /** 上一章可用态镜像（首章禁用）。 */
    private var chromePrevEnabled by mutableStateOf(false)
    /** 下一章可用态镜像（末章禁用）。 */
    private var chromeNextEnabled by mutableStateOf(false)
    /** 自动翻页在场态镜像。 */
    private var chromeAutoPageActive by mutableStateOf(false)
    /** 备忘条目在场态镜像（showBookMemo 偏好门控）。 */
    private var chromeMemoVisible by mutableStateOf(false)
    /** 当前章节绝对链接镜像，本地书 / 未就绪为 null。 */
    private var chromeChapterUrl by mutableStateOf<String?>(null)
    /** 书源名镜像，缺省回落通用书源文案。 */
    private var chromeSourceLabel by mutableStateOf(getString(R.string.book_source))
    /** 书源动作在场态镜像（本地书 false）。 */
    private var chromeSourceVisible by mutableStateOf(true)
    /** 自定义按钮在场态镜像（书源未配 customButton 时 false）。 */
    private var chromeCustomVisible by mutableStateOf(false)
    /** 亮度进度 0..255 镜像。 */
    private var chromeBrightnessProgress by mutableStateOf(AppConfig.readBrightness)
    /** 亮度条在场态镜像（showBrightnessView 偏好门控）。 */
    private var chromeShowBrightnessView by mutableStateOf(
        getPrefBoolean(PreferKey.showBrightnessView, true)
    )
    /** 自动亮度在场态镜像。 */
    private var chromeBrightnessAuto by mutableStateOf(chromeBrightnessAuto())
    /** 亮度条贴边方位镜像：true 贴右，false 贴左。 */
    private var chromeBrightnessVwPosRight by mutableStateOf(AppConfig.brightnessVwPos)

    /**
     * 章句注释条壳层状态（规格 §8）：开合 / 注本勾选 / 当前注文；注释表与偏移真值在 ReadBook /
     * 引擎，本状态件只持 Compose 可观察态，命中与拼接经 [refreshAnnotationBar] 回灌。
     */
    private val annotationBarState = AnnotationBarState()

    /**
     * B30 宿主级批注弹窗离场闸：弹窗在场（OPEN）或离场动画段（EXITING）内，宿主再次发起
     * 打开一律拒收，不叠第二个 Fragment 节点。阶段机复用 B26 [NoteDialogExitGate]
     * （B30 起继承纯 JVM 基类 [io.legado.app.ui.book.read.ink.SheetExitPhaseGate]），
     * 与弹窗实例内守卫同口径；阶段镜像由 onCreate 注册的 Fragment 生命周期回调维护。
     */
    private val noteEntryGate = NoteDialogExitGate()

    /** 批注弹窗离场收束延时：与弹窗内离场动画两段时长同源（遮罩回亮 + Sheet 下降）。 */
    private val noteEntryExitMs =
        (HalfSheetAnchors.MASK_DURATION_MS + HalfSheetAnchors.RISE_DURATION_MS).toLong()

    /** 离场段收束回调：复位宿主闸到 REMOVED，放行下一次打开；Activity 销毁时随 handler 消息一并清除。 */
    private val noteEntryExitRunnable = Runnable { noteEntryGate.finishExit() }

    private val popupAction: PopupAction by lazy {
        PopupAction(this)
    }
    private var readerOverflowPopup: PopupAction? = null

    // region Compose 壳视图：旧 activity_book_read.xml 删除后，下列视图在 AndroidView 工厂内创建、由本类持有。
    // 图层顺序对照旧 XML（自底向上）：readView → inkMood → paragraphReadView → inkView →
    // textMenuPosition → cursorLeft/cursorRight → readMenu → searchMenu → navigationBar →
    // 朗读浮条容器 → inkToolbar。
    /** 排版引擎承载视图（内部持冻结 PageView），不改动其内部，仅经 AndroidView 包裹上屏。 */
    private val readView: ReadView by lazy { ReadView(this, emptyAttrs) }
    private val inkMood: InkMoodView by lazy {
        InkMoodView(this).apply {
            isClickable = false
            isFocusable = false
        }
    }
    private val paragraphReadView: ParagraphReadView by lazy {
        ParagraphReadView(this).apply { visibility = View.GONE }
    }
    private val inkView: InkView by lazy {
        InkView(this).apply { visibility = View.GONE }
    }
    /** 文本动作菜单 / 高亮动作菜单的 0 尺寸不可见锚点 View。 */
    private val textMenuPosition: View by lazy { View(this) }
    private val cursorLeft: ImageView by lazy {
        ImageView(this).apply {
            contentDescription = getString(R.string.select_start)
            setPadding(20.dpToPx(), 0, 0, 16.dpToPx())
            setImageResource(R.drawable.ic_cursor_left)
            invisible()
        }
    }
    private val cursorRight: ImageView by lazy {
        ImageView(this).apply {
            contentDescription = getString(R.string.select_end)
            setPadding(0, 0, 20.dpToPx(), 16.dpToPx())
            setImageResource(R.drawable.ic_cursor_right)
            invisible()
        }
    }
    override val readMenu: ReadMenu by lazy {
        ReadMenu(this).apply { visibility = View.GONE }
    }
    override val searchMenu: SearchMenu by lazy {
        SearchMenu(this).apply { visibility = View.GONE }
    }
    override val navigationBar: View by lazy { View(this) }
    /** 朗读浮条父容器；浮条本体由 ReadAloudControls 内部承载，宿主只提供挂靠父级。 */
    private val aloudFloatBarHost: FrameLayout by lazy { FrameLayout(this) }

    // 手写批注工具条（原 ink_toolbar）内联子项。
    private lateinit var inkDotRed: View
    private lateinit var inkDotBlue: View
    private lateinit var inkDotYellow: View
    private lateinit var inkDotGray: View
    private lateinit var inkWidthPreview: View
    private lateinit var inkWidthLine: View
    private lateinit var inkBtnEraser: TextView
    private lateinit var inkBtnUndo: TextView
    private lateinit var inkBtnDone: TextView
    private val inkToolbar: LinearLayout by lazy { buildInkToolbar() }
    // endregion

    override val isInitFinish: Boolean get() = viewModel.isInitFinish
    override val isScroll: Boolean get() = readView.isScroll
    private val isAutoPage get() = readView.isAutoPage
    override var isShowingSearchResult = false
    override var isSelectingSearchResult = false
        set(value) {
            field = value && isShowingSearchResult
        }
    private val timeBatteryReceiver = TimeBatteryReceiver()
    private var screenTimeOut: Long = 0
    private var loadStates: Boolean = false
    override val pageFactory get() = readView.pageFactory
    override val pageDelegate get() = readView.pageDelegate
    override val headerHeight: Int get() = readView.curPage.headerHeight
    override val imgBgPaddingStart: Int get() = readView.curPage.imgBgPaddingStart
    private val nextPageDebounce by lazy { Debounce { keyPage(PageDirection.NEXT) } }
    private val prevPageDebounce by lazy { Debounce { keyPage(PageDirection.PREV) } }
    private var bookChanged = false
    private var pageChanged = false

    /** 已提示过缺包的书籍 bookUrl；同一本书只提示一次，换书后按新 bookUrl 重新判定（口径同 InkReadActivity）。 */
    private var hintedBookUrl: String? = null
    private val aloudControls by lazy {
        ReadAloudControls(aloudFloatBarHost) { updateReadAloudFloatBar() }
    }

    /** 测试接缝：朗读浮条当前只读快照（仅供 androidTest 状态 / 令牌断言，不改任何行为）。 */
    fun aloudBarUiState(): ReadAloudBarUiState = aloudControls.currentUiState()

    /** 朗读浮条「暂停 / 继续」动作出口（原 ivPauseAloud 点击接线，业务逻辑原样保留）。 */
    fun onAloudBarPauseToggle() {
        if (BaseReadAloudService.pause) ReadAloud.resume(this) else ReadAloud.pause(this)
    }

    /** 朗读浮条「回到朗读位置」动作出口（原 llBackToSpeech 点击接线）。 */
    fun onAloudBarBackToSpeech() = backToSpeakingPosition()

    /** 朗读浮条「从此处朗读」动作出口（原 llReadFromHere 点击接线）。 */
    fun onAloudBarReadFromHere() {
        if (paragraphModeActive) startParagraphFromTop() else ReadBook.readAloud()
    }

    /**
     * X80 朗读宿主：装配 X74 引擎桥 + 进度控制器，承载朗读面板覆盖层。
     * 生命周期随本页 onDestroy 收口（控制器解绑 + 引擎 shutdown）。
     */
    private val ttsReaderHost by lazy { TtsReaderHost(this) }

    /** 已绑定朗读正文的章节实例；同实例（翻页）不重灌，换章 / 重排后新实例才重绑。 */
    private var ttsBoundChapter: TextChapter? = null

    /** 当前朗读句段（含真实起止下标）；null 表示无句段，高亮面据此清空。 */
    private var ttsSpokenSegment: TtsSegment? = null
    private val restoreAloudFollowRunnable = Runnable { restoreAloudFollowOnVisiblePage() }
    /** 最近一次朗读进度的章内字符位置; 供"回到朗读位置"在同章内即时跳转 */
    private var lastReadAloudChapterStart = -1
    private var lastReadAloudChapterIndex = -1
    private val handler by lazy { buildMainHandler() }
    private val screenOffRunnable by lazy { Runnable { keepScreenOn(false) } }
    private val executor = ReadBook.executor
    private val upSeekBarThrottle = throttle(200) {
        runOnUiThread {
            upSeekBarProgress()
            readMenu.upSeekBar()
        }
    }
    private var reviewSummaryAppliedKey: String? = null
    private var reviewSummaryLoadingKey: String? = null
    private var lastReviewDialogRequestAt = 0L
    private var reviewDetailController: ReviewDetailController? = null
    private var reviewSummaryRequestToken = 0L
    private val reviewSummaryCache = object :
        LinkedHashMap<String, ReviewRuleParser.SummaryResult>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ReviewRuleParser.SummaryResult>
        ): Boolean = size > 5
    }
    private val reviewSummaryPrefetchingKeys = HashSet<String>()

    //恢复跳转前进度对话框的交互结果
    private var confirmRestoreProcess: Boolean? = null
    private val networkChangedListener by lazy {
        NetworkChangedListener(this)
    }
    private var justInitData: Boolean = false
    private var syncDialog: AlertDialog? = null
    private var paragraphModeActive = false
    private var pausedParagraphViewport: ParagraphReadView.Viewport? = null
    private data class SpokenLocation(val bookUrl: String, val chapterUrl: String, val itemId: String)
    private var pausedSpokenLocation: SpokenLocation? = null
    private var paragraphReaderSession = 0L
    private var paragraphAloudOnPause = false
    private var paragraphBookOnPause: String? = null
    private var paragraphRenderedPosition: Int? = null
    private var lastParagraphAloudState: Int? = null

    private fun currentSpokenLocation(): SpokenLocation? =
        BaseReadAloudService.currentParagraphProgress()?.let { progress ->
            SpokenLocation(progress.bookUrl, progress.anchor.chapterUrl, progress.anchor.itemId)
        }

    private fun clearPausedParagraphViewport() {
        pausedParagraphViewport = null
        pausedSpokenLocation = null
    }

    fun updateParagraphMode() {
        val enabled = AppConfig.paragraphReadMode
        val changed = paragraphModeActive != enabled
        if (changed) {
            if (paragraphModeActive) paragraphReadView.reportTopItem()
            else readView.updateScrollReadPosition(preserveText = true)
            readView.cancelTouchGestures()
            readView.cancelSelect(true)
            readView.markReadPositionChanged()
            clearPausedParagraphViewport()
        }
        paragraphModeActive = enabled
        readView.visibility = if (enabled) View.INVISIBLE else View.VISIBLE
        readView.importantForAccessibility = if (enabled) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        paragraphReadView.visibility = if (enabled) View.VISIBLE else View.GONE
        paragraphReadView.importantForAccessibility = if (enabled) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (enabled) {
            if (changed) autoPageStop()
            paragraphReadView.upStyle()
            renderParagraphContent()
        } else if (changed) readView.upContent(resetPageOffset = true)
        if (changed && BaseReadAloudService.isRun && ReadBook.curTextChapter?.isCompleted == true) {
            ReadAloud.restoreReadAloudFollow()
            ReadBook.readAloud(!BaseReadAloudService.pause)
        }
        if (enabled && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            if (paragraphReaderSession == 0L) paragraphReaderSession = newParagraphReaderSession()
            ReadBook.paragraphReaderVisibleSession = paragraphReaderSession
        } else {
            ReadBook.paragraphReaderVisibleSession = 0L
            if (!enabled) paragraphReaderSession = 0L
        }
        updateParagraphReadAloudHighlight()
        updateReadAloudFloatBar()
    }

    private fun newParagraphReaderSession() = System.nanoTime().takeIf { it != 0L } ?: 1L

    private fun renderParagraphContent() {
        if (!paragraphModeActive) return
        val chapter = ReadBook.curTextChapter
        val view = paragraphReadView
        if (ReadBook.msg != null || chapter == null || !chapter.isCompleted) {
            view.showMessage(ReadBook.msg ?: getString(R.string.loading))
            return
        }
        val position = ReadBook.durChapterPos
        if (!view.isShowing(chapter)) {
            if (pausedParagraphViewport?.bookUrl != ReadBook.book?.bookUrl ||
                pausedParagraphViewport?.chapterUrl != chapter.chapter.url) clearPausedParagraphViewport()
            val anchor = ReadBook.book?.config?.paragraphAnchor?.takeIf {
                it.chapterUrl == chapter.chapter.url && it.chapterPosition == position
            }
            view.setChapter(chapter, anchor?.itemId, position)
        } else if ((!BaseReadAloudService.isRun || !ReadAloud.followReadAloudPosition) &&
            paragraphRenderedPosition != position) view.scrollToPosition(position)
        paragraphRenderedPosition = position
        view.updateControls()
        updateParagraphReadAloudHighlight()
    }

    private fun updateParagraphReadAloudHighlight() {
        paragraphReadView.updateReadAloudHighlight(
            if (paragraphModeActive) BaseReadAloudService.currentParagraphHighlight() else null
        )
    }

    private fun saveParagraphTop(item: ParagraphItem) {
        if (!paragraphModeActive || paragraphReaderSession == 0L ||
            BaseReadAloudService.isRun && ReadAloud.followReadAloudPosition) return
        val chapter = ReadBook.curTextChapter ?: return
        if (!paragraphReadView.isShowing(chapter)) return
        val book = ReadBook.book ?: return
        val anchor = Book.ParagraphAnchor(chapter.chapter.url, item.id, item.chapterPosition)
        val changed = ReadBook.durChapterPos != item.chapterPosition || book.config.paragraphAnchor != anchor
        ReadBook.durChapterPos = item.chapterPosition
        paragraphRenderedPosition = item.chapterPosition
        book.config.paragraphAnchor = anchor
        if (changed) {
            ReadBook.saveRead(true)
            upSeekBarProgress()
        }
    }

    private fun startParagraphFromTop() {
        val item = paragraphReadView.topItem ?: return
        autoPageStop()
        if (!BaseReadAloudService.isRun) ReadAloud.upReadAloudClass()
        clearPausedParagraphViewport()
        ReadAloud.playParagraph(this, item.chapterPosition, item.id)
    }

    private fun playParagraph() {
        when {
            BaseReadAloudService.isPlay() -> {
                pausedParagraphViewport = paragraphReadView.captureViewport()
                pausedSpokenLocation = currentSpokenLocation()
                ReadAloud.pause(this)
            }
            BaseReadAloudService.isRun -> {
                if (ReadAloud.followReadAloudPosition) {
                    pausedParagraphViewport?.let(paragraphReadView::restoreViewport)
                }
                clearPausedParagraphViewport()
                ReadAloud.resume(this)
            }
            else -> startParagraphFromTop()
        }
    }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        editingHighlight = savedInstanceState?.getParcelable(STATE_EDITING_HIGHLIGHT)
        super.onCreate(savedInstanceState)
        registerNoteEntryGateMirror()
    }

    /**
     * Compose 壳装配入口（基类双路分派在 [isComposeContentView] 下调用）。
     * 图层顺序自底向上：排版引擎四件套 → 选中锚点 / 光标 → 全文搜索菜单 → 导航栏 →
     * 朗读浮条容器 → 手写批注工具条；引擎 ReadView / ParagraphReadView / InkView /
     * InkMoodView 内部一字未改，仅经 AndroidView 上屏。壳层（顶栏 / 底工具条 / 半屏）
     * 由本方法内 Compose 件承接，回调透传本 Activity 既有方法，不新增 VM 依赖。
     */
    override fun renderCompose() {
        setContent {
            Box(Modifier.fillMaxSize()) {
                AndroidView(factory = { readView }, modifier = Modifier.fillMaxSize())
                AndroidView(factory = { inkMood }, modifier = Modifier.fillMaxSize())
                AndroidView(factory = { paragraphReadView }, modifier = Modifier.fillMaxSize())
                AndroidView(factory = { inkView }, modifier = Modifier.fillMaxSize())
                AndroidView(
                    factory = { textMenuPosition },
                    modifier = Modifier.size(0.dp),
                )
                AndroidView(factory = { cursorLeft })
                AndroidView(factory = { cursorRight })
                AndroidView(factory = { searchMenu }, modifier = Modifier.fillMaxSize())
                AndroidView(
                    factory = { navigationBar },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                )
                AndroidView(factory = { aloudFloatBarHost }, modifier = Modifier.fillMaxSize())
                AndroidView(
                    factory = { inkToolbar },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
                )

                // 三态兜底：加载中 / 失败（可重试）/ 空章；READY 不遮正文。
                ReaderStateOverlay(
                    state = chromeLoadState(),
                    message = ReadBook.msg,
                    onRetry = { ReadBook.loadOrUpContent() },
                    modifier = Modifier.fillMaxSize(),
                )

                // 顶栏：返回 / 书名 / 章节名 / 进度 / 更多。
                ReaderTopBar(
                    visible = chromeMenuVisible,
                    bookTitle = chromeBookTitle,
                    chapterTitle = chromeChapterTitle,
                    progressText = chromeProgressText(),
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onBookInfo = { openBookInfoActivity() },
                    onMore = { InkReaderMenuBridge.openMoreMenu() },
                    annotationEnabled = annotationBarState.enabled,
                    annotationHasNote = annotationBarState.hasNote,
                    onAnnotationToggle = { annotationBarState.toggleEnabled() },
                    onAnnotationLongClick = { annotationBarState.togglePanel() },
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                )

                // 顶栏次级动作：章节链接 / 书源动作 / 自定义按钮（旧 ReadMenu 顶栏条目承接件）。
                ReaderTopActionRow(
                    visible = chromeMenuVisible,
                    chapterUrl = chromeChapterUrl,
                    sourceLabel = chromeSourceLabel,
                    sourceVisible = chromeSourceVisible,
                    customVisible = chromeCustomVisible,
                    chapterNameOnly = AppConfig.showReadTitleChapterNameOnly,
                    onUrlClick = { openChapterUrl() },
                    onUrlLongClick = { toggleUrlInBrowser() },
                    onSourceClick = { openSourceActionMenu() },
                    onCustomClick = { triggerCustomButton(false) },
                    onCustomLongClick = { triggerCustomButton(true) },
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                )

                // 底工具条：目录 / 进度 / 夜间 / 字号 / 听书 / 菜单。
                ReaderBottomToolbar(
                    visible = chromeMenuVisible,
                    progress = chromeProgressFraction,
                    nightActive = chromeNightActive,
                    ttsLabel = getString(R.string.read_aloud),
                    onCatalog = {
                        closeReaderMenu()
                        openChapterList()
                    },
                    onSeek = { seekFraction(it) },
                    onNight = { toggleNightTheme() },
                    onFont = {
                        closeReaderMenu()
                        chromeTypePanelVisible = true
                    },
                    onTts = {
                        closeReaderMenu()
                        if (BaseReadAloudService.isRun) {
                            showReadAloudDialog()
                        } else {
                            onClickReadAloud()
                        }
                    },
                    onTtsLongClick = {
                        closeReaderMenu()
                        showReadAloudDialog()
                    },
                    onMenu = { InkReaderMenuBridge.openMoreMenu() },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                )

                // 旧菜单动作行：上一章 / 下一章 / 搜索 / 自动翻页 / 替换规则 / 备忘（旧 ReadMenu 承接件）。
                ReaderActionRow(
                    visible = chromeMenuVisible,
                    prevEnabled = chromePrevEnabled,
                    nextEnabled = chromeNextEnabled,
                    autoPageActive = chromeAutoPageActive,
                    memoVisible = chromeMemoVisible,
                    onPrevChapter = { ReadBook.moveToPrevChapter(upContent = true, toLast = false) },
                    onNextChapter = { ReadBook.moveToNextChapter(true) },
                    onSearch = {
                        closeReaderMenu()
                        openSearchActivity(null)
                    },
                    onAutoPage = {
                        closeReaderMenu()
                        autoPage()
                    },
                    onReplaceRule = { openReplaceRule() },
                    onShowMemo = {
                        closeReaderMenu()
                        showBookMemo()
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                )

                // 章句注释条（规格 §8）：注文随首行偏移轮替；关键词点击走既有词典链路，不新造气泡协议。
                AnnotationBottomBar(
                    text = annotationBarState.barText,
                    visible = annotationBarState.enabled,
                    onTextClick = {
                        AnnotationKeywordRouter.openDict(
                            this@ReadBookActivity,
                            annotationBarState.barText,
                        )
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                )

                // 注本多选小面板：长按右上角「注」图标弹出；勾选回写状态件，空集默认全选。
                AnnotationEditionPanel(
                    available = annotationBarState.availableEditions,
                    selected = annotationBarState.selectedEditions,
                    onToggle = { annotationBarState.toggleEdition(it) },
                    visible = annotationBarState.panelVisible,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = ComponentTokens.space2Xl, end = ComponentTokens.spaceMd),
                )

                // 旧 ll_brightness 竖向亮度条：偏好门控在场，贴边方位随 AppConfig.brightnessVwPos。
                ReaderBrightnessPanel(
                    visible = chromeShowBrightnessView,
                    progress = chromeBrightnessProgress,
                    auto = chromeBrightnessAuto,
                    vwPosRight = chromeBrightnessVwPosRight,
                    onAutoToggle = { toggleBrightnessAuto() },
                    onPosToggle = { toggleBrightnessPos() },
                    onProgress = { onBrightnessProgress(it) },
                    onStop = { onBrightnessStop(it) },
                    modifier = Modifier.align(
                        if (chromeBrightnessVwPosRight) Alignment.CenterEnd else Alignment.CenterStart,
                    ),
                )

                // 阅读菜单半屏（更多）：条目跳转回调收口到既有 CallBack 方法。
                InkMoreMenuSheet(
                    visible = InkReaderMenuBridge.moreMenuVisible,
                    onDismiss = { InkReaderMenuBridge.closeMoreMenu() },
                    onOpenContentEdit = {
                        InkReaderMenuBridge.closeMoreMenu()
                        openReplaceRule()
                    },
                    onOpenStyle = {
                        InkReaderMenuBridge.closeMoreMenu()
                        showReadStyle()
                    },
                    onOpenTypography = {
                        InkReaderMenuBridge.closeMoreMenu()
                        chromeTypePanelVisible = true
                    },
                    onOpenHeaderFooter = {
                        InkReaderMenuBridge.closeMoreMenu()
                        showBookMemo()
                    },
                    onOpenPageTurn = {
                        InkReaderMenuBridge.closeMoreMenu()
                        chromePageTurnVisible = true
                    },
                )

                // 字号 / 行距排版半屏：滑杆回写配置后经 UP_CONFIG 事件走既有重组路径刷新正文。
                TypographyPanelSheet(
                    visible = chromeTypePanelVisible,
                    onDismiss = { chromeTypePanelVisible = false },
                    onStyleChanged = { postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5)) },
                )

                // 翻页方式选择半屏：选中码回传后落盘并重装配保留件翻页委托。
                InkPageTurnSheet(
                    visible = chromePageTurnVisible,
                    currentCode = ReadBook.pageAnim(),
                    onDismiss = { chromePageTurnVisible = false },
                    onSelect = { code ->
                        ReadBook.book?.setPageAnim(code)
                        readView.upPageAnim()
                        chromePageTurnVisible = false
                    },
                )

                reviewDetailController?.let { controller ->
                    ReviewDetailSheet(
                        controller = controller,
                        onDismiss = {
                            controller.close()
                            reviewDetailController = null
                        },
                    )
                }
            }
        }
    }

    /** 收起 Compose 壳菜单：同步镜像位并走既有菜单离场路径，保持系统 UI / 朗读浮条口径一致。 */
    private fun closeReaderMenu() {
        chromeMenuVisible = false
        readMenu.runMenuOut()
    }

    /** 底工具条进度拖动：页口径直跳页，章口径走既有章节跳转回调。 */
    private fun seekFraction(fraction: Float) {
        when (AppConfig.progressBarBehavior) {
            "page" -> {
                val max = (ReadBook.curTextChapter?.pageSize?.minus(1))?.coerceAtLeast(0) ?: 0
                val target = (fraction * max).toInt().coerceIn(0, max)
                ReadBook.skipToPage(target)
            }

            else -> {
                val max = (ReadBook.simulatedChapterSize - 1).coerceAtLeast(0)
                val target = (fraction * max).toInt().coerceIn(0, max)
                skipToChapter(target)
            }
        }
    }

    /** 夜间 / 白天切换：口径同旧壳 onClickNightTheme，翻转偏好后应用日夜主题并回写镜像。 */
    private fun toggleNightTheme() {
        AppConfig.isNightTheme = !AppConfig.isNightTheme
        ThemeConfig.applyDayNight(this)
        chromeNightActive = AppConfig.isNightTheme
    }

    /** 自动亮度判定：旧壳 brightnessAuto()——偏好自动亮度或关闭亮度条时视为自动。 */
    private fun chromeBrightnessAuto(): Boolean {
        return getPrefBoolean("brightnessAuto", true) || !chromeShowBrightnessView
    }

    /** 刷新旧菜单遗留条目壳镜像：章导航 / 链接 / 书源 / 自定义 / 亮度口径照旧壳求值。 */
    private fun refreshChromeMenuState() {
        val chapter = ReadBook.curTextChapter
        chromePrevEnabled = ReadBook.durChapterIndex != 0
        chromeNextEnabled = ReadBook.durChapterIndex != ReadBook.simulatedChapterSize - 1
        chromeChapterUrl = chapter?.let { if (ReadBook.isLocalBook) null else it.chapter.getAbsoluteURL() }
        chromeSourceLabel = ReadBook.bookSource?.bookSourceName ?: getString(R.string.book_source)
        chromeSourceVisible = !ReadBook.isLocalBook
        chromeCustomVisible = ReadBook.bookSource?.customButton == true
        chromeMemoVisible = getPrefBoolean(PreferKey.showBookMemo, false)
        chromeBrightnessProgress = AppConfig.readBrightness
        chromeBrightnessAuto = chromeBrightnessAuto()
        chromeBrightnessVwPosRight = AppConfig.brightnessVwPos
        chromeShowBrightnessView = getPrefBoolean(PreferKey.showBrightnessView, true)
    }

    /** 章节链接动作：浏览器开 / 站内 WebView 承接，口径照旧壳 onClickChapterUrl。 */
    private fun openChapterUrl() {
        if (ReadBook.isLocalBook) return
        val url = chromeChapterUrl ?: return
        if (AppConfig.readUrlInBrowser) {
            openUrl(url.substringBefore(",{"))
        } else {
            Coroutine.async {
                startActivity<WebViewActivity> {
                    putExtra("title", ReadBook.curTextChapter?.title)
                    putExtra("url", url)
                    val bookSource = ReadBook.bookSource
                    putExtra("sourceOrigin", bookSource?.bookSourceUrl)
                    putExtra("sourceName", bookSource?.bookSourceName)
                    putExtra("sourceType", bookSource?.getSourceType())
                }
            }
        }
    }

    /** 章节链接长按：切换「浏览器打开」偏好并落盘，口径照旧壳 onLongClickChapterUrl。 */
    private fun toggleUrlInBrowser() {
        if (ReadBook.isLocalBook) return
        alert(R.string.open_fun) {
            setMessage(R.string.use_browser_open)
            okButton { AppConfig.readUrlInBrowser = true }
            noButton { AppConfig.readUrlInBrowser = false }
        }
    }

    /** 书源动作轻菜单：登录 / 本章付费 / 编辑书源 / 禁用书源，回调收口既有 CallBack。 */
    private fun openSourceActionMenu() {
        val hasLogin = ReadBook.bookSource?.hasLogin() == true
        val canPay = hasLogin && ReadBook.curTextChapter?.isVip == true && ReadBook.curTextChapter?.isPay != true
        popupActionMenu(this) {
            item(getString(R.string.login), "login", hasLogin)
            item(getString(R.string.chapter_pay), "chapterPay", canPay)
            item(getString(R.string.edit_book_source), "editSource")
            item(getString(R.string.disable_book_source), "disableSource")
        }.show(readMenu) { action ->
            when (action) {
                "login" -> showLogin()
                "chapterPay" -> payAction()
                "editSource" -> openSourceEditActivity()
                "disableSource" -> disableSource()
            }
        }
    }

    /** 自定义按钮动作：点按 / 长按走 SourceCallBack.callBackBtn，口径照旧壳。 */
    private fun triggerCustomButton(longClick: Boolean) {
        val book = ReadBook.book ?: return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        val event = if (longClick) SourceCallBack.LONG_CLICK_CUSTOM_BUTTON
        else SourceCallBack.CLICK_CUSTOM_BUTTON
        SourceCallBack.callBackBtn(
            this,
            event,
            ReadBook.bookSource,
            book,
            chapter,
            BookType.text
        )
    }

    /** 自动亮度开关：翻转偏好后回刷亮度态，口径照旧壳 onClickBrightnessAuto。 */
    private fun toggleBrightnessAuto() {
        putPrefBoolean("brightnessAuto", !chromeBrightnessAuto)
        refreshChromeMenuState()
        readMenu.upBrightnessState()
    }

    /** 亮度条贴边方位：切换左 / 右并落盘，口径照旧壳 onToggleBrightnessPos。 */
    private fun toggleBrightnessPos() {
        AppConfig.brightnessVwPos = !AppConfig.brightnessVwPos
        chromeBrightnessVwPosRight = AppConfig.brightnessVwPos
    }

    /** 亮度拖动中：回写进度镜像并改屏亮，口径照旧壳 onBrightnessProgressChanged。 */
    private fun onBrightnessProgress(progress: Int) {
        chromeBrightnessProgress = progress
        readMenu.setScreenBrightness(progress.toFloat())
    }

    /** 亮度松手：进度落盘偏好，口径照旧壳 onBrightnessStopTracking。 */
    private fun onBrightnessStop(progress: Int) {
        AppConfig.readBrightness = progress
    }

    /** 顶栏进度文案：页口径显示页序，章口径显示章序；章未就绪回落空串。 */
    private fun chromeProgressText(): String {
        val chapter = ReadBook.curTextChapter ?: return ""
        return when (AppConfig.progressBarBehavior) {
            "page" -> "${ReadBook.durPageIndex + 1}/${chapter.pageSize.coerceAtLeast(1)}"
            else -> "${ReadBook.durChapterIndex + 1}/${ReadBook.simulatedChapterSize.coerceAtLeast(1)}"
        }
    }

    /** 三态归类：失败优先于加载，空章单列；真值回读 ReadBook，不另存第二份章 / 页状态。 */
    private fun chromeLoadState(): ReaderChromeLoadState {
        if (ReadBook.msg != null) return ReaderChromeLoadState.FAILED
        val chapter = ReadBook.curTextChapter ?: return ReaderChromeLoadState.LOADING
        if (!chapter.isCompleted) return ReaderChromeLoadState.LOADING
        if (chapter.getContent().isNullOrBlank()) return ReaderChromeLoadState.EMPTY
        return ReaderChromeLoadState.READY
    }

    /**
     * 一次性空 [AttributeSet]：用 XmlPullParser 推进到 `<V/>` 的 START_TAG 后经
     * [Xml.asAttributeSet] 取出，等价 XML inflate 到一个没有自定义属性的节点；
     * ReadView 的 attrs 只透传给 `FrameLayout(context, attrs)` 的 super，空属性集与
     * 无自定义属性的 XML 节点完全等价。懒持有只构造一次，不在翻页路径上重复建。
     */
    private val emptyAttrs: AttributeSet by lazy {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader("<V/>"))
        var event = parser.eventType
        while (event != XmlPullParser.START_TAG) {
            event = parser.next()
        }
        Xml.asAttributeSet(parser)
    }

    /**
     * B30 宿主闸阶段镜像：批注 Fragment 恢复在场时把宿主闸同步到 OPEN（覆盖配置重建后
     * Activity 重建、Fragment 被系统保留而宿主闸复位的场景）；Fragment 摘除时先进离场段，
     * 等效离场时长后收束复位。回调只认 [HighlightNoteDialog] 类型，不串其他弹窗阶段。
     */
    private fun registerNoteEntryGateMirror() {
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
                    if (f is HighlightNoteDialog && !noteEntryGate.isComposed) {
                        noteEntryGate.open()
                    }
                }

                override fun onFragmentDestroyed(fm: FragmentManager, f: Fragment) {
                    if (f !is HighlightNoteDialog) return
                    noteEntryGate.beginExit()
                    handler.removeCallbacks(noteEntryExitRunnable)
                    handler.postDelayed(noteEntryExitRunnable, noteEntryExitMs)
                }
            },
            false,
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBundle("pdfZoom", readView.pdfZoom.save())
        outState.putBundle("aloudControls", aloudControls.save())
        outState.putParcelable("pausedParagraphViewport", pausedParagraphViewport)
        outState.putBoolean("paragraphAloudOnPause", paragraphModeActive && BaseReadAloudService.isRun)
        outState.putString("paragraphBookOnPause", ReadBook.book?.bookUrl)
        pausedSpokenLocation?.let { location ->
            outState.putBundle("pausedParagraphSpeech", Bundle().apply {
                putString("book", location.bookUrl)
                putString("chapter", location.chapterUrl)
                putString("item", location.itemId)
            })
        }
        editingHighlight?.let { outState.putParcelable(STATE_EDITING_HIGHLIGHT, it) }
        super.onSaveInstanceState(outState)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)
        attachReaderSheetOverlay()
        attachTtsReaderHost()
        // 预先加载典故词表与字义表，避免首次绘制、首次点击卡顿
        Coroutine.async {
            AllusionDict.preload(this@ReadBookActivity)
            EnDict.preload(this@ReadBookActivity)
            ChineseDict.preload(this@ReadBookActivity)
            Chronology.ensureLoaded(this@ReadBookActivity)
            HanConv.ensureLoaded(this@ReadBookActivity)
            io.legado.app.help.NameResolver.preload(this@ReadBookActivity)
            ContentTextView.preloadDict(this@ReadBookActivity)
        }.onError { it.printOnDebug() }
        viewModel.pendingSourceReimport.observe(this) { showPendingSourceReimport() }
        viewModel.resourceRefreshing.observe(this) { loading ->
            if (readView.pageFactory.isRefreshingResources != loading) {
                if (loading) readView.updateScrollReadPosition()
                readView.pageFactory.isRefreshingResources = loading
                upContent()
            }
        }
        readView.pdfZoom.restore(savedInstanceState?.getBundle("pdfZoom"))
        aloudControls.restore(savedInstanceState?.getBundle("aloudControls"))
        cursorLeft.setColorFilter(accentColor)
        cursorRight.setColorFilter(accentColor)
        cursorLeft.setOnTouchListener(this)
        cursorRight.setOnTouchListener(this)
        // 朗读浮条子按钮（暂停 / 回到朗读位置 / 从此处朗读）本体归 ReadAloudControls 内部持有；
        // 原宿主在子 View 上的点击接线收口到下面三个动作出口，由 controls 重建侧接回回调
        // （见回执「跨模块挂账」R9-C1）。业务动作本体不删、不改空。
        window.setBackgroundDrawable(null)
        upScreenTimeOut()
        ReadBook.register(this)
        readView.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            val width = right - left
            val height = bottom - top
            if (paragraphModeActive && width > 0 && height > 0 &&
                (width != oldRight - oldLeft || height != oldBottom - oldTop)
            ) {
                // ReadView.onSizeChanged has now replaced the provisional background.
                // Refresh only the background so reading position and focus are preserved.
                paragraphReadView.upBackground()
            }
        }
        paragraphReadView.apply {
            onMenu = { showActionMenu() }
            onImage = { item ->
                item.imageSrc?.let { src ->
                    item.imageClick?.let { clickImg(it, src) } ?: oldClickImg(src)
                }
            }
            onPreviousChapter = {
                clearPausedParagraphViewport()
                ReadAloud.changeParagraphChapter(this@ReadBookActivity, false)
            }
            onNextChapter = {
                clearPausedParagraphViewport()
                ReadAloud.changeParagraphChapter(this@ReadBookActivity, true)
            }
            onPlayPause = { playParagraph() }
            onTopItemChanged = { saveParagraphTop(it) }
            onUserScroll = {
                readView.markReadPositionChanged()
                if (BaseReadAloudService.isRun) clearPausedParagraphViewport()
                if (BaseReadAloudService.isRun && ReadAloud.followReadAloudPosition) {
                    ReadAloud.detachReadAloudFollow()
                    updateReadAloudFloatBar()
                }
            }
        }
        updateParagraphMode()
        @Suppress("DEPRECATION")
        if (paragraphModeActive) {
            pausedParagraphViewport = savedInstanceState?.getParcelable("pausedParagraphViewport")
            paragraphAloudOnPause = savedInstanceState?.getBoolean("paragraphAloudOnPause") == true
            paragraphBookOnPause = savedInstanceState?.getString("paragraphBookOnPause")
            savedInstanceState?.getBundle("pausedParagraphSpeech")?.let { state ->
                val book = state.getString("book") ?: return@let
                val chapter = state.getString("chapter") ?: return@let
                val item = state.getString("item") ?: return@let
                pausedSpokenLocation = SpokenLocation(book, chapter, item)
            }
        }
        onBackPressedDispatcher.addCallback(this) {
            if (isShowingSearchResult) {
                exitSearchMenu()
                restoreLastBookProcess()
                return@addCallback
            }
            //拦截返回供恢复阅读进度
            if (ReadBook.lastBookProgress != null && confirmRestoreProcess != false) {
                restoreLastBookProcess()
                return@addCallback
            }
            if (BaseReadAloudService.isPlay()) {
                ReadAloud.pause(this@ReadBookActivity)
                toastOnUi(R.string.read_aloud_pause)
                return@addCallback
            }
            if (isAutoPage) {
                autoPageStop()
                return@addCallback
            }
            if (getPrefBoolean("disableReturnKey") && !menuLayoutIsVisible) {
                return@addCallback
            }
            finish()
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        viewModel.initReadBookConfig(intent)
        ChapterProvider.clearReviewProviders()
        readView.doOnLayout {
            Looper.myQueue().addIdleHandler {
                viewModel.initData(intent)
                false
            }
        }
        justInitData = true
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        clearPausedParagraphViewport()
        paragraphAloudOnPause = false
        paragraphBookOnPause = null
        setIntent(intent)
        editingHighlight = null
        resetBookmarkObserver()
        resetReviewSummaryState()
        viewModel.initData(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        upSystemUiVisibility()
        if (hasFocus) {
            readMenu.upBrightnessState()
        } else if (!menuLayoutIsVisible) {
            ReadBook.cancelPreDownloadTask()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        upSystemUiVisibility()
        readView.upStatusBar()
        upBookmarkIndicator()
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        if (!isTopResumedActivity) {
            ReadBook.cancelPreDownloadTask()
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onResume() {
        super.onResume()
        ReadBook.readStartTime = System.currentTimeMillis()
        if (bookChanged) {
            bookChanged = false
            ReadBook.callBack = this
            viewModel.initData(intent)
            justInitData = true
        } else {
            //web端阅读时，app处于阅读界面，本地记录会覆盖web保存的进度，在此处恢复
            ReadBook.webBookProgress?.let {
                ReadBook.setProgress(it)
                ReadBook.webBookProgress = null
            }
        }
        upSystemUiVisibility()
        registerReceiver(timeBatteryReceiver, timeBatteryReceiver.filter)
        readView.upTime()
        updateParagraphMode()
        if (paragraphModeActive) {
            paragraphReaderSession = newParagraphReaderSession()
            ReadBook.paragraphReaderVisibleSession = paragraphReaderSession
            if (paragraphAloudOnPause && paragraphBookOnPause == ReadBook.book?.bookUrl &&
                ReadAloud.followReadAloudPosition) {
                val location = currentSpokenLocation()
                if (BaseReadAloudService.pause && location != null) {
                    val viewport = ParagraphReadView.Viewport(location.bookUrl, location.chapterUrl, location.itemId, 0)
                    if (pausedParagraphViewport == null || pausedSpokenLocation != location) {
                        pausedParagraphViewport = viewport
                        pausedSpokenLocation = location
                    }
                    pausedParagraphViewport?.let(paragraphReadView::restoreViewport)
                } else if (BaseReadAloudService.isPlay()) backToSpeakingPosition()
                else if (!BaseReadAloudService.isRun) {
                    clearPausedParagraphViewport()
                    ReadBook.book?.let { book ->
                        ReadBook.openChapter(book.durChapterIndex, book.durChapterPos, success = {
                            renderParagraphContent()
                            book.config.paragraphAnchor?.let { paragraphReadView.followSpeech(it.itemId) }
                        })
                    }
                }
            }
        }
        paragraphAloudOnPause = false
        updateReadAloudFloatBar()
        screenOffTimerStart()
        // 网络监听，当从无网切换到网络环境时同步进度（注意注册的同时就会收到监听，因此界面激活时无需重复执行同步操作）
        networkChangedListener.register()
        networkChangedListener.onNetworkChanged = {
            // 当网络是可用状态且无需初始化时同步进度（初始化中已有同步进度逻辑）
            if (AppConfig.syncBookProgressPlus && NetworkUtils.isAvailable() && !justInitData && ReadBook.inBookshelf) {
                ReadBook.syncProgress({ progress -> sureNewProgress(progress) })
            }
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        showPendingSourceReimport()
    }

    private fun showPendingSourceReimport() {
        val pending = viewModel.pendingSourceReimport.value ?: return
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            supportFragmentManager.isStateSaved) return
        viewModel.pendingSourceReimport.value = null
        if (ReadBook.book?.bookUrl != pending.bookUrl || ReadBook.book?.origin != pending.sourceUrl) return
        if (supportFragmentManager.findFragmentByTag("readerSourceReimport") != null) return
        ImportBookSourceDialog(pending.json, reimportBookUrl = pending.bookUrl,
            reimportSourceUrl = pending.sourceUrl).show(supportFragmentManager, "readerSourceReimport")
    }

    override fun onPause() {
        if (paragraphModeActive) paragraphReadView.reportTopItem()
        paragraphAloudOnPause = paragraphModeActive && BaseReadAloudService.isRun
        paragraphBookOnPause = ReadBook.book?.bookUrl
        ReadBook.paragraphReaderVisibleSession = 0L
        paragraphReaderSession = 0L
        super.onPause()
        readView.cancelTouchGestures()
        autoPageStop()
        backupJob?.cancel()
        readView.updateScrollReadPosition()
        ReadBook.saveRead()
        ReadBook.cancelPreDownloadTask()
        unregisterReceiver(timeBatteryReceiver)
        upSystemUiVisibility()
        if (!BuildConfig.DEBUG && ReadBook.inBookshelf) {
            if (AppConfig.syncBookProgressPlus) {
                ReadBook.syncProgress()
            } else {
                ReadBook.uploadProgress()
            }
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
        justInitData = false
        networkChangedListener.unRegister()
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.book_read, menu)
        menu.iconItemOnLongClick(R.id.menu_change_source) {
            showChangeSourceMenu(it)
        }
        menu.iconItemOnLongClick(R.id.menu_refresh) {
            showRefreshMenu(it)
        }
        readMenu.refreshMenuColorFilter()
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onShowActivityOverflowMenu(anchor: View, menu: Menu): Boolean {
        showReaderOverflowMenu(anchor, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        this.menu = menu
        upMenu()
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.findItem(R.id.menu_same_title_removed)?.isChecked =
            ReadBook.curTextChapter?.sameTitleRemoved == true
        return super.onMenuOpened(featureId, menu)
    }

    /**
     * 更新菜单
     */
    private fun upMenu() {
        val menu = menu ?: return
        // Keep configuration reachable if the shared popup must fall back to the native menu.
        menu.findItem(R.id.menu_reader_all_features)?.isVisible = true
        val book = ReadBook.book ?: return
        val onLine = !book.isLocal
        for (i in 0 until menu.size) {
            val item = menu[i]
            when (item.groupId) {
                R.id.menu_group_on_line -> item.isVisible = onLine
                R.id.menu_group_local -> item.isVisible = !onLine
                R.id.menu_group_text -> item.isVisible = book.isLocalTxt
                R.id.menu_group_epub -> item.isVisible = book.isEpub
                else -> when (item.itemId) {
                    R.id.menu_enable_replace -> {
                        item.isVisible = !AppConfig.manualReplaceRule
                        item.isChecked = book.getUseReplaceRule()
                    }
                    R.id.menu_manual_replace_rule -> item.isVisible = AppConfig.manualReplaceRule
                    R.id.menu_re_segment -> item.isChecked = book.getReSegment()
//                    R.id.menu_enable_review -> {
//                        item.isVisible = BuildConfig.DEBUG
//                        item.isChecked = AppConfig.enableReview
//                    }

                    R.id.menu_reimport_source -> item.isVisible = onLine
                    R.id.menu_reverse_content -> {
                        item.isVisible = onLine
                        item.isChecked = ReadBook.curTextChapter?.chapter?.takeIf {
                            it.bookUrl == book.bookUrl && it.index == ReadBook.durChapterIndex
                        }?.let { BookHelp.isContentReversed(book, it) } == true
                    }
                    R.id.menu_del_ruby_tag -> item.isChecked = book.getDelTag(Book.rubyTag)
                    R.id.menu_del_h_tag -> item.isChecked = book.getDelTag(Book.hTag)
                }
            }
        }
        lifecycleScope.launch {
            val show = ReadBook.inBookshelf && withContext(IO) {
                AppWebDav.isOk
            }
            menu.findItem(R.id.menu_get_progress)?.isVisible = show
            menu.findItem(R.id.menu_cover_progress)?.isVisible = show
            menu.findItem(R.id.menu_reader_more)?.isVisible = hasHiddenReaderItems(menu)
        }
        menu.findItem(R.id.menu_reader_more)?.isVisible = hasHiddenReaderItems(menu)
    }

    @SuppressLint("RestrictedApi")
    private fun showReaderOverflowMenu(anchor: View, menu: Menu) {
        val overflowItems = menu.visibleReaderOverflowItems()
        val visibleByKey = menu.readerOverflowItemsByKey()
        val config = loadReaderMenuConfig(this)
        val primaryItems = config.primary.mapNotNull { visibleByKey[it] }.toMutableList()
        val moreItems = config.more.mapNotNull { visibleByKey[it] }
        val placedIds = (primaryItems + moreItems).mapTo(HashSet()) { it.itemId }

        // Keep newly added overflow actions available until they get a config entry.
        overflowItems
            .filter { item ->
                item.itemId !in placedIds &&
                    item.itemId != R.id.menu_reader_more &&
                    item.itemId != R.id.menu_reader_all_features
            }
            .forEach { primaryItems += it }

        val popupItems = buildList {
            addAll(primaryItems.map(::toReaderPopupItem))
            add(
                PopupAction.PopupActionItem(
                    title = "朗读面板",
                    value = ACTION_TTS_PANEL,
                )
            )
            if (moreItems.isNotEmpty()) {
                add(
                    PopupAction.PopupActionItem(
                        title = getString(R.string.reader_menu_more),
                        value = ACTION_READER_MORE
                    )
                )
            }
            add(
                PopupAction.PopupActionItem(
                    title = getString(R.string.reader_menu_all_features),
                    value = ACTION_READER_CONFIG
                )
            )
        }
        readerOverflowPopup?.dismiss()
        val popup = PopupAction(this)
        readerOverflowPopup = popup
        popup.setVertical(true)
        popup.setActionItems(popupItems)
        popup.onActionClick = { action ->
            popup.dismiss()
            when {
                action == ACTION_READER_MORE -> showReaderMoreMenu(anchor, menu)
                action == ACTION_READER_CONFIG -> showReaderMenuConfig()
                action == ACTION_TTS_PANEL -> ttsReaderHost.togglePanel()
                action.startsWith(ACTION_READER_ITEM_PREFIX) -> action
                    .removePrefix(ACTION_READER_ITEM_PREFIX)
                    .toIntOrNull()
                    ?.let { id -> menu.findItem(id)?.let(::onCompatOptionsItemSelected) }
            }
        }
        popup.setOnDismissListener {
            if (readerOverflowPopup === popup) readerOverflowPopup = null
        }
        popup.showAsDropDown(anchor, 0, 4.dpToPx())
    }

    @SuppressLint("RestrictedApi")
    private fun showReaderMoreMenu(anchor: View, menu: Menu) {
        val visibleByKey = menu.readerOverflowItemsByKey()
        val config = loadReaderMenuConfig(this)
        val moreItems = config.more.mapNotNull { visibleByKey[it] }
        if (moreItems.isEmpty()) return
        readerOverflowPopup?.dismiss()
        val popup = PopupAction(this)
        readerOverflowPopup = popup
        popup.setVertical(true)
        popup.setActionItems(moreItems.map(::toReaderPopupItem))
        popup.onActionClick = { action ->
            popup.dismiss()
            action.removePrefix(ACTION_READER_ITEM_PREFIX)
                .toIntOrNull()
                ?.let { id -> menu.findItem(id)?.let(::onCompatOptionsItemSelected) }
        }
        popup.setOnDismissListener {
            if (readerOverflowPopup === popup) readerOverflowPopup = null
        }
        popup.showAsDropDown(anchor, 0, 4.dpToPx())
    }

    private fun toReaderPopupItem(item: MenuItem): PopupAction.PopupActionItem {
        return PopupAction.PopupActionItem(
            title = item.title?.toString().orEmpty(),
            value = ACTION_READER_ITEM_PREFIX + item.itemId,
            icon = item.icon?.constantState?.newDrawable()?.mutate(),
            enabled = item.isEnabled,
            checkable = item.isCheckable,
            checked = item.isChecked
        )
    }

    private fun hasHiddenReaderItems(menu: Menu): Boolean {
        val visibleKeys = menu.readerOverflowItemsByKey().keys
        return loadReaderMenuConfig(this).more.any(visibleKeys::contains)
    }

    @SuppressLint("RestrictedApi")
    private fun Menu.visibleReaderOverflowItems(): List<MenuItem> {
        return (0 until size()).mapNotNull { index ->
            getItem(index).takeIf { item ->
                if (!item.isVisible) return@takeIf false
                val impl = item as? MenuItemImpl ?: return@takeIf false
                impl.requiresOverflow() || impl.requestsActionButton() && !impl.isActionButton
            }
        }
    }

    @SuppressLint("RestrictedApi")
    private fun Menu.readerOverflowItemsByKey(): Map<String, MenuItem> {
        val overflowIds = visibleReaderOverflowItems().mapTo(HashSet()) { it.itemId }
        return ReaderMenuItem.entries.mapNotNull { descriptor ->
            descriptor.findVisible(this)
                ?.takeIf { it.itemId in overflowIds }
                ?.let { descriptor.key to it }
        }.toMap()
    }

    private fun showChangeSourceMenu(anchor: View) {
        popupActionMenu(this) {
            item(getString(R.string.chapter_change_source), "chapter")
            item(getString(R.string.batch_chapter_change_source), "batchChapter")
            item(getString(R.string.book_change_source), "book")
        }.show(anchor) { action ->
            when (action) {
                "chapter" -> showChapterChangeSource()
                "batchChapter" -> showChapterChangeSource(batchMode = true)
                "book" -> showBookChangeSource()
            }
        }
    }

    private fun showRefreshMenu(anchor: View) {
        popupActionMenu(this) {
            item(getString(R.string.menu_refresh_dur), "dur")
            item(getString(R.string.menu_refresh_after), "after")
            item(getString(R.string.menu_refresh_all), "all")
            item(getString(R.string.menu_refresh_resources), "resources")
        }.show(anchor) { action ->
            when (action) {
                "dur" -> refreshDurChapter()
                "after" -> refreshAfterChapters()
                "all" -> refreshAllChapters()
                "resources" -> {
                    resetReviewSummaryState()
                    ReadBook.book?.let { viewModel.refreshResources(it, includePreloaded = true) }
                }
            }
        }
    }

    private fun showBookChangeSource() {
        readMenu.runMenuOut()
        ReadBook.book?.let {
            // [legacy 不可达 · X27] 本 Activity 仅在 manifest 注册（exported=false），仓内无显式
            // Intent 启动站点；旧 ChangeBookSourceDialog 启动点保留仅作历史回源对照，阅读页换源
            // 入口已由 ui/book/search/SourceCompareSheetDialog 取代。不可达故不改指向，
            // 不另挂第二套换源链路；旧弹窗类本体随 changesource 保留壳另行处置。
            showDialogFragment(ChangeBookSourceDialog(it.name, it.author))
        }
    }

    private fun showChapterChangeSource(batchMode: Boolean = false) {
        lifecycleScope.launch {
            val book = ReadBook.book ?: return@launch
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
                ?: return@launch
            readMenu.runMenuOut()
            showDialogFragment(
                ChangeChapterSourceDialog(
                    book.name,
                    book.author,
                    chapter.index,
                    chapter.title,
                    batchMode = batchMode,
                )
            )
        }
    }

    private fun refreshDurChapter() {
        resetReviewSummaryState()
        if (ReadBook.bookSource == null) {
            upContent()
        } else {
            ReadBook.book?.let {
                if (viewModel.resourceThemeChanged(it)) {
                    viewModel.refreshResources(it, includePreloaded = false)
                    return@let
                }
                ReadBook.preserveCurrentPositionForRefresh()
                ReadBook.curTextChapter = null
                readView.upContent()
                viewModel.refreshContentDur(it)
            }
        }
    }

    private fun refreshAfterChapters() {
        resetReviewSummaryState()
        if (ReadBook.bookSource == null) {
            upContent()
        } else {
            ReadBook.book?.let {
                ReadBook.clearTextChapter()
                readView.upContent()
                viewModel.refreshContentAfter(it)
            }
        }
    }

    private fun refreshAllChapters() {
        if (ReadBook.bookSource == null) {
            resetReviewSummaryState()
            upContent()
        } else {
            ReadBook.book?.let {
                refreshContentAll(it)
            }
        }
    }

    /**
     * 菜单
     */
    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_reader_more -> {
                val anchor = readMenu.findViewById<View>(R.id.title_bar)
                    ?: readMenu
                menu?.let { showReaderMoreMenu(anchor, it) }
                return true
            }

            R.id.menu_reader_all_features -> {
                showReaderMenuConfig()
                return true
            }

            R.id.menu_change_source -> showBookChangeSource()

            R.id.menu_refresh -> refreshDurChapter()

            R.id.menu_download -> showDownloadDialog()
            R.id.menu_add_bookmark -> addBookmark()
            R.id.menu_hand_annotate -> startHandAnnotation()
            R.id.menu_relation -> startActivity(Intent(this, RelationActivity::class.java))
            R.id.menu_highlight_rule -> startActivity<HighlightRuleActivity>()
            R.id.menu_simulated_reading -> showSimulatedReading()
            R.id.menu_edit_content -> ContentEditDialog.newInstance()?.let {
                showDialogFragment(it)
            }
            R.id.menu_reimport_source -> viewModel.prepareSourceReimport()
            R.id.menu_update_toc -> ReadBook.book?.let {
                if (it.isEpub) {
                    BookHelp.clearCache(it)
                    EpubFile.clear()
                }
                if (it.isMobi) {
                    MobiFile.clear()
                }
                loadChapterList(it)
            }

            R.id.menu_enable_replace -> changeReplaceRuleState()
            R.id.menu_manual_replace_rule -> showDialogFragment<ManualReplaceRulesDialog>()
            R.id.menu_re_segment -> ReadBook.book?.let {
                it.setReSegment(!it.getReSegment())
                item.isChecked = it.getReSegment()
                ReadBook.loadContent(false)
            }

//            R.id.menu_enable_review -> {
//                AppConfig.enableReview = !AppConfig.enableReview
//                item.isChecked = AppConfig.enableReview
//                ReadBook.loadContent(false)
//            }

            R.id.menu_del_ruby_tag -> ReadBook.book?.let {
                item.isChecked = !item.isChecked
                if (item.isChecked) {
                    it.addDelTag(Book.rubyTag)
                } else {
                    it.removeDelTag(Book.rubyTag)
                }
                refreshContentAll(it)
            }

            R.id.menu_del_h_tag -> ReadBook.book?.let {
                item.isChecked = !item.isChecked
                if (item.isChecked) {
                    it.addDelTag(Book.hTag)
                } else {
                    it.removeDelTag(Book.hTag)
                }
                refreshContentAll(it)
            }

            R.id.menu_page_anim -> showPageAnimConfig {
                readView.upPageAnim()
                ReadBook.loadContent(false)
            }

            R.id.menu_log -> showDialogFragment<AppLogDialog>()
            R.id.menu_toc_regex -> showDialogFragment(
                TxtTocRuleDialog(ReadBook.book?.tocUrl)
            )

            R.id.menu_reverse_content -> ReadBook.book?.let {
                viewModel.reverseContent(it)
            }

            R.id.menu_set_charset -> showCharsetConfig()
            R.id.menu_image_style -> {
                val imgStyles =
                    arrayListOf(
                        Book.imgStyleDefault, Book.imgStyleFull, Book.imgStyleText,
                        Book.imgStyleSingle
                    )
                selector(
                    R.string.image_style,
                    imgStyles
                ) { _, index ->
                    val imageStyle = imgStyles[index]
                    ReadBook.book?.setImageStyle(imageStyle)
                    if (imageStyle == Book.imgStyleSingle) {
                        ReadBook.book?.setPageAnim(0)  // 切换图片样式single后，自动切换为覆盖
                        readView.upPageAnim()
                    }
                    ReadBook.loadContent(false)
                }
            }

            R.id.menu_get_progress -> ReadBook.book?.let {
                viewModel.syncBookProgress(it) { progress ->
                    sureSyncProgress(progress)
                }
            }

            R.id.menu_cover_progress -> ReadBook.book?.let {
                ReadBook.uploadProgress(true) { toastOnUi(R.string.upload_book_success) }
            }

            R.id.menu_same_title_removed -> {
                ReadBook.book?.let {
                    val contentProcessor = ContentProcessor.get(it)
                    val textChapter = ReadBook.curTextChapter
                    if (textChapter != null
                        && !textChapter.sameTitleRemoved
                        && !contentProcessor.removeSameTitleCache.contains(
                            textChapter.chapter.getFileName("nr")
                        )
                    ) {
                        toastOnUi("未找到可移除的重复标题")
                    }
                }
                viewModel.reverseRemoveSameTitle()
            }

            R.id.menu_effective_replaces -> showDialogFragment<EffectiveReplacesDialog>()

            R.id.menu_help -> showHelp()
        }
        return super.onCompatOptionsItemSelected(item)
    }

    private fun refreshContentAll(book: Book) {
        resetReviewSummaryState()
        ReadBook.clearTextChapter()
        readView.upContent()
        viewModel.refreshContentAll(book)
    }

    private fun resetReviewSummaryState() {
        reviewSummaryRequestToken++
        reviewSummaryAppliedKey = null
        reviewSummaryLoadingKey = null
        synchronized(reviewSummaryCache) {
            reviewSummaryCache.clear()
        }
        synchronized(reviewSummaryPrefetchingKeys) {
            reviewSummaryPrefetchingKeys.clear()
        }
        ChapterProvider.clearReviewProviders()
    }

    /**
     * 按键拦截,显示菜单
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        val action = event.action
        val isDown = action == 0

        if (keyCode == KeyEvent.KEYCODE_MENU) {
            if (isDown && !readMenu.canShowMenu) {
                readMenu.runMenuIn()
                return true
            }
            if (!isDown && !readMenu.canShowMenu) {
                readMenu.canShowMenu = true
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /**
     * 鼠标滚轮和手表旋钮事件
     */
    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_SCROLL) {
            val axisValue = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER) ->
                    event.getAxisValue(MotionEvent.AXIS_SCROLL)

                event.source and InputDevice.SOURCE_CLASS_POINTER != 0 ->
                    event.getAxisValue(MotionEvent.AXIS_VSCROLL)

                else -> return super.onGenericMotionEvent(event)
            }
            if (!axisValue.isFinite() || axisValue == 0f) {
                return super.onGenericMotionEvent(event)
            }
            LogUtils.d("onGenericMotionEvent", "axisValue = $axisValue")
            val direction = if (axisValue < 0f) PageDirection.NEXT else PageDirection.PREV
            mouseWheelPage(direction, axisValue)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    /**
     * 按键事件
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (menuLayoutIsVisible) {
            return super.onKeyDown(keyCode, event)
        }
        val longPress = event.repeatCount > 0
        when {
            isPrevKey(keyCode) -> {
                handleKeyPage(PageDirection.PREV, longPress)
                return true
            }

            isNextKey(keyCode) -> {
                handleKeyPage(PageDirection.NEXT, longPress)
                return true
            }
        }
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> if (volumeKeyPage(PageDirection.PREV, longPress)) {
                return true
            }

            KeyEvent.KEYCODE_VOLUME_DOWN -> if (volumeKeyPage(PageDirection.NEXT, longPress)) {
                return true
            }

            KeyEvent.KEYCODE_PAGE_UP -> {
                handleKeyPage(PageDirection.PREV, longPress)
                return true
            }

            KeyEvent.KEYCODE_PAGE_DOWN -> {
                handleKeyPage(PageDirection.NEXT, longPress)
                return true
            }

            KeyEvent.KEYCODE_SPACE -> {
                handleKeyPage(PageDirection.NEXT, longPress)
                return true
            }
        }

        return super.onKeyDown(keyCode, event)
    }

    /**
     * 松开按键事件
     */
    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN -> {
                if (volumeKeyPage(PageDirection.NONE, false)) {
                    return true
                }
            }

        }
        return super.onKeyUp(keyCode, event)
    }

    // 按下点到光标图标中心的偏移
    private var cursorTouchOffsetX = 0f
    private var cursorTouchOffsetY = 0f

    // 光标图标尺寸, 不含扩大触摸范围的内边距
    private val View.iconWidth get() = width - paddingLeft - paddingRight
    private val View.iconHeight get() = height - paddingTop - paddingBottom

    /**
     * view触摸,文字选择
     */
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouch(v: View, event: MotionEvent): Boolean = run {
        if (!readView.isTextSelected) {
            return false
        }
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                textActionMenu.dismiss()
                cursorTouchOffsetX =
                    SelectCursorGeometry.touchOffset(event.x, v.paddingLeft, v.iconWidth)
                cursorTouchOffsetY =
                    SelectCursorGeometry.touchOffset(event.y, v.paddingTop, v.iconHeight)
            }

            MotionEvent.ACTION_MOVE -> {
                val rawX = event.rawX + cursorTouchOffsetX
                val rawY = event.rawY + cursorTouchOffsetY
                when {
                    v === cursorLeft -> if (!readView.curPage.getReverseStartCursor()) {
                        readView.selectStartMoveAtRaw(
                            rawX + cursorLeft.iconWidth,
                            rawY - cursorLeft.iconHeight
                        )
                    } else {
                        readView.selectEndMoveAtRaw(
                            rawX - cursorRight.iconWidth,
                            rawY - cursorRight.iconHeight
                        )
                    }

                    v === cursorRight -> if (readView.curPage.getReverseEndCursor()) {
                        readView.selectStartMoveAtRaw(
                            rawX + cursorLeft.iconWidth,
                            rawY - cursorLeft.iconHeight
                        )
                    } else {
                        readView.selectEndMoveAtRaw(
                            rawX - cursorRight.iconWidth,
                            rawY - cursorRight.iconHeight
                        )
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                readView.dismissTextMagnifier()
                readView.curPage.resetReverseCursor()
                showTextActionMenu()
            }
        }
        return true
    }

    /**
     * 更新文字选择开始位置
     */
    override fun upSelectedStart(x: Float, y: Float, top: Float) = run {
        cursorLeft.x =
            SelectCursorGeometry.startCursorX(x, cursorLeft.width, cursorLeft.paddingRight)
        cursorLeft.y = SelectCursorGeometry.cursorY(y, cursorLeft.paddingTop)
        cursorLeft.visible(true)
        textMenuPosition.x = x
        textMenuPosition.y = top
    }

    /**
     * 更新文字选择结束位置
     */
    override fun upSelectedEnd(x: Float, y: Float) = run {
        cursorRight.x = SelectCursorGeometry.endCursorX(x, cursorRight.paddingLeft)
        cursorRight.y = SelectCursorGeometry.cursorY(y, cursorRight.paddingTop)
        cursorRight.visible(true)
    }

    /**
     * 取消文字选择
     */
    override fun onCancelSelect() = run {
        cursorLeft.invisible()
        cursorRight.invisible()
        textActionMenu.dismiss()
    }

    override fun onLongScreenshotTouchEvent(event: MotionEvent): Boolean {
        return readView.onTouchEvent(event)
    }

    /**
     * 显示文本操作菜单
     */
    override fun showTextActionMenu() {
        textActionMenu.show(
            textMenuPosition,
            readView.rootView.height,
            textMenuPosition.x.toInt(),
            textMenuPosition.y.toInt(),
            cursorLeft.y.toInt() + cursorLeft.height,
            cursorRight.x.toInt(),
            cursorRight.y.toInt() + cursorRight.height
        )
    }

    private var editingHighlightTime: Long? = null
    private var editingHighlightSnapshot: BookHighlight? = null
    private var editingHighlight: BookHighlight?
        get() {
            val time = editingHighlightTime ?: return null
            val snapshot = editingHighlightSnapshot
            return ReadBook.highlights.firstOrNull {
                it.time == time && (snapshot == null ||
                        it.bookName == snapshot.bookName && it.bookAuthor == snapshot.bookAuthor)
            } ?: snapshot?.takeIf { it.time == time }
        }
        set(value) {
            editingHighlightTime = value?.time
            editingHighlightSnapshot = value
        }
    private var highlightStyleDialog: HighlightStyleDialog? = null
    private var highlightPopup: PopupAction? = null

    private fun showHighlightActionMenu(highlight: BookHighlight, x: Float, y: Float) {
        editingHighlight = highlight
        textMenuPosition.x = x
        textMenuPosition.y = y
        highlightPopup?.dismiss()
        highlightPopup = popupActionMenu(this) {
            item(getString(R.string.highlight_style), ACTION_HIGHLIGHT_STYLE)
            item(getString(R.string.highlight_note), ACTION_HIGHLIGHT_NOTE)
            item(getString(R.string.highlight_create_rule), ACTION_HIGHLIGHT_CREATE_RULE)
            item(getString(android.R.string.copy), ACTION_HIGHLIGHT_COPY)
            item(getString(R.string.delete), ACTION_HIGHLIGHT_DELETE)
            danger(ACTION_HIGHLIGHT_DELETE)
        }.show(textMenuPosition) { action ->
            when (action) {
                ACTION_HIGHLIGHT_STYLE -> {
                    val dialog = HighlightStyleDialog()
                    highlightStyleDialog = dialog
                    showDialogFragment(dialog)
                }

                ACTION_HIGHLIGHT_NOTE -> openHighlightNoteDialog(highlight)
                ACTION_HIGHLIGHT_CREATE_RULE -> showDialogFragment(
                    HighlightRuleEditDialog.create(
                        pattern = highlight.bookText,
                        scope = ReadBook.book?.name,
                        style = highlight.style
                    )
                )
                ACTION_HIGHLIGHT_COPY -> sendToClip(highlight.bookText)
                ACTION_HIGHLIGHT_DELETE -> {
                    ReadBook.removeHighlight(highlight)
                    if (editingHighlight?.time == highlight.time) editingHighlight = null
                }
            }
        }
    }

    /**
     * B30 宿主级离场闸接线：批注弹窗的唯一宿主打开点。第一道过 [noteEntryGate] 的
     * [NoteDialogExitGate.canOpen]——离场动画段（EXITING）第二次发起打开直接拒收，口径同
     * B21 `ReaderSheetState.open` 的 `exitGate.canOpen` 兜底闸；第二道经
     * [NoteDialogExitGate.tryOpen] 挡在场段（OPEN）重复节点；两道都通过才 show。
     * 阶段镜像见 [registerNoteEntryGateMirror]。对照 B21 `openReaderSheet` 的
     * `isOpen || isExiting` 双闸口径。
     */
    private fun openHighlightNoteDialog(highlight: BookHighlight) {
        // 第一道：离场段拒收（动画播放中不叠新弹窗）；在场段判重不归本闸，走第二道。
        if (!noteEntryGate.canOpen) return
        // 第二道：在场段不叠第二个 Fragment 节点；tryOpen 仅 REMOVED 放行并登记新会话。
        if (!noteEntryGate.tryOpen()) return
        showDialogFragment(HighlightNoteDialog(highlight))
    }

    override fun onHighlightClick(highlight: BookHighlight, x: Float, y: Float) {
        showHighlightActionMenu(highlight, x, y)
    }

    /**
     * B1 接线：点字详情请求出口。View 层只打包请求，宿主在此采弹起前快照后交给
     * [readerSheetState]，由 Compose 覆盖层渲染统一 InkHalfSheet；本方法不滚动正文、
     * 不改写选中 / 下划线状态。
     *
     * B20 入口闸：半屏已开则直接返回，不再发请求、不重复采快照；状态层 [ReaderSheetState.open]
     * 另有 isOpen 兜底闸，连点竞态下不叠第二层、首份快照基线不被冲掉。
     * B21 离场闸：离场动画播放中（isExiting）同样拒收新请求，动画收束前不叠新半屏；
     * 状态层 open 另有 exitGate 兜底闸。
     */
    override fun openReaderSheet(request: ReaderDetailRequest) {
        if (readerSheetState.isOpen || readerSheetState.isExiting) return
        readerSheetState.open(request, captureReaderSnapshot())
    }

    /**
     * 挂载点字详情 Compose 覆盖层。覆盖层自身不画背景：InkHalfSheet 以 dialog 模式
     * 起独立窗口承载遮罩与 Sheet，宿主阅读页不被重排、不被重算 layout（切片-11 §5.4）。
     */
    private fun attachReaderSheetOverlay() {
        val sheetHost = ComposeView(this).apply {
            setContent {
                ReaderSheetOverlay(
                    state = readerSheetState,
                    onDismiss = {
                        readerSheetState.dismiss(captureReaderSnapshot())
                    },
                )
            }
        }
        window.addContentView(
            sheetHost,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    /**
     * X80：挂载朗读宿主覆盖层，接当前句段高亮回执，并把当前章正文灌入朗读桥。
     */
    private fun attachTtsReaderHost() {
        ttsReaderHost.onSegmentHighlight = { segment ->
            ttsSpokenSegment = segment
            applyTtsAloudSpan(segment)
        }
        ttsReaderHost.attach()
        bindTtsReaderChapter()
    }

    /**
     * 把当前章真实正文灌给朗读宿主。同章节实例（章内翻页）不重灌，避免重置朗读游标；
     * 换章 / 章节重排后实例变更才重绑。重灌时控制器先停旧句，新章从首句待命，不自动续读。
     */
    private fun bindTtsReaderChapter() {
        val chapter = ReadBook.curTextChapter ?: return
        if (chapter === ttsBoundChapter) return
        ttsBoundChapter = chapter
        val content = chapter.takeIf { it.isCompleted }?.getContent().orEmpty()
        ttsReaderHost.bindChapter(content)
    }

    /**
     * 朗读句段高亮：按 [TtsSegment] 真实 charStart 点亮当前页既有朗读高亮槽。
     * 旧槽口径为起点亮到段尾，charEnd 不落旧槽（起止下标由宿主 / 控制器原样持有）；
     * 无句段时清空全部页朗读标记。下标越界守卫兜底，不向阅读视图抛异常。
     */
    private fun applyTtsAloudSpan(segment: TtsSegment?) {
        val chapter = ReadBook.curTextChapter ?: return
        chapter.pages.forEach { it.removePageAloudSpan() }
        if (segment == null) return
        val content = chapter.getContent()
        if (segment.charStart < 0 || segment.charEnd > content.length) return
        val pageIndex = chapter.getPageIndexByCharIndex(segment.charStart)
            .takeIf { it >= 0 } ?: return
        val page = chapter.getPage(pageIndex) ?: return
        val offset = segment.charStart - chapter.getReadLength(pageIndex)
        if (offset >= 0) page.upPageAloudSpan(offset)
    }

    /**
     * 采集当前阅读页只读快照：章序号 / 段内偏移 / 滚动像素 / 下划线可见性 / 已选段集合。
     * 快照只用于开合前后逐字段比对，采集过程不回写任何阅读状态；选中段集合在遗留横排
     * 通道无独立选中模型，先置空集，待竖排壳选中态接入后补齐。
     */
    private fun captureReaderSnapshot(): ReaderSnapshot {
        val bookUrl = ReadBook.book?.bookUrl.orEmpty()
        return ReaderSnapshot(
            chapterIndex = ReadBook.durChapterIndex,
            segmentOffset = ReadBook.durChapterPos,
            scrollPosition = readView.scrollY,
            underlineVisible = ReadBook.highlights.any { it.bookUrl == bookUrl },
            selectedSegments = emptySet(),
        )
    }

    override fun onHighlightRuleClick(ruleId: Long, x: Float, y: Float) {
        textMenuPosition.x = x
        textMenuPosition.y = y
        highlightPopup?.dismiss()
        highlightPopup = popupActionMenu(this) {
            item(getString(R.string.edit), ACTION_HIGHLIGHT_RULE_EDIT)
            item(getString(R.string.highlight_rule), ACTION_HIGHLIGHT_RULE_MANAGE)
            item(getString(R.string.highlight_rule_disable), ACTION_HIGHLIGHT_RULE_DISABLE)
            danger(ACTION_HIGHLIGHT_RULE_DISABLE)
        }.show(textMenuPosition) { action ->
            when (action) {
                ACTION_HIGHLIGHT_RULE_EDIT -> showDialogFragment(
                    HighlightRuleEditDialog.edit(ruleId)
                )

                ACTION_HIGHLIGHT_RULE_MANAGE -> startActivity<HighlightRuleActivity>()
                ACTION_HIGHLIGHT_RULE_DISABLE -> disableHighlightRule(ruleId)
            }
        }
    }

    private fun disableHighlightRule(ruleId: Long) {
        val rule = ReadBook.highlightRules.firstOrNull { it.id == ruleId }
            ?.copy(isEnabled = false) ?: return
        Coroutine.async(lifecycleScope) { appDb.highlightRuleDao.update(rule) }
            .onFinally { ReadBook.upHighlightRules() }
    }

    override fun currentHighlightStyle(): HighlightStyle {
        return editingHighlight?.styleObj() ?: HighlightStyle()
    }

    override fun onHighlightStyleChanged(style: HighlightStyle) {
        editingHighlight?.let { highlight ->
            ReadBook.updateHighlightStyle(highlight, style)
            ReadBook.saveLastHighlightStyle(style)
        }
    }

    override fun pickHighlightColor(dialogId: Int, initial: Int, withAlpha: Boolean) {
        val presets = if (withAlpha) HighlightColors.bg else HighlightColors.text
        ColorPickerDialog.newBuilder()
            .setColor(initial.takeIf { it != 0 } ?: presets.first())
            .setShowAlphaSlider(withAlpha)
            .setDialogType(ColorPickerDialog.TYPE_PRESETS)
            .setPresets(presets)
            .setDialogId(dialogId)
            .show(this)
    }

    private fun refreshHighlightStyleDialog() {
        highlightStyleDialog?.refresh()
        (supportFragmentManager.findFragmentByTag(HighlightStyleDialog::class.simpleName)
                as? HighlightStyleDialog)?.refresh()
    }

    /**
     * 当前选择的文本
     */
    override val selectedText: String get() = readView.getSelectText()

    /**
     * 文本选择菜单操作
     */
    override fun onMenuItemSelected(itemId: Int): Boolean {
        when (itemId) {
            R.id.menu_aloud_from_here -> lifecycleScope.launch {
                readView.aloudStartSelect()
            }

            R.id.menu_aloud -> when (AppConfig.contentSelectSpeakMod) {
                1 -> lifecycleScope.launch {
                    readView.aloudStartSelect()
                }

                else -> speak(readView.getSelectText())
            }

            R.id.menu_bookmark -> readView.curPage.let {
                val bookmark = it.createBookmark()
                if (bookmark == null) {
                    toastOnUi(R.string.create_bookmark_error)
                } else {
                    showDialogFragment(BookmarkDialog(bookmark))
                }
                return true
            }

            R.id.menu_highlight -> readView.curPage.let {
                val style = visibleHighlightStyle(
                    GSON.fromJsonObject<HighlightStyle>(
                        getPrefString(PreferKey.highlightLastStyle)
                    ).getOrNull()
                )
                val anchorX = textMenuPosition.x
                val anchorY = textMenuPosition.y
                val highlight = it.createHighlight(style)
                if (highlight == null) {
                    toastOnUi(R.string.create_highlight_error)
                } else {
                    ReadBook.addHighlight(highlight)
                    readView.post {
                        showHighlightActionMenu(highlight, anchorX, anchorY)
                    }
                }
                return true
            }

            R.id.menu_replace -> {
                val scopes = arrayListOf<String>()
                ReadBook.book?.name?.let {
                    scopes.add(it)
                }
                ReadBook.bookSource?.bookSourceUrl?.let {
                    scopes.add(it)
                }
                val text = selectedText.lineSequence().joinToString("\n") { it.trim() }
                replaceActivity.launch(
                    ReplaceEditActivity.startIntent(
                        this,
                        id = -1L,
                        pattern = text,
                        scope = scopes.joinToString(";")
                    )
                )
                return true
            }

            R.id.menu_search_content -> {
                // Y-04 注释条关键词：先规整成干净词条再走既有书内检索链路；取不到词不发空检索。
                val keyword = AnnotationKeywordRouter.normalizeKeyword(selectedText)
                if (keyword.isEmpty()) {
                    toastOnUi("未取到可检索的关键词")
                    return true
                }
                viewModel.searchContentQuery = keyword
                openSearchActivity(keyword)
                return true
            }

            R.id.menu_dict -> {
                // Y-04 注释条关键词：复用既有词典气泡链路；空词由路由器轻提示并兜底，不新建检索器。
                AnnotationKeywordRouter.openDict(this, selectedText)
                return true
            }
        }
        return false
    }

    /**
     * 文本选择菜单操作完成
     */
    override fun onMenuActionFinally() = run {
        textActionMenu.dismiss()
        readView.cancelSelect()
    }

    override fun onEditTextActionMenu() {
        showTextSelectMenuConfig()
    }

    fun showTextSelectMenuConfig() {
        showDialogFragment(TextSelectMenuConfigDialog())
    }

    fun showReaderMenuConfig() {
        showDialogFragment(ReaderMenuConfigDialog())
    }

    fun refreshReaderMenu() {
        invalidateOptionsMenu()
    }

    private fun speak(text: String) {
        if (tts == null) {
            tts = TTS()
        }
        tts?.speak(text)
    }

    /**
     * 鼠标滚轮翻页
     */
    private fun mouseWheelPage(direction: PageDirection, distance: Float) {
        if (menuLayoutIsVisible || !AppConfig.mouseWheelPage) {
            return
        }
        if (paragraphModeActive) {
            paragraphReadView.scrollByPixels(
                -(distance * (AppConfig.mouseWheelScrollSpeed / 2f)).toInt()
            )
        } else if (readView.isScroll) {
            // 滚动视图时滚动,否则翻页
            val scrollDistance = (distance * (AppConfig.mouseWheelScrollSpeed / 2f)).toInt()
            (readView.pageDelegate as? ScrollPageDelegate)?.curPage?.scroll(scrollDistance)
        } else {
            keyPageDebounce(direction, mouseWheel = true, longPress = false)
        }
    }

    /**
     * 音量键翻页
     */
    private fun volumeKeyPage(direction: PageDirection, longPress: Boolean): Boolean {
        if (!AppConfig.volumeKeyPage) {
            return false
        }
        if (!AppConfig.volumeKeyPageOnPlay && BaseReadAloudService.isPlay()) {
            return false
        }
        handleKeyPage(direction, longPress)
        return true
    }

    private fun handleKeyPage(direction: PageDirection, longPress: Boolean) {
        if (AppConfig.keyPageOnLongPress || direction == PageDirection.NONE) {
            keyPage(direction)
        } else {
            keyPageDebounce(direction, longPress = longPress)
        }
    }

    private fun keyPageDebounce(
        direction: PageDirection,
        mouseWheel: Boolean = false,
        longPress: Boolean
    ) {
        if (longPress) {
            return
        }
        nextPageDebounce.apply {
            wait = if (mouseWheel) 200L else 600L
            leading = !mouseWheel
            trailing = mouseWheel
        }
        prevPageDebounce.apply {
            wait = if (mouseWheel) 200L else 600L
            leading = !mouseWheel
            trailing = mouseWheel
        }
        when (direction) {
            PageDirection.NEXT -> nextPageDebounce.invoke()
            PageDirection.PREV -> prevPageDebounce.invoke()
            else -> {}
        }
    }

    private fun keyPage(direction: PageDirection) {
        if (paragraphModeActive) {
            if (direction != PageDirection.NONE) paragraphReadView.scrollScreen(direction == PageDirection.NEXT)
            return
        }
        readView.cancelTouchGestures()
        readView.cancelSelect()
        readView.pageDelegate?.isCancel = false
        readView.pageDelegate?.keyTurnPage(direction)
    }

    override fun upMenuView() {
        handler.post {
            upMenu()
            readMenu.upBookView()
            inkMood.setChapter(ReadBook.curTextChapter?.title)
            chromeBookTitle = ReadBook.book?.name.orEmpty()
            chromeChapterTitle = ReadBook.curTextChapter?.title.orEmpty()
            chromeProgressFraction = chromeFraction()
            refreshAnnotationBar()
            refreshChromeMenuState()
        }
    }

    override fun loadChapterList(book: Book) {
        ReadBook.upMsg(getString(R.string.toc_updateing))
        viewModel.loadChapterList(book)
    }

    /**
     * 内容加载完成
     */
    override fun contentLoadFinish() {
        lifecycleScope.launch(Main.immediate) {
            observeBookmarks()
            if (intent.getBooleanExtra("readAloud", false)) {
                intent.removeExtra("readAloud")
                ReadBook.readAloud()
            }
            loadStates = true
            loadReviewSummaryIfNeeded()
            checkMissingPackHint()
            bindTtsReaderChapter()
        }
    }

    /**
     * 缺包提示：书籍归属未安装数据包时弹可操作提示（去补齐 → 跳数据馆）。
     * 判定 / 跳转口径复用 [PackMissingHintConnector]，与 InkReadActivity 同口径，旧壳不另写匹配规则；
     * 同一本书只提示一次。
     */
    private fun checkMissingPackHint() {
        val book = ReadBook.book ?: return
        if (hintedBookUrl == book.bookUrl) return
        hintedBookUrl = book.bookUrl
        when (val state = PackMissingHintConnector.evaluate(book)) {
            is PackMissingHintConnector.PackHintState.Absent -> Unit
            is PackMissingHintConnector.PackHintState.Present -> showMissingPackHint(state)
        }
    }

    /** 缺包提示框：主按钮跳数据馆补齐；次按钮关闭，不阻断阅读。 */
    private fun showMissingPackHint(state: PackMissingHintConnector.PackHintState.Present) {
        alert("数据包未安装") {
            setMessage(state.reason)
            positiveButton("去补齐") {
                PackMissingHintConnector.requestOpenDataStore(state.packId, state.reason)
            }
            negativeButton("暂不")
        }
    }

    /**
     * 更新内容
     */
    override fun upContent(
        relativePosition: Int,
        resetPageOffset: Boolean,
        readPositionVersion: Long?,
        success: (() -> Unit)?
    ) {
        lifecycleScope.launch {
            val shouldResetPageOffset = resetPageOffset &&
                (readPositionVersion == null || isReadPositionVersionCurrent(readPositionVersion))
            readView.cancelTouchGesturesOnContentUpdate()
            if (paragraphModeActive) renderParagraphContent()
            else readView.upContent(relativePosition, shouldResetPageOffset)
            scheduleAloudFollowCheck()
            observeBookmarks()
            upBookmarkIndicator()
            bindTtsReaderChapter()
            if (relativePosition == 0) {
                upSeekBarProgress()
            }
            loadStates = false
            loadReviewSummaryIfNeeded()
            success?.invoke()
        }
    }

    override fun readPositionVersion(): Long {
        return readView.getReadPositionVersion()
    }

    override fun isReadPositionVersionCurrent(version: Long): Boolean {
        return readView.getReadPositionVersion() == version
    }

    override suspend fun upContentAwait(
        relativePosition: Int,
        resetPageOffset: Boolean,
        readPositionVersion: Long?,
        success: (() -> Unit)?
    ) = withContext(Main.immediate) {
        val shouldResetPageOffset = resetPageOffset &&
            (readPositionVersion == null || isReadPositionVersionCurrent(readPositionVersion))
        readView.cancelTouchGesturesOnContentUpdate()
        if (paragraphModeActive) renderParagraphContent()
        else readView.upContent(relativePosition, shouldResetPageOffset)
        scheduleAloudFollowCheck()
        observeBookmarks()
        upBookmarkIndicator()
        if (relativePosition == 0) {
            upSeekBarProgress()
        }
        loadStates = false
        loadReviewSummaryIfNeeded()
    }

    override fun upPageAnim(upRecorder: Boolean) {
        lifecycleScope.launch {
            readView.upPageAnim(upRecorder)
            upBookmarkIndicator()
        }
    }

    override fun notifyBookChanged() {
        bookChanged = true
        if (!ReadBook.inBookshelf) {
            viewModel.removeFromBookshelf { super.finish() }
        }
    }

    override fun cancelSelect() {
        runOnUiThread {
            readView.cancelSelect()
        }
    }

    /**
     * 页面改变
     */
    override fun pageChanged() {
        pageChanged = true
        if (inkMode) {
            saveInk()
            loadInk()
        }
        if (!isScroll) aloudControls.onMovement(100f)
        readView.onPageChange()
        // 翻页宣纸轻擦声（切片-23:17）；play 内部裁决后后台合成播放，不阻塞翻页主线程。
        InkSoundPool.play(SfxAssetKeys.SFX_PAGE_TURN)
        highlightPopup?.dismiss()
        handler.post {
            upBookmarkIndicator()
            upSeekBarProgress()
            restoreAloudFollowOnVisiblePage()
        }
        executor.execute {
            startBackupJob()
        }
    }

    override fun onReadScroll(offset: Int) {
        if (BaseReadAloudService.isRun && !isAutoPage) {
            ReadAloud.detachReadAloudFollow()
            aloudControls.onMovement(-offset * 100f / ChapterProvider.visibleHeight.coerceAtLeast(1))
            scheduleAloudFollowCheck()
        }
        // 滚动后首行偏移变化：重查当前偏移注释；注释表按章缓存，不每帧重读 assets。
        refreshAnnotationBar()
    }

    fun showReadAloudControls(resetPosition: Boolean = false) {
        aloudControls.reveal(resetPosition)
        scheduleAloudFollowCheck()
    }

    private fun scheduleAloudFollowCheck() {
        // Manual navigation emits detach before changing the displayed page.
        handler.removeCallbacks(restoreAloudFollowRunnable)
        handler.post(restoreAloudFollowRunnable)
    }

    private fun restoreAloudFollowOnVisiblePage() {
        if (paragraphModeActive) return
        if (!BaseReadAloudService.isRun || ReadAloud.followReadAloudPosition ||
            !getPrefBoolean(PreferKey.readAloudControlsRealtime, true)
        ) return
        val chapterStart = ReadAloud.readAloudChapterStart
        val chapterIndex = ReadAloud.readAloudChapterIndex
        if (chapterStart < 0 || chapterIndex != ReadBook.durChapterIndex) return
        val chapter = ReadBook.curTextChapter ?: return
        if (readView.curPage.textPage !== chapter.getPage(ReadBook.durPageIndex)) return
        val (visibleChapter, line) = readView.getReadAloudPos() ?: return
        if (visibleChapter != chapterIndex) return
        val speakingPage = chapter.getPageByReadPos(chapterStart) ?: return
        if (chapter.getPageByReadPos(line.chapterPosition) !== speakingPage) return
        ReadAloud.restoreReadAloudFollow()
        speakingPage.upPageAloudSpan(chapterStart - chapter.getReadLength(speakingPage.index))
        readView.upContent(resetPageOffset = false)
    }

    /**
     * 更新进度条位置
     */
    private fun upSeekBarProgress() {
        val progress = when (AppConfig.progressBarBehavior) {
            "page" -> ReadBook.durPageIndex
            else /* chapter */ -> ReadBook.durChapterIndex
        }
        readMenu.setSeekPage(progress)
        chromeProgressFraction = chromeFraction()
        refreshAnnotationBar()
    }

    /** 注释表章级缓存键：书名 / 章节名；换章才重读 assets，滚动帧内只跑纯命中过滤。 */
    private var annotationCacheKey: String = ""
    private var annotationCache: List<io.legado.app.help.annot.ChapterAnnotation> = emptyList()

    /**
     * 刷新注释条（规格 §8）：当前章注释表 + 首行偏移回灌 [annotationBarState]；
     * 无注 / 无命中 / 排版未就绪由状态件兜底空条，不崩、不占位。注释表按章缓存，不每帧读 assets。
     */
    private fun refreshAnnotationBar() {
        val book = ReadBook.book?.name.orEmpty()
        val title = ReadBook.curTextChapter?.title.orEmpty()
        val key = "$book/$title"
        val annotations = if (key == annotationCacheKey) {
            annotationCache
        } else {
            AnnotationProvider.loadChapter(this, book, title)
                .also { annotationCache = it; annotationCacheKey = key }
        }
        annotationBarState.refresh(annotations, currentFirstLineOffset())
    }

    /** 当前屏幕首行章节偏移；章节 / 页 / 行缺失回落 null，不猜最近行。 */
    private fun currentFirstLineOffset(): Int? {
        val chapter = ReadBook.curTextChapter ?: return null
        val page = chapter.getPage(ReadBook.durPageIndex) ?: return null
        return page.lines.firstOrNull()?.chapterPosition
    }

    /** 进度 0..1 镜像：页口径按章页数，章口径按模拟章数；分母缺失回落 0，不除零。 */
    private fun chromeFraction(): Float {
        return when (AppConfig.progressBarBehavior) {
            "page" -> {
                val max = (ReadBook.curTextChapter?.pageSize?.minus(1))?.coerceAtLeast(0) ?: 0
                if (max <= 0) 0f else ReadBook.durPageIndex.toFloat() / max
            }

            else -> {
                val max = (ReadBook.simulatedChapterSize - 1).coerceAtLeast(0)
                if (max <= 0) 0f else ReadBook.durChapterIndex.toFloat() / max
            }
        }
    }

    /**
     * 显示菜单
     */
    override fun showMenuBar() {
        chromeMenuVisible = true
        readMenu.runMenuIn()
    }

    /**
     * 回到朗读位置：恢复页面跟随朗读，并精确跳到当前朗读位置。
     * 同章内直接定位到已记录的朗读字符位置；跨章时打开朗读所在章节并定位到该字符位置。
     * 全程不打断当前朗读。
     */
    override fun backToSpeakingPosition() {
        if (!BaseReadAloudService.isRun) return
        if (paragraphModeActive) {
            val progress = BaseReadAloudService.currentParagraphProgress() ?: return
            if (ReadBook.book?.bookUrl != progress.bookUrl) return
            val follow = {
                val current = BaseReadAloudService.currentParagraphProgress()
                if (current != null && current.bookUrl == progress.bookUrl &&
                    current.chapterIndex == ReadBook.durChapterIndex) {
                    ReadAloud.restoreReadAloudFollow()
                    ReadBook.durChapterPos = current.chapterPosition
                    ReadBook.book?.config?.paragraphAnchor = current.anchor
                    clearPausedParagraphViewport()
                    renderParagraphContent()
                    paragraphReadView.followSpeech(current.anchor.itemId)
                }
            }
            if (progress.chapterIndex != ReadBook.durChapterIndex) {
                ReadBook.openChapter(progress.chapterIndex, progress.chapterPosition, success = { follow() })
            } else follow()
            return
        }
        val speakingChapterIndex = ReadAloud.readAloudChapterIndex
        // 优先用观察到的进度; 回退到服务里存活的朗读位置(Activity 重建后进度事件可能尚未到达)
        val chapterStart = lastReadAloudChapterStart.takeIf {
            lastReadAloudChapterIndex == speakingChapterIndex && it >= 0
        }
            ?: ReadAloud.readAloudChapterStart
        when {
            speakingChapterIndex >= 0 && speakingChapterIndex != ReadBook.durChapterIndex -> {
                // 跨章：打开朗读所在章节并精确定位到朗读字符位置。
                // openChapter 会先脱离跟随, 故在加载完成回调里再恢复跟随。
                val durChapterPos = chapterStart.coerceAtLeast(0)
                val bookUrl = ReadBook.book?.bookUrl
                ReadBook.openChapter(speakingChapterIndex, durChapterPos) {
                    if (BaseReadAloudService.isRun && ReadBook.book?.bookUrl == bookUrl &&
                        ReadBook.durChapterIndex == speakingChapterIndex &&
                        ReadAloud.readAloudChapterIndex == speakingChapterIndex
                    ) {
                        ReadAloud.restoreReadAloudFollow()
                        upTextChapterAloudSpan(ReadAloud.readAloudChapterStart)
                    }
                }
            }

            else -> {
                ReadAloud.restoreReadAloudFollow()
                if (chapterStart >= 0) upTextChapterAloudSpan(chapterStart)
            }
        }
    }

    /**
     * 把显示页定位到章内字符位置并绘制朗读高亮。
     */
    private fun upTextChapterAloudSpan(chapterStart: Int) {
        if (chapterStart < 0) return
        val textChapter = ReadBook.curTextChapter ?: return
        lifecycleScope.launch(IO) {
            ReadBook.durChapterPos = chapterStart
            val pageIndex = ReadBook.durPageIndex
            val aloudSpanStart = chapterStart - textChapter.getReadLength(pageIndex)
            textChapter.getPage(pageIndex)?.upPageAloudSpan(aloudSpanStart)
            upContent()
        }
    }

    override val oldBook: Book?
        get() = ReadBook.book

    override fun changeTo(
        source: BookSource,
        book: Book,
        toc: List<BookChapter>,
        onSuccess: () -> Unit,
    ) {
        resetReviewSummaryState()
        if (!book.isAudio) {
            viewModel.changeTo(book, toc, onSuccess)
        } else {
            ReadAloud.stop(this)
            lifecycleScope.launch {
                withContext(IO) {
                    ReadBook.book?.migrateTo(book, toc)
                    book.removeType(BookType.updateError)
                    replaceBookAfterSourceChange(ReadBook.book, book, toc)
                }
                onSuccess()
                startActivityForBook(book)
                finish()
            }
        }
    }

    override fun replaceContent(content: String) {
        ReadBook.book?.let {
            viewModel.saveContent(it, content)
        }
    }

    override fun contentCached(chapterIndex: Int) {
        if (chapterIndex in ReadBook.durChapterIndex - 1..ReadBook.durChapterIndex + 1) {
            ReadBook.clearTextChapter()
            ReadBook.loadContent(resetPageOffset = false)
        }
    }

    override fun showActionMenu() {
        when {
            BaseReadAloudService.isRun -> showReadAloudDialog()
            isAutoPage -> showDialogFragment<AutoReadDialog>()
            isShowingSearchResult -> searchMenu.runMenuIn()
            else -> readMenu.runMenuIn()
        }
    }

    /**
     * 显示朗读菜单
     */
    override fun showReadAloudDialog() {
        showDialogFragment<ReadAloudDialog>()
    }

    /**
     * 自动翻页
     */
    override fun autoPage() {
        if (paragraphModeActive) return
        ReadAloud.stop(this)
        if (isAutoPage) {
            autoPageStop()
        } else {
            readView.autoPager.start()
            readMenu.setAutoPage(true)
            chromeAutoPageActive = true
            screenTimeOut = -1L
            screenOffTimerStart()
        }
    }

    override fun autoPageStop() {
        if (isAutoPage) {
            readView.autoPager.stop()
            readMenu.setAutoPage(false)
            chromeAutoPageActive = false
            dismissDialogFragment<AutoReadDialog>()
            upScreenTimeOut()
        }
    }

    override fun openSourceEditActivity() {
        ReadBook.bookSource?.let {
            sourceEditActivity.launch {
                putExtra("sourceUrl", it.bookSourceUrl)
            }
        }
    }

    override fun openBookInfoActivity() {
        ReadBook.book?.let {
            bookInfoActivity.launch {
                putExtra("name", it.name)
                putExtra("author", it.author)
            }
        }
    }

    /**
     * 替换
     */
    override fun openReplaceRule() {
        replaceActivity.launch(Intent(this, ReplaceRuleActivity::class.java))
    }

    /**
     * 打开目录
     */
    override fun openChapterList() {
        ReadBook.book?.let {
            tocActivity.launch(it.bookUrl)
        }
    }

    /**
     * 打开搜索界面
     */
    override fun openSearchActivity(searchWord: String?) {
        val book = ReadBook.book ?: return
        readView.updateScrollReadPosition()
        val chapterIndex = ReadBook.durChapterIndex
        val chapterPosition = ReadBook.durChapterPos
        val chapter = ReadBook.curTextChapter?.takeIf {
            it.isCompleted && it.chapter.bookUrl == book.bookUrl && it.chapter.index == chapterIndex
        }
        val query = searchWord ?: viewModel.searchContentQuery
        val results = viewModel.searchResultList?.takeIf { it.firstOrNull()?.query == query }
        val resultIndex = viewModel.searchResultIndex
        openSearchJob?.cancel()
        openSearchJob = lifecycleScope.launch {
            val anchor = withContext(Default) {
                chapter?.let {
                    ContentSearchAnchor.capture(
                        chapterIndex, it.getContent(), it.layoutTitleLength, chapterPosition,
                    )
                }
            }
            searchContentActivity.launch {
                putExtra("bookUrl", book.bookUrl)
                putExtra("searchChapterIndex", chapterIndex)
                putExtra("searchAnchorKey", IntentData.put(anchor))
                putExtra("searchWord", query)
                putExtra("searchResultIndex", resultIndex)
                results?.let {
                    IntentData.put("searchResultList", it)
                }
            }
        }
    }

    /**
     * 禁用书源
     */
    override fun disableSource() {
        resetReviewSummaryState()
        viewModel.disableSource()
    }

    /**
     * 显示阅读样式配置
     */
    override fun showReadStyle() {
        showDialogFragment<ReadStyleDialog>()
    }

    /**
     * 显示更多设置
     */
    override fun showMoreSetting() {
        showDialogFragment<MoreConfigDialog>()
    }

    override fun showBookMemo() {
        ReadBook.book?.let { book ->
            showDialogFragment<io.legado.app.ui.widget.dialog.BookMemoDialog> {
                putString("bookUrl", book.bookUrl)
            }
        }
    }

    override fun showSearchSetting() {
        showDialogFragment<MoreConfigDialog>()
    }

    /**
     * 更新状态栏,导航栏
     */
    override fun upSystemUiVisibility() {
        upSystemUiVisibility(isInMultiWindow, !menuLayoutIsVisible, bottomDialog > 0)
        upNavigationBarColor()
    }

    // 退出全文搜索
    override fun exitSearchMenu() {
        searchJumpGeneration++
        searchJumpJob?.cancel()
        if (isShowingSearchResult) {
            isShowingSearchResult = false
            searchMenu.invalidate()
            searchMenu.invisible()
            ReadBook.clearSearchResult()
            readView.cancelSelect(true)
        }
    }

    /* 恢复到 全文搜索/进度条跳转前的位置 */
    private fun restoreLastBookProcess() {
        if (confirmRestoreProcess == true) {
            ReadBook.restoreLastBookProgress()
        } else if (confirmRestoreProcess == null) {
            alert(R.string.draw) {
                setMessage(R.string.restore_last_book_process)
                yesButton {
                    confirmRestoreProcess = true
                    ReadBook.restoreLastBookProgress() //恢复启动全文搜索前的进度
                }
                noButton {
                    ReadBook.lastBookProgress = null
                    confirmRestoreProcess = false
                }
                onCancelled {
                    ReadBook.lastBookProgress = null
                    confirmRestoreProcess = false
                }
            }
        }
    }

    override fun showLogin() {
        ReadBook.bookSource?.let {
            startActivity<SourceLoginActivity> {
                putExtra("bookType", BookType.text)
            }
        }
    }

    override fun payAction() {
        val book = ReadBook.book ?: return
        if (book.isLocal) return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        if (chapter == null) {
            toastOnUi("no chapter")
            return
        }
        alert(R.string.chapter_pay) {
            setMessage(chapter.title)
            yesButton {
                Coroutine.async(lifecycleScope) {
                    val source =
                        ReadBook.bookSource ?: throw NoStackTraceException("no book source")
                    val payAction = source.getContentRule().payAction
                    if (payAction.isNullOrBlank()) {
                        throw NoStackTraceException("no pay action")
                    }
                    val java = SourceLoginJsExtensions(this@ReadBookActivity, source, BookType.text)
                    runScriptWithContext {
                        source.evalJS(payAction) {
                            put("java", java)
                            put("book", book)
                            put("chapter", chapter)
                            put("title", chapter.title)
                            put("baseUrl", chapter.url)
                            put("result", null)
                            put("src", null)
                        }.toString()
                    }
                }.onSuccess(IO) {
                    if (it.isAbsUrl()) {
                        startActivity<WebViewActivity> {
                            val bookSource = ReadBook.bookSource
                            putExtra("title", getString(R.string.chapter_pay))
                            putExtra("url", it)
                            putExtra("sourceOrigin", bookSource?.bookSourceUrl)
                            putExtra("sourceName", bookSource?.bookSourceName)
                            putExtra("sourceType", bookSource?.getSourceType())
                        }
                    } else if (it.isTrue()) {
                        //购买成功后刷新目录
                        ReadBook.book?.let {
                            ReadBook.curTextChapter = null
                            BookHelp.delContent(book, chapter)
                            loadChapterList(book)
                        }
                    }
                }.onError {
                    AppLog.put("执行购买操作出错\n${it.localizedMessage}", it, true)
                }
            }
            noButton()
        }
    }

    /**
     * 点击图片
     */
    override fun oldClickImg(src: String): Boolean {
        val urlMatcher = paramPattern.matcher(src)
        if (urlMatcher.find()) {
            val urlOptionStr = src.substring(urlMatcher.end())
            val urlOptionMap = GSON.fromJsonObject<Map<String, String>>(urlOptionStr).getOrNull()
            val click = urlOptionMap?.get("click")
            if (click != null) {
                Coroutine.async(lifecycleScope,IO) {
                    val source = ReadBook.bookSource ?: return@async
                    val java = SourceLoginJsExtensions(this@ReadBookActivity, source, BookType.text)
                    val book = ReadBook.book ?: return@async
                    val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
                    runScriptWithContext {
                        source.evalJS(click) {
                            put("java", java)
                            put("book", book)
                            put("chapter", chapter)
                            put("result", src)
                        }
                    }
                }.onError {
                    AppLog.put("执行图片链接click键值出错\n${it.localizedMessage}", it, true)
                }
                return true
            }
            val jsStr = urlOptionMap?.get("js") ?: return false
            Coroutine.async(lifecycleScope, IO) {
                val source = ReadBook.bookSource ?: return@async
                val book = ReadBook.book ?: return@async
                val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
                val urlNoOption = src.take(urlMatcher.start())
                AnalyzeRule(book, source).apply {
                    setCoroutineContext(coroutineContext)
                    setBaseUrl(chapter.url)
                    setChapter(chapter)
                    evalJS(jsStr, urlNoOption)
                }
            }.onError {
                AppLog.put("执行图片链接js键值出错\n${it.localizedMessage}", it, true)
            }
            return true
        }
        return false
    }

    override fun clickImg(click: String, src: String) {
        Coroutine.async(lifecycleScope,IO) {
            val source = ReadBook.bookSource ?: return@async
            val java = SourceLoginJsExtensions(this@ReadBookActivity, source, BookType.text)
            val book = ReadBook.book ?: return@async
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex) ?: throw Exception("no find chapter")
            runScriptWithContext {
                source.evalJS(click) {
                    put("java", java)
                    put("book", book)
                    put("chapter", chapter)
                    put("result", src)
                }
            }
        }.onError {
            AppLog.put("执行图片链接click键值出错\n${it.localizedMessage}", it, true)
        }
    }

    override fun onReviewClick(paragraphNum: Int, count: Int, chapterIndex: Int) {
        if (paragraphNum != -1 && paragraphNum <= 0) return
        if (count <= 0) {
            toastOnUi(R.string.review_empty)
            return
        }
        val source = ReadBook.bookSource ?: return
        fun openReviewDetail(controller: ReviewDetailController) {
            val now = SystemClock.uptimeMillis()
            if (reviewDetailController != null ||
                now - lastReviewDialogRequestAt < REVIEW_DIALOG_REQUEST_COOLDOWN_MS
            ) return
            lastReviewDialogRequestAt = now
            reviewDetailController?.close()
            reviewDetailController = controller
            controller.start()
        }
        if (source.isJsSource()) {
            val book = ReadBook.book ?: return
            openReviewDetail(
                ReviewDetailController(
                    activity = this,
                    paragraphNum = paragraphNum,
                    totalCount = count,
                    chapterIndex = chapterIndex,
                    paragraphData = ChapterProvider.getReviewKeyById(paragraphNum, chapterIndex),
                    bookUrl = book.bookUrl,
                    sourceKey = source.getKey(),
                    ruleHash = source.mainJs.hashCode(),
                )
            )
            return
        }
        val rule = source.ruleReview ?: run {
            toastOnUi(R.string.review_rule_missing)
            return
        }
        if (!rule.enabled) {
            toastOnUi(R.string.review_rule_missing)
            return
        }
        if (rule.reviewDetailUrl.isNullOrBlank()) {
            toastOnUi(R.string.review_detail_url_missing)
            return
        }
        if (rule.detailListRule.isNullOrBlank() || rule.detailContentRule.isNullOrBlank()) {
            toastOnUi(R.string.review_detail_rule_missing)
            return
        }
        val book = ReadBook.book ?: return
        openReviewDetail(
            ReviewDetailController(
                activity = this,
                paragraphNum = paragraphNum,
                totalCount = count,
                chapterIndex = chapterIndex,
                paragraphData = ChapterProvider.getReviewKeyById(paragraphNum, chapterIndex),
                bookUrl = book.bookUrl,
                sourceKey = source.getKey(),
                ruleHash = rule.hashCode(),
            )
        )
    }

    private fun loadReviewSummaryIfNeeded() {
        val source = ReadBook.bookSource ?: run {
            clearReviewSummaryProviders()
            return
        }
        val book = ReadBook.book ?: run {
            clearReviewSummaryProviders()
            return
        }
        val chapterIndex = ReadBook.durChapterIndex
        val textChapter = ReadBook.curTextChapter
        if (textChapter != null &&
            textChapter.chapter.index == chapterIndex &&
            !textChapter.hasBodyContent
        ) {
            clearReviewSummaryProviders()
            return
        }

        if (source.isJsSource()) {
            loadJsReviewSummaryIfNeeded(book, source, chapterIndex)
            return
        }
        val rule = source.ruleReview ?: run {
            clearReviewSummaryProviders()
            return
        }
        val summaryUrl = rule.configuredSummaryUrl()
        if (summaryUrl == null) {
            clearReviewSummaryProviders()
            return
        }

        val key = buildReviewSummaryKey(book, source, rule.hashCode(), chapterIndex)
        if (reviewSummaryAppliedKey == key || reviewSummaryLoadingKey == key) return
        synchronized(reviewSummaryCache) { reviewSummaryCache[key] }?.let { cached ->
            applyReviewSummary(key, chapterIndex, cached)
            prefetchAdjacentReviewSummary(book, source, rule, chapterIndex)
            return
        }

        reviewSummaryLoadingKey = key
        val requestToken = ++reviewSummaryRequestToken
        if (reviewSummaryAppliedKey != key) {
            ChapterProvider.clearReviewProviders()
        }
        Coroutine.async(lifecycleScope, IO) {
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, chapterIndex)
                ?: return@async null
            if (chapter.isVolume) return@async null
            val analyzeUrl = AnalyzeUrl(
                summaryUrl,
                baseUrl = chapter.url,
                source = source,
                ruleData = book,
                chapter = chapter,
                coroutineContext = coroutineContext
            )
            val body = analyzeUrl.getStrResponseAwait(useWebView = false).body
                ?: return@async null
            ReviewRuleParser.parseSummary(
                body,
                rule,
                source,
                book,
                chapter,
                analyzeUrl.url,
                coroutineContext
            )
        }.onSuccess(Main) { result ->
            releaseReviewSummaryLoadingKey(key)
            if (requestToken != reviewSummaryRequestToken) return@onSuccess
            val currentBook = ReadBook.book ?: return@onSuccess
            val currentSource = ReadBook.bookSource ?: return@onSuccess
            val currentRule = currentSource.ruleReview ?: return@onSuccess
            val currentKey = buildReviewSummaryKey(
                currentBook,
                currentSource,
                currentRule.hashCode(),
                ReadBook.durChapterIndex
            )
            if (currentKey != key) return@onSuccess
            if (result == null) {
                ChapterProvider.clearReviewProviders()
                return@onSuccess
            }
            synchronized(reviewSummaryCache) {
                reviewSummaryCache[key] = result
            }
            applyReviewSummary(key, chapterIndex, result)
            prefetchAdjacentReviewSummary(book, source, rule, chapterIndex)
        }.onError {
            releaseReviewSummaryLoadingKey(key)
            if (requestToken != reviewSummaryRequestToken) return@onError
            val currentBook = ReadBook.book ?: return@onError
            val currentSource = ReadBook.bookSource ?: return@onError
            val currentRule = currentSource.ruleReview ?: return@onError
            if (buildReviewSummaryKey(
                    currentBook,
                    currentSource,
                    currentRule.hashCode(),
                    ReadBook.durChapterIndex
                ) != key
            ) return@onError
            ChapterProvider.clearReviewProviders()
            AppLog.put("加载段评统计出错\n${it.localizedMessage}", it)
        }
    }

    private fun loadJsReviewSummaryIfNeeded(
        book: Book,
        source: BookSource,
        chapterIndex: Int,
    ) {
        val sourceHash = source.mainJs.hashCode()
        val key = buildReviewSummaryKey(book, source, sourceHash, chapterIndex)
        if (reviewSummaryAppliedKey == key || reviewSummaryLoadingKey == key) return
        synchronized(reviewSummaryCache) { reviewSummaryCache[key] }?.let { cached ->
            applyReviewSummary(key, chapterIndex, cached)
            return
        }

        reviewSummaryLoadingKey = key
        val requestToken = ++reviewSummaryRequestToken
        if (reviewSummaryAppliedKey != key) {
            ChapterProvider.clearReviewProviders()
        }
        Coroutine.async(lifecycleScope, IO) {
            val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, chapterIndex)
                ?: return@async null
            if (chapter.isVolume) return@async null
            JsSourceReview.getReviewSummaryAwait(source, book, chapter)
        }.onSuccess(Main) { result ->
            releaseReviewSummaryLoadingKey(key)
            if (requestToken != reviewSummaryRequestToken) return@onSuccess
            val currentBook = ReadBook.book ?: return@onSuccess
            val currentSource = ReadBook.bookSource ?: return@onSuccess
            if (!currentSource.isJsSource()) return@onSuccess
            val currentKey = buildReviewSummaryKey(
                currentBook,
                currentSource,
                currentSource.mainJs.hashCode(),
                ReadBook.durChapterIndex,
            )
            if (currentKey != key) return@onSuccess
            if (result == null) {
                reviewSummaryAppliedKey = key
                ChapterProvider.clearReviewProviders()
                return@onSuccess
            }
            synchronized(reviewSummaryCache) {
                reviewSummaryCache[key] = result
            }
            applyReviewSummary(key, chapterIndex, result)
        }.onError {
            releaseReviewSummaryLoadingKey(key)
            if (requestToken != reviewSummaryRequestToken) return@onError
            val currentBook = ReadBook.book ?: return@onError
            val currentSource = ReadBook.bookSource ?: return@onError
            if (!currentSource.isJsSource()) return@onError
            if (buildReviewSummaryKey(
                    currentBook,
                    currentSource,
                    currentSource.mainJs.hashCode(),
                    ReadBook.durChapterIndex,
                ) != key
            ) return@onError
            ChapterProvider.clearReviewProviders()
            AppLog.put("加载 JavaScript 段评统计出错\n${it.localizedMessage}", it)
        }
    }

    private fun clearReviewSummaryProviders() {
        reviewSummaryRequestToken++
        reviewSummaryAppliedKey = null
        reviewSummaryLoadingKey = null
        ChapterProvider.clearReviewProviders()
    }

    private fun applyReviewSummary(
        key: String,
        chapterIndex: Int,
        result: ReviewRuleParser.SummaryResult
    ) {
        ChapterProvider.setReviewProviders(
            countProvider = { targetChapterIndex, reviewId ->
                if (targetChapterIndex == chapterIndex) result.counts[reviewId] ?: 0 else 0
            },
            keyProvider = { targetChapterIndex, reviewId ->
                if (targetChapterIndex == chapterIndex) result.keys[reviewId] else null
            },
            chapterIndex = chapterIndex,
        )
        reviewSummaryAppliedKey = key
        readView.upContent(relativePosition = 0, resetPageOffset = false)
    }

    private fun prefetchAdjacentReviewSummary(
        book: Book,
        source: BaseSource,
        rule: ReviewRule,
        chapterIndex: Int
    ) {
        val maxIndex = if (ReadBook.simulatedChapterSize > 0) {
            ReadBook.simulatedChapterSize
        } else {
            ReadBook.chapterSize
        }
        if (maxIndex <= 0) return

        val requestToken = reviewSummaryRequestToken
        for (targetIndex in intArrayOf(chapterIndex - 1, chapterIndex + 1)) {
            if (targetIndex !in 0 until maxIndex) continue
            val loadedChapter = sequenceOf(
                ReadBook.prevTextChapter,
                ReadBook.curTextChapter,
                ReadBook.nextTextChapter
            ).filterNotNull().firstOrNull { it.chapter.index == targetIndex }
            if (loadedChapter == null || !loadedChapter.hasBodyContent) continue

            val key = buildReviewSummaryKey(book, source, rule.hashCode(), targetIndex)
            if (reviewSummaryLoadingKey == key) continue
            if (synchronized(reviewSummaryCache) { reviewSummaryCache.containsKey(key) }) continue
            val shouldPrefetch = synchronized(reviewSummaryPrefetchingKeys) {
                reviewSummaryPrefetchingKeys.add(key)
            }
            if (!shouldPrefetch) continue

            Coroutine.async(lifecycleScope, IO) {
                val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, targetIndex)
                    ?: return@async null
                if (chapter.isVolume) return@async null
                val summaryUrl = rule.reviewSummaryUrl?.takeIf { it.isNotBlank() }
                    ?: return@async null
                val analyzeUrl = AnalyzeUrl(
                    summaryUrl,
                    baseUrl = chapter.url,
                    source = source,
                    ruleData = book,
                    chapter = chapter,
                    coroutineContext = coroutineContext
                )
                val body = analyzeUrl.getStrResponseAwait(useWebView = false).body
                    ?: return@async null
                ReviewRuleParser.parseSummary(
                    body,
                    rule,
                    source,
                    book,
                    chapter,
                    analyzeUrl.url,
                    coroutineContext
                )
            }.onSuccess(Main) { result ->
                synchronized(reviewSummaryPrefetchingKeys) {
                    reviewSummaryPrefetchingKeys.remove(key)
                }
                if (requestToken != reviewSummaryRequestToken || result == null) return@onSuccess
                synchronized(reviewSummaryCache) {
                    reviewSummaryCache[key] = result
                }
            }.onError {
                synchronized(reviewSummaryPrefetchingKeys) {
                    reviewSummaryPrefetchingKeys.remove(key)
                }
            }
        }
    }

    private fun buildReviewSummaryKey(
        book: Book,
        source: BaseSource,
        reviewHash: Int,
        chapterIndex: Int
    ): String = "${source.getKey()}|${book.bookUrl}|$reviewHash#$chapterIndex"

    private fun releaseReviewSummaryLoadingKey(key: String) {
        if (reviewSummaryLoadingKey == key) {
            reviewSummaryLoadingKey = null
        }
    }


    /**
     * 朗读按钮
     */
    override fun onClickReadAloud() {
        if (paragraphModeActive) {
            playParagraph()
            return
        }
        autoPageStop()
        when {
            !BaseReadAloudService.isRun -> {
                ReadAloud.upReadAloudClass()
                val scrollPageAnim = ReadBook.pageAnim() == 3
                if (scrollPageAnim) {
                    val pos = readView.getReadAloudPos()
                    if (pos != null) {
                        val (index, line) = pos
                        if (ReadBook.durChapterIndex != index) {
                            ReadBook.openChapter(index, line.chapterPosition, false) {
                                ReadBook.readAloud(
                                    startPos = line.pagePosition,
                                    rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                                )
                            }
                        } else {
                            ReadBook.durChapterPos = line.chapterPosition
                            ReadBook.readAloud(
                                startPos = line.pagePosition,
                                rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                            )
                        }
                    } else {
                        ReadBook.readAloud(rewindToSentenceStart = AppConfig.readAloudStartAtSentence)
                    }
                } else {
                    ReadBook.readAloud(rewindToSentenceStart = AppConfig.readAloudStartAtSentence)
                }
            }

            BaseReadAloudService.pause -> {
                val scrollPageAnim = ReadBook.pageAnim() == 3
                if (scrollPageAnim && pageChanged) {
                    pageChanged = false
                    val pos = readView.getReadAloudPos()
                    if (pos != null) {
                        val (index, line) = pos
                        if (ReadBook.durChapterIndex != index) {
                            ReadBook.openChapter(index, line.chapterPosition, false) {
                                ReadBook.readAloud(
                                    startPos = line.pagePosition,
                                    rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                                )
                            }
                        } else {
                            ReadBook.durChapterPos = line.chapterPosition
                            ReadBook.readAloud(
                                startPos = line.pagePosition,
                                rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                            )
                        }
                    } else {
                        ReadBook.readAloud(rewindToSentenceStart = AppConfig.readAloudStartAtSentence)
                    }
                } else {
                    ReadAloud.resume(this)
                }
            }

            else -> ReadAloud.pause(this)
        }
    }

    override fun showHelp() {
        showHelp("readMenuHelp")
    }

    /**
     * 长按图片
     */
    @SuppressLint("RtlHardcoded")
    override fun onImageLongPress(x: Float, y: Float, src: String) {
        popupAction.setItems(
            listOf(
                SelectItem(getString(R.string.show), "show"),
                SelectItem(getString(R.string.refresh), "refresh"),
                SelectItem(getString(R.string.action_save), "save"),
                SelectItem(getString(R.string.menu), "menu"),
                SelectItem(getString(R.string.select_folder), "selectFolder")
            )
        )
        popupAction.onActionClick = {
            when (it) {
                "show" -> showDialogFragment(PhotoDialog(src, isBook = true))
                "refresh" -> viewModel.refreshImage(src)
                "save" -> {
                    val path = ACache.get().getAsString(AppConst.imagePathKey)
                    if (path.isNullOrEmpty()) {
                        selectImageDir.launch {
                            value = src
                        }
                    } else {
                        viewModel.saveImage(src, path.toUri())
                    }
                }

                "menu" -> showActionMenu()
                "selectFolder" -> selectImageDir.launch()
            }
            popupAction.dismiss()
        }
        popupAction.showAtLocation(
            readView, Gravity.BOTTOM or Gravity.LEFT, x.toInt(),
            readView.rootView.height - y.toInt()
        )
    }

    /**
     * colorSelectDialog
     */
    override fun onColorSelected(dialogId: Int, color: Int) = ReadBookConfig.durConfig.run {
        when (dialogId) {
            TEXT_COLOR -> {
                setCurTextColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6, 9, 11))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            TEXT_ACCENT_COLOR -> {
                setCurTextAccentColor(color)
                postEvent(EventBus.UP_CONFIG, arrayListOf(2, 6, 9, 11))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            BG_COLOR -> {
                setCurBg(0, "#${color.hexString}")
                postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                if (AppConfig.readBarStyleFollowPage) {
                    postEvent(EventBus.UPDATE_READ_ACTION_BAR, true)
                }
            }

            REVIEW_ICON_COLOR -> {
                ReadBookConfig.reviewIconColor = color
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 11))
            }

            UNDERLINE_COLOR -> {
                ReadBookConfig.underlineColor = color
                postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
            }

            HighlightStyleDialog.HL_FILL,
            HighlightStyleDialog.HL_TEXT,
            HighlightStyleDialog.HL_UNDERLINE,
            HighlightStyleDialog.HL_STRIKE,
            HighlightStyleDialog.HL_BOX,
            HighlightStyleDialog.HL_EMPHASIS,
            HighlightStyleDialog.HL_SHADOW -> {
                val style = HighlightStyleDialog.applyChannelColor(
                    currentHighlightStyle(),
                    dialogId,
                    color
                )
                onHighlightStyleChanged(style)
                refreshHighlightStyleDialog()
            }

            TIP_COLOR -> {
                ReadTipConfig.tipColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
            }

            TIP_DIVIDER_COLOR -> {
                ReadTipConfig.tipDividerColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(2))
            }

            TITLE_NUMBER_COLOR -> {
                ReadBookConfig.titleNumberColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
            }

            TITLE_COLOR -> {
                ReadBookConfig.titleColor = color
                postEvent(EventBus.TIP_COLOR, "")
                postEvent(EventBus.UP_CONFIG, arrayListOf(8, 5))
            }
        }
    }

    /**
     * colorSelectDialog
     */
    override fun onDialogDismissed(dialogId: Int) = Unit

    override fun onTocRegexDialogResult(tocRegex: String) {
        ReadBook.book?.let {
            it.tocUrl = tocRegex
            loadChapterList(it)
        }
    }

    private fun sureSyncProgress(progress: BookProgress) {
        alert(R.string.get_book_progress) {
            setMessage(R.string.current_progress_exceeds_cloud)
            okButton {
                ReadBook.setProgress(progress)
            }
            noButton()
        }
    }

    /* 进度条跳转到指定章节 */
    override fun skipToChapter(index: Int) {
        ReadBook.saveCurrentBookProgress() //退出章节跳转恢复此时进度
        viewModel.openChapter(index)
    }

    /* 全文搜索跳转 */
    override fun navigateToSearch(searchResult: SearchResult, index: Int) {
        viewModel.searchResultIndex = index
        skipToSearch(searchResult)
    }

    override fun onMenuShow() {
        chromeMenuVisible = true
        readView.autoPager.pause()
        updateReadAloudFloatBar(menuShowing = true)
    }

    override fun onMenuHide() {
        chromeMenuVisible = false
        if (!paragraphModeActive) readView.autoPager.resume()
        aloudControls.reveal()
        updateReadAloudFloatBar(menuHiding = true)
    }

    private fun updateReadAloudFloatBar(
        menuShowing: Boolean = false,
        menuHiding: Boolean = false,
    ) {
        val menuVisible = when {
            menuShowing -> true
            menuHiding -> bottomDialog > 0 || searchMenu.bottomMenuVisible
            else -> menuLayoutIsVisible
        }
        aloudControls.update(menuVisible)
    }

    override fun onLayoutPageCompleted(index: Int, page: TextPage) {
        upSeekBarThrottle.invoke()
        readView.onLayoutPageCompleted(index, page)
    }

    /* 全文搜索跳转 */
    private fun skipToSearch(searchResult: SearchResult) {
        val generation = ++searchJumpGeneration
        searchJumpJob?.cancel()
        if (searchResult.chapterIndex != ReadBook.durChapterIndex) {
            viewModel.openChapter(searchResult.chapterIndex) {
                if (generation == searchJumpGeneration) jumpToPosition(searchResult, generation)
            }
        } else {
            jumpToPosition(searchResult, generation)
        }
    }

    private fun jumpToPosition(searchResult: SearchResult, generation: Long) {
        val curTextChapter = ReadBook.curTextChapter ?: return
        searchJumpJob?.cancel()
        searchJumpJob = lifecycleScope.launch {
            searchMenu.updateSearchInfo()
            val searchResultPositions = try {
                withContext(Default) {
                    viewModel.searchResultPositions(curTextChapter, searchResult)
                }
            } catch (_: ContentSearchAnchorException) {
                toastOnUi(R.string.content_search_result_unavailable)
                return@launch
            }
            if (generation != searchJumpGeneration || ReadBook.curTextChapter !== curTextChapter) return@launch
            val (pageIndex, lineIndex, charIndex, addLine, charIndex2) = searchResultPositions
            ReadBook.skipToPage(pageIndex) {
                if (generation != searchJumpGeneration || ReadBook.curTextChapter !== curTextChapter) return@skipToPage
                if (searchResultPositions[5] <= 0) {
                    readView.cancelSelect(true)
                    return@skipToPage
                }
                isSelectingSearchResult = true
                readView.curPage.selectStartMoveIndex(0, lineIndex, charIndex)
                when (addLine) {
                    0 -> readView.curPage.selectEndMoveIndex(
                        0,
                        lineIndex,
                        charIndex + searchResultPositions[5] - 1
                    )

                    1 -> readView.curPage.selectEndMoveIndex(
                        0, lineIndex + 1, charIndex2
                    )
                    //consider change page, jump to scroll position
                    -1 -> readView.curPage.selectEndMoveIndex(1, 0, charIndex2)
                }
                readView.isTextSelected = true
                isSelectingSearchResult = false
            }
        }
    }

    private var inkMode = false

    /**
     * 手写批注：在书页上直接写，不跳转
     */
    private fun startHandAnnotation() {
        if (inkMode) {
            exitInkMode()
            return
        }
        if (ReadBook.book == null) return
        inkView.visibility = View.VISIBLE
        inkToolbar.visibility = View.VISIBLE
        inkView.inputEnabled = true
        readView.translationY = 4f * resources.displayMetrics.density
        inkMode = true
        bindInkToolbar()
        loadInk()
        toastOnUi("手写批注已开启，再点菜单退出")
    }

    /**
     * 重建原 ink_toolbar 工具条：四色墨点 + 线宽滑杆 + 橡皮 / 撤销 / 完成。
     * 懒持有首次装配时创建，子项字段回填给 [bindInkToolbar] 接事件；外观参数对照旧 XML 逐项复原。
     */
    private fun buildInkToolbar(): LinearLayout {
        fun inkDot(color: Int, marginEndDp: Int): View = View(this).apply {
            background = resources.getDrawable(R.drawable.ink_dot, theme).mutate()
            backgroundTintList = ColorStateList.valueOf(color)
            layoutParams = LinearLayout.LayoutParams(18.dpToPx(), 18.dpToPx()).apply {
                marginEnd = marginEndDp.dpToPx()
            }
        }
        inkDotRed = inkDot(InkView.INK_RED, 8)
        inkDotBlue = inkDot(InkView.INK_BLUE, 8)
        inkDotYellow = inkDot(InkView.INK_YELLOW, 8)
        inkDotGray = inkDot(InkView.INK_GRAY, 12)

        inkWidthPreview = View(this).apply {
            setBackgroundColor(ComponentPalette.INK_PREVIEW_TRACK.toInt())
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 3.dpToPx(), Gravity.TOP or Gravity.CENTER_HORIZONTAL
            )
        }
        inkWidthLine = View(this).apply {
            // 保持旧壳原值 0x5C4F3A（alpha=0 的透明线）：调色板无等值透明槽，换色会改变观感，故不 token 化。
            setBackgroundColor(0x5C4F3A)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 1.dpToPx(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            )
        }
        val widthBox = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(104.dpToPx(), 30.dpToPx()).apply {
                marginEnd = 8.dpToPx()
            }
            addView(inkWidthPreview)
            addView(inkWidthLine)
        }

        fun toolButton(text: String): TextView = TextView(this).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = INK_TOOL_BUTTON_TEXT_SIZE_SP
            setTextColor(resources.getColor(R.color.ink_text_primary, theme))
            setPadding(10.dpToPx(), 6.dpToPx(), 10.dpToPx(), 6.dpToPx())
        }
        inkBtnEraser = toolButton("橡")
        inkBtnUndo = toolButton("撤")
        inkBtnDone = toolButton("✓")

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = resources.getDrawable(R.drawable.bg_ink_bar, theme)
            setPadding(10.dpToPx(), 6.dpToPx(), 6.dpToPx(), 6.dpToPx())
            visibility = View.GONE
            addView(inkDotRed)
            addView(inkDotBlue)
            addView(inkDotYellow)
            addView(inkDotGray)
            addView(widthBox)
            addView(inkBtnEraser)
            addView(inkBtnUndo)
            addView(inkBtnDone)
        }
    }

    private fun bindInkToolbar() = run {
        // 四色圆点内联，不弹 ColorPicker
        listOf(
            inkDotRed to InkView.INK_RED,
            inkDotBlue to InkView.INK_BLUE,
            inkDotYellow to InkView.INK_YELLOW,
            inkDotGray to InkView.INK_GRAY
        ).forEach { (dot, color) ->
            dot.setOnClickListener {
                inkView.eraser = false
                inkView.brushColor = color
            }
        }

        inkBtnEraser.setOnClickListener {
            inkView.eraser = !inkView.eraser
        }
        inkBtnUndo.setOnClickListener { inkView.undo() }
        inkBtnDone.setOnClickListener { exitInkMode() }

        // 线宽不是 SeekBar：一根淡墨横线，手指在线上滑，线上方预览同宽笔画段
        val density = resources.displayMetrics.density
        inkWidthLine.setOnTouchListener { v, e ->
            val wpx = v.width.toFloat().coerceAtLeast(1f)
            val ratio = (e.x / wpx).coerceIn(0f, 1f)
            val dp = INK_BRUSH_MIN_DP + INK_BRUSH_RANGE_DP * ratio
            val px = dp * density
            inkView.brushWidth = px
            val lp = inkWidthPreview.layoutParams
            lp.height = px.toInt().coerceAtLeast(1)
            inkWidthPreview.layoutParams = lp
            true
        }
    }

    private fun exitInkMode() {
        if (!inkMode) return
        inkMode = false
        inkView.inputEnabled = false
        saveInk()
        flashGold()
        inkView.visibility = View.GONE
        inkToolbar.visibility = View.GONE
        readView.translationY = 0f
    }

    /** 完成退出那一瞬：最外圈闪一圈弱金光，表示已写进本地 */
    private fun flashGold() {
        val box = window.decorView as? ViewGroup ?: return
        val glow = View(this)
        glow.setBackgroundColor(ComponentPalette.BRAND_GOLD.toInt())
        glow.alpha = 0f
        box.addView(glow, android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT
        ))
        glow.animate().alpha(GLOW_PEAK_ALPHA).setDuration(GLOW_FADE_IN_DURATION_MS).withEndAction {
            glow.animate().alpha(0f).setDuration(GLOW_FADE_OUT_DURATION_MS).withEndAction {
                box.removeView(glow)
            }
        }
    }

    private fun inkKey(): String {
        val book = ReadBook.book ?: return "unknown"
        return "${book.bookUrl.hashCode()}_${ReadBook.durChapterIndex}_${ReadBook.durPageIndex}"
    }

    private var inkLoadedKey: String? = null

    private fun loadInk() {
        val key = inkKey()
        inkLoadedKey = key
        val dir = File(filesDir, "ink").apply { mkdirs() }
        val f = File(dir, "$key.json")
        inkView.fromJson(if (f.exists()) f.readText() else null)
    }

    private fun saveInk() {
        val key = inkLoadedKey ?: return
        val dir = File(filesDir, "ink").apply { mkdirs() }
        val f = File(dir, "$key.json")
        if (inkView.hasInk()) {
            f.writeText(inkView.toJson())
        } else if (f.exists()) {
            f.delete()
        }
    }

    override fun addBookmark() {
        val book = ReadBook.book
        val page = ReadBook.curTextChapter?.getPage(ReadBook.durPageIndex)
        if (book != null && page != null) {
            val bookmark = book.createBookMark().apply {
                chapterIndex = ReadBook.durChapterIndex
                chapterPos = ReadBook.durChapterPos
                chapterName = page.title
                bookText = page.text.trim()
            }
            showDialogFragment(BookmarkDialog(bookmark))
        }
    }

    override fun toggleBookmark() {
        if (bookmarkTogglePending) return
        val book = ReadBook.book ?: return
        if (paragraphModeActive) paragraphReadView.reportTopItem()
        val page = if (paragraphModeActive) {
            ReadBook.curTextChapter?.getPageByReadPos(ReadBook.durChapterPos) ?: return
        } else readView.curPage.textPage
        if (page.lines.isEmpty()) {
            toastOnUi(R.string.create_bookmark_error)
            return
        }
        val pageStart = page.chapterPosition
        val pageEnd = pageStart + page.charSize
        bookmarkTogglePending = true
        lifecycleScope.launch {
            var awaitingConfirmation = false
            try {
                val confirmDelete = bookmarkToggleMutex.withLock {
                    val pageBookmarks = withContext(IO) {
                        appDb.bookmarkDao.getByBook(book.name, book.author).filter {
                            it.chapterIndex == page.chapterIndex && it.chapterPos in pageStart..<pageEnd
                        }
                    }
                    when {
                        pageBookmarks.size > 1 -> pageBookmarks
                        pageBookmarks.isNotEmpty() -> {
                            deleteBookmarks(pageBookmarks)
                            null
                        }

                        else -> {
                            val bookmark = book.createBookMark().apply {
                                chapterIndex = page.chapterIndex
                                chapterPos = pageStart
                                chapterName = page.title
                                bookText = page.text.trim()
                            }
                            withContext(IO) {
                                appDb.bookmarkDao.insert(bookmark)
                            }
                            toastOnUi(R.string.bookmark_added)
                            null
                        }
                    }
                }
                confirmDelete?.let { pageBookmarks ->
                    var deleteConfirmed = false
                    alert(titleResource = R.string.bookmark) {
                        setMessage(getString(R.string.delete_page_bookmarks, pageBookmarks.size))
                        okButton {
                            deleteConfirmed = true
                            lifecycleScope.launch {
                                try {
                                    bookmarkToggleMutex.withLock {
                                        deleteBookmarks(pageBookmarks)
                                    }
                                } finally {
                                    bookmarkTogglePending = false
                                }
                            }
                        }
                        noButton()
                        onDismiss {
                            if (!deleteConfirmed) {
                                bookmarkTogglePending = false
                            }
                        }
                    }
                    awaitingConfirmation = true
                }
            } finally {
                if (!awaitingConfirmation) {
                    bookmarkTogglePending = false
                }
            }
        }
    }

    private suspend fun deleteBookmarks(pageBookmarks: List<Bookmark>) {
        withContext(IO) {
            appDb.bookmarkDao.delete(*pageBookmarks.toTypedArray())
        }
        toastOnUi(R.string.bookmark_removed)
    }

    private fun observeBookmarks() {
        val book = ReadBook.book ?: return
        val bookKey = book.name to book.author
        if (bookmarkBookKey == bookKey) return
        bookmarkJob?.cancel()
        bookmarkBookKey = bookKey
        bookmarks = emptyList()
        bookmarkJob = lifecycleScope.launch {
            appDb.bookmarkDao.flowByBook(book.name, book.author).collect {
                bookmarks = it
                upBookmarkIndicator()
            }
        }
    }

    private fun resetBookmarkObserver() {
        bookmarkJob?.cancel()
        bookmarkJob = null
        bookmarkBookKey = null
        bookmarks = emptyList()
        readView.curPage.showBookmarkIndicator(false)
    }

    fun upBookmarkIndicator() {
        val pageView = readView.curPage
        val textPage = pageView.textPage
        val hasBookmark = textPage.lines.isNotEmpty() && bookmarks.any {
            it.chapterIndex == textPage.chapterIndex && textPage.containPos(it.chapterPos)
        }
        val showIndicator = AppConfig.pullToToggleBookmark &&
                !readView.isScroll && hasBookmark
        pageView.showBookmarkIndicator(showIndicator)
    }

    override fun changeReplaceRuleState() {
        ReadBook.book?.let {
            it.setUseReplaceRule(!it.getUseReplaceRule())
            ReadBook.saveRead()
            menu?.findItem(R.id.menu_enable_replace)?.isChecked = it.getUseReplaceRule()
            viewModel.replaceRuleChanged()
        }
    }

    override fun setReplacePreview(enabled: Boolean) {
        val generation = ++replacePreviewGeneration
        replacePreviewJob?.cancel()
        replacePreviewJob = null
        if (!enabled) return
        val sourcePosition = readView.getReadPosition()
            ?.takeIf { it.first == ReadBook.durChapterIndex }
            ?.second?.chapterPosition
            ?: ReadBook.durChapterPos
        replacePreviewJob = lifecycleScope.launch {
            val preview = try {
                ReadBook.buildReplacePreview(sourcePosition)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.put("生成替换净化预览失败\n${e.localizedMessage}", e)
                null
            } ?: return@launch
            if (generation != replacePreviewGeneration ||
                !readView.showReplacePreview(preview)
            ) {
                preview.previewChapter.cancelLayout()
            }
        }
    }

    private fun startBackupJob() {
        backupJob?.cancel()
        backupJob = lifecycleScope.launch(IO) {
            delay(300000)
            ReadBook.book?.let {
                AppWebDav.uploadBookProgress(it)
                ensureActive()
                it.update()
                Backup.autoBack(this@ReadBookActivity)
            }
        }
    }

    override fun sureNewProgress(progress: BookProgress) {
        syncDialog?.dismiss()
        syncDialog = alert(R.string.get_book_progress) {
            setMessage(R.string.cloud_progress_exceeds_current)
            okButton {
                ReadAloud.detachReadAloudFollow()
                ReadBook.setProgress(progress)
            }
            noButton()
        }
    }

    override fun finish() {
        val book = ReadBook.book ?: return super.finish()
        if (ReadBook.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    ReadBook.book?.removeType(BookType.notShelf)
                    ReadBook.book?.save()
                    SourceCallBack.callBackBook(SourceCallBack.ADD_BOOK_SHELF, ReadBook.bookSource, ReadBook.book)
                    ReadBook.inBookshelf = true
                    setResult(RESULT_OK)
                }
                noButton {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf { super.finish() }
                }
            }
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, ReadBook.bookSource, ReadBook.book, ReadBook.curTextChapter?.chapter)
    }

    override fun onDestroy() {
        if (inkMode) saveInk()
        if (ReadBook.paragraphReaderVisibleSession == paragraphReaderSession) {
            ReadBook.paragraphReaderVisibleSession = 0L
        }
        super.onDestroy()
        reviewDetailController?.close()
        reviewDetailController = null
        // 销毁时清掉评论摘要缓存与预取键集合，避免实例字段在窗口/ Provider 残留引用。
        resetReviewSummaryState()
        aloudControls.dispose()
        ttsReaderHost.release()
        ttsBoundChapter = null
        ttsSpokenSegment = null
        tts?.clearTts()
        textActionMenu.dismiss()
        popupAction.dismiss()
        readerOverflowPopup?.dismiss()
        highlightPopup?.dismiss()
        readView.onDestroy()
        val wasCurrentReader = ReadBook.unregister(this)
        handler.removeCallbacksAndMessages(null) // 清理Handler消息
        if (wasCurrentReader && !ReadBook.inBookshelf && !isChangingConfigurations) {
            viewModel.removeFromBookshelf(null)
        }
        if (!BuildConfig.DEBUG) {
            Backup.autoBack(this)
        }
    }

    override fun observeLiveBus() = run {
        observeEvent<String>(EventBus.TIME_CHANGED) { readView.upTime() }
        observeEvent<Int>(EventBus.BATTERY_CHANGED) { readView.upBattery(it) }
        observeEvent<Boolean>(EventBus.MEDIA_BUTTON) {
            if (it) {
                onClickReadAloud()
            } else {
                ReadBook.readAloud(!BaseReadAloudService.pause)
            }
        }
        observeEvent<ArrayList<Int>>(EventBus.UP_CONFIG) { values ->
            if (5 in values && isInitFinish) {
                if (paragraphModeActive) {
                    paragraphReadView.reportTopItem()
                    ReadBook.preserveCurrentPositionForRefresh()
                }
                readView.updateScrollReadPosition(preserveText = true)
            }
            values.forEach { value ->
                when (value) {
                    0 -> upSystemUiVisibility()
                    1 -> readView.upBg()
                    2 -> {
                        readView.upStyle()
                        upBookmarkIndicator()
                    }
                    3 -> readView.upBgAlpha()
                    4 -> readView.upPageSlopSquare()
                    5 -> if (isInitFinish) {
                        ReadBook.loadContent(
                            resetPageOffset = ReadBook.isScroll,
                            readPositionVersion = readView.getReadPositionVersion(),
                        )
                    }
                    6 -> readView.upContent(resetPageOffset = false)
                    8 -> ChapterProvider.upStyle()
                    9 -> readView.invalidateTextPage()
                    10 -> ChapterProvider.upLayout()
                    11 -> readView.submitRenderTask()
                    12 -> readView.upPageTouchClick()
                    13 -> upPageAnim()
                }
            }
            if (paragraphModeActive) {
                paragraphReadView.upStyle()
                renderParagraphContent()
            }
            updateReadAloudFloatBar()
        }
        observeEvent<Int>(EventBus.ALOUD_STATE) {
            if (paragraphModeActive) {
                paragraphReadView.updateControls()
                when (it) {
                    Status.PAUSE -> if (BaseReadAloudService.isRun &&
                        pausedParagraphViewport == null && paragraphReaderSession != 0L) {
                        pausedParagraphViewport = paragraphReadView.captureViewport()
                        pausedSpokenLocation = currentSpokenLocation()
                    }
                    Status.PLAY -> if (lastParagraphAloudState == Status.PAUSE) {
                        if (ReadAloud.followReadAloudPosition) {
                            pausedParagraphViewport?.let(paragraphReadView::restoreViewport)
                        }
                        clearPausedParagraphViewport()
                    }
                    Status.STOP -> clearPausedParagraphViewport()
                }
                lastParagraphAloudState = it
                updateParagraphReadAloudHighlight()
                updateReadAloudFloatBar()
                return@observeEvent
            }
            if (it == Status.STOP || it == Status.PAUSE) {
                ReadBook.curTextChapter?.let { textChapter ->
                    val page = textChapter.getPageByReadPos(ReadBook.durChapterPos)
                    if (page != null) {
                        page.removePageAloudSpan()
                        readView.upContent(resetPageOffset = false)
                    }
                }
            }
            updateReadAloudFloatBar()
        }
        observeEvent<Boolean>(EventBus.READ_ALOUD_FOLLOW) {
            updateReadAloudFloatBar()
        }
        observeEventSticky<Int>(EventBus.TTS_PROGRESS) { chapterStart ->
            lastReadAloudChapterStart = chapterStart
            lastReadAloudChapterIndex = ReadAloud.readAloudChapterIndex
            if (paragraphModeActive) {
                updateParagraphReadAloudHighlight()
                return@observeEventSticky
            }
            if (!ReadAloud.followReadAloudPosition) {
                scheduleAloudFollowCheck()
                return@observeEventSticky
            }
            lifecycleScope.launch(Main.immediate) {
                if (BaseReadAloudService.shouldApplySpeechProgressToVisibleReader(
                        isSpeechPlaying = BaseReadAloudService.isPlay()
                    )
                ) {
                    ReadBook.curTextChapter?.let { textChapter ->
                        ReadBook.durChapterPos = chapterStart
                        val pageIndex = ReadBook.durPageIndex
                        val aloudSpanStart = chapterStart - textChapter.getReadLength(pageIndex)
                        val page = textChapter.getPage(pageIndex)
                        page?.upPageAloudSpan(aloudSpanStart)
                        if (readView.isTouching && readView.curPage.textPage === page) {
                            // Same-page speech ranges must not cancel the user's pending swipe.
                            readView.curPage.invalidateContentView()
                            readView.submitRenderTask()
                        } else {
                            upContent()
                        }
                    }
                }
            }
        }
        observeEvent<ParagraphTtsStart>(EventBus.PARAGRAPH_TTS_START) { event ->
            if (paragraphModeActive) updateParagraphReadAloudHighlight()
            if (paragraphModeActive && BaseReadAloudService.isPlay() &&
                ReadAloud.followReadAloudPosition && ReadBook.book?.bookUrl == event.bookUrl &&
                ReadBook.durChapterIndex == event.chapterIndex &&
                BaseReadAloudService.currentParagraphProgress()?.anchor?.itemId == event.itemId) {
                renderParagraphContent()
                paragraphReadView.followSpeech(event.itemId)
            }
        }
        observeEvent<ParagraphTtsStopped>(EventBus.PARAGRAPH_TTS_STOP) { event ->
            if (paragraphModeActive && !BaseReadAloudService.isRun &&
                event.readerSession != 0L && event.readerSession == paragraphReaderSession &&
                ReadBook.book?.bookUrl == event.bookUrl) {
                paragraphReadView.reportTopItem()
                ReadBook.saveRead(true)
            }
        }
        observeEvent<Boolean>(PreferKey.keepLight) {
            upScreenTimeOut()
        }
        observeEvent<Boolean>(PreferKey.textSelectAble) {
            readView.curPage.upSelectAble(it)
        }
        observeEvent<String>(PreferKey.showBrightnessView) {
            readMenu.upBrightnessState()
        }
        observeEvent<List<SearchResult>>(EventBus.SEARCH_RESULT) {
            viewModel.searchResultList = it
        }
        observeEvent<Boolean>(EventBus.UPDATE_READ_ACTION_BAR) {
            readMenu.reset()
        }
        observeEvent<Boolean>(EventBus.UP_SEEK_BAR) {
            readMenu.upSeekBar()
        }
        observeEvent<Boolean>(EventBus.REFRESH_BOOK_CONTENT) { //书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                refreshDurChapter()
            }
        }
        observeEvent<Boolean>(EventBus.REFRESH_BOOK_TOC) { //书源js函数触发刷新
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                ReadBook.book?.let {
                    loadChapterList(it)
                }
            }
        }
    }

    private fun upScreenTimeOut() {
        val keepLightPrefer = getPrefString(PreferKey.keepLight)?.toInt() ?: 0
        screenTimeOut = keepLightPrefer * 1000L
        screenOffTimerStart()
    }

    /**
     * 重置黑屏时间
     */
    override fun screenOffTimerStart() {
        handler.post {
            if (screenTimeOut < 0) {
                keepScreenOn(true)
                return@post
            }
            val t = screenTimeOut - sysScreenOffTime
            if (t > 0) {
                keepScreenOn(true)
                handler.removeCallbacks(screenOffRunnable)
                handler.postDelayed(screenOffRunnable, screenTimeOut)
            } else {
                keepScreenOn(false)
            }
        }
    }

    companion object {
        private const val REVIEW_DIALOG_REQUEST_COOLDOWN_MS = 1500L
        const val RESULT_DELETED = 100
        private const val ACTION_READER_ITEM_PREFIX = "readerItem:"
        private const val ACTION_READER_MORE = "readerMore"
        private const val ACTION_READER_CONFIG = "readerConfig"
        private const val ACTION_TTS_PANEL = "ttsPanel"
        private const val ACTION_HIGHLIGHT_STYLE = "highlightStyle"
        private const val ACTION_HIGHLIGHT_NOTE = "highlightNote"
        private const val ACTION_HIGHLIGHT_CREATE_RULE = "highlightCreateRule"
        private const val ACTION_HIGHLIGHT_COPY = "highlightCopy"
        private const val ACTION_HIGHLIGHT_DELETE = "highlightDelete"
        private const val ACTION_HIGHLIGHT_RULE_EDIT = "highlightRuleEdit"
        private const val ACTION_HIGHLIGHT_RULE_MANAGE = "highlightRuleManage"
        private const val ACTION_HIGHLIGHT_RULE_DISABLE = "highlightRuleDisable"
        private const val STATE_EDITING_HIGHLIGHT = "editingHighlight"

        // 墨笔工具条：按钮字号（sp）与滑杆线宽公式（基准 dp + 量程 dp × 比例），与旧壳直写数值逐字等价。
        private const val INK_TOOL_BUTTON_TEXT_SIZE_SP = 13f
        private const val INK_BRUSH_MIN_DP = 1.5f
        private const val INK_BRUSH_RANGE_DP = 6.5f

        // 退出墨笔辉光：淡入/淡出时长（ms）与峰值透明度；与旧壳动画数值逐字等价。
        private const val GLOW_FADE_IN_DURATION_MS = 90L
        private const val GLOW_FADE_OUT_DURATION_MS = 120L
        private const val GLOW_PEAK_ALPHA = 0.16f
    }

}

internal fun visibleHighlightStyle(style: HighlightStyle?): HighlightStyle {
    return style?.takeUnless { it.isEmpty } ?: HighlightStyles.presets.first()
}

/**
 * 文字选择光标的位置换算
 * 光标视图在选区外侧和下方留有内边距以扩大触摸范围, 图标尖端仍对齐选区边界
 */
internal object SelectCursorGeometry {

    /** 开始光标图标的右上角对齐选区起点 */
    fun startCursorX(anchorX: Float, viewWidth: Int, paddingRight: Int): Float =
        anchorX - viewWidth + paddingRight

    /** 结束光标图标的左上角对齐选区终点 */
    fun endCursorX(anchorX: Float, paddingLeft: Int): Float = anchorX - paddingLeft

    fun cursorY(anchorY: Float, paddingTop: Int): Float = anchorY - paddingTop

    /**
     * 按下点到图标中心的偏移, 拖动时加上该偏移,
     * 按在图标外的触摸范围内也等同于按住图标中心, 选区不会跳动
     */
    fun touchOffset(touch: Float, leadingPadding: Int, iconSize: Int): Float =
        leadingPadding + iconSize / 2f - touch
}
