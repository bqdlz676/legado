package io.legado.app.ui.book.read

import android.annotation.SuppressLint
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.provider.Settings
import android.util.AttributeSet
import android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
import android.widget.FrameLayout
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.getSourceType
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadBook
import io.legado.app.model.SourceCallBack
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.ink.InkBottomBar
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui.book.read.ink.InkMoreMenuSheet
import io.legado.app.ui.book.read.ink.InkReaderMenuBridge
import io.legado.app.ui.book.read.ink.InkTokens
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.widget.popupActionMenu
import io.legado.app.utils.activity
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.openUrl
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.startActivity
import io.legado.app.utils.visible

/**
 * 阅读菜单底栏动作行只读快照（测试接缝）。
 *
 * 字段取自 [ReadMenu] 现有私有镜像，不新增可见性开关、不改点击链；仅供 androidTest 状态断言。
 */
data class ReadMenuActionRowUiState(
    val memoVisible: Boolean,
    val prevEnabled: Boolean,
    val nextEnabled: Boolean,
    val autoPageActive: Boolean,
    val nightThemeActive: Boolean,
)

@Composable
fun ReadMenuActionRow(
    state: ReadMenuActionRowUiState,
    onPrevChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onSearch: () -> Unit,
    onAutoPage: () -> Unit,
    onReplaceRule: () -> Unit,
    onNightTheme: () -> Unit,
    onShowMemo: () -> Unit,
    onShowStyle: () -> Unit,
    onShowSetting: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        InkIconButton(
            onClick = onPrevChapter,
            enabled = state.prevEnabled,
        ) {
            ActionLabel(
                context.getString(R.string.previous_chapter),
                chapterNavColor(state.prevEnabled),
            )
        }
        InkIconButton(
            onClick = onNextChapter,
            enabled = state.nextEnabled,
        ) {
            ActionLabel(
                context.getString(R.string.next_chapter),
                chapterNavColor(state.nextEnabled),
            )
        }
        InkIconButton(onClick = onSearch) {
            ActionLabel(context.getString(R.string.search))
        }
        InkIconButton(onClick = onAutoPage) {
            ActionLabel(
                if (state.autoPageActive) {
                    context.getString(R.string.auto_next_page_stop)
                } else {
                    context.getString(R.string.auto_next_page)
                }
            )
        }
        InkIconButton(onClick = onReplaceRule) {
            ActionLabel(context.getString(R.string.menu_replace_rule))
        }
        InkIconButton(onClick = onNightTheme) {
            ActionLabel(
                if (state.nightThemeActive) {
                    context.getString(R.string.day)
                } else {
                    context.getString(R.string.night)
                }
            )
        }
        // 旧 View 版门控原样搬入：`showBookMemo` 偏好为真才显示备忘条目（否则 GONE），
        // 偏好关闭时该节点不进入组合树，等价旧 GONE。
        if (state.memoVisible) {
            InkIconButton(
                onClick = onShowMemo,
                // 测试定位物：旧备忘录条目 id ll_memo，仅承载测试匹配，不改视觉/行为。
                modifier = Modifier.testTag("ll_memo"),
            ) {
                ActionLabel(context.getString(R.string.book_memo))
            }
        }
        InkIconButton(
            onClick = onShowStyle,
            // 测试定位物：旧字体条目 id ll_font，仅承载测试匹配，不改视觉/行为。
            modifier = Modifier.testTag("ll_font"),
        ) {
            ActionLabel(context.getString(R.string.text_font))
        }
        InkIconButton(
            onClick = onShowSetting,
            // 测试定位物：旧设置条目 id ll_setting，仅承载测试匹配，不改视觉/行为。
            modifier = Modifier.testTag("ll_setting"),
        ) {
            ActionLabel(context.getString(R.string.setting))
        }
    }
}

/**
 * 阅读界面菜单（旧 View 壳保留，内部承载已切到 ink Compose 承接件）。
 *
 * 对外口径逐字冻结：构造 [ReadMenu] (context, attrs)、[canShowMenu]、[runMenuIn] /
 * [runMenuOut]、[upBookView]、[upSeekBar]、[setSeekPage]、[setAutoPage]、[reset]、
 * [refreshMenuColorFilter]、[upBrightnessState]、[setScreenBrightness] 与 [CallBack]
 * 接口签名不变；宿主阅读屏按现有签名调用，本件只换内部视图承载。
 *
 * 承接落点：底栏条目 → [InkBottomBar]；「更多」轻菜单在场位 → [InkReaderMenuBridge]；
 * 更多菜单半屏条目 → [InkMoreMenuSheet]。旧壳的章节名 / 来源动作 / 亮度滑杆 / 备忘录等
 * 保留条目在本件 Compose 组合内以令牌体系重绘，回调仍走既有 [CallBack]，不删选项、
 * 不改默认值、不把回调改为空实现。
 */
class ReadMenu @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    /** 菜单是否可再次呼出（旧壳同名公开位，宿主手势读写）。 */
    var canShowMenu: Boolean = false

    /** 亮度滑杆取值上限：旧 seek_brightness max 255，取值范围照旧版不动。 */
    private val BRIGHTNESS_MAX = 255

    private val callBack: CallBack get() = activity as CallBack

    // ── Compose 可观察镜像：真值仍在 ReadBook / ReadBookConfig / AppConfig，这里只做组合回灌 ──
    private var menuVisible by mutableStateOf(false)
    private var bookTitle by mutableStateOf("")
    private var chapterTitle by mutableStateOf("")
    private var chapterUrlText by mutableStateOf<String?>(null)
    // 旧壳 showReadTitleChapterNameOnly 的 Compose 镜像：开启时顶栏只铺章节名，章节 URL 动作收起。
    private var chapterNameOnly by mutableStateOf(AppConfig.showReadTitleChapterNameOnly)
    private var sourceLabel by mutableStateOf(context.getString(R.string.book_source))
    private var sourceVisible by mutableStateOf(true)
    private var customButtonVisible by mutableStateOf(false)
    private var memoVisible by mutableStateOf(false)
    private var seekMax by mutableStateOf(0)
    private var seekProgress by mutableStateOf(0)
    private var prevEnabled by mutableStateOf(false)
    private var nextEnabled by mutableStateOf(false)
    private var autoPageActive by mutableStateOf(false)
    private var nightThemeActive by mutableStateOf(AppConfig.isNightTheme)
    private var brightnessProgress by mutableStateOf(AppConfig.readBrightness)
    private var brightnessAuto by mutableStateOf(brightnessAuto())
    // 旧壳 ll_brightness 贴边方位（AppConfig.brightnessVwPos）的 Compose 镜像：true 贴右侧，false 贴左侧。
    private var brightnessVwPos by mutableStateOf(AppConfig.brightnessVwPos)
    private var ttsLabel by mutableStateOf(context.getString(R.string.auto_next_page))

    private var confirmSkipToChapter: Boolean = false
    private var isMenuOutAnimating = false
    private var onMenuOutEnd: (() -> Unit)? = null

    /** 系统亮度监听：阳光满亮边缘兜底（旧壳同口径保留）。 */
    private var contentObserver: ContentObserver? = null

    private val showBrightnessView
        get() = context.getPrefBoolean(PreferKey.showBrightnessView, true)

    init {
        // 逐段兜底：任一视觉初始化出错也不能让阅读页起不来（旧壳同口径）。
        runCatching { attachCompose() }
        runCatching { upBrightnessState() }
    }

    private fun attachCompose() {
        val composeView = ComposeView(context).apply {
            setContent { MenuContent() }
        }
        addView(
            composeView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT),
        )
    }

    /** 旧壳 reset：重读配置镜像；旧视图配色随旧 XML 一并移除，组合层取 ink 令牌色板。 */
    fun reset() {
        nightThemeActive = AppConfig.isNightTheme
        brightnessAuto = brightnessAuto()
        brightnessProgress = AppConfig.readBrightness
        brightnessVwPos = AppConfig.brightnessVwPos
        chapterNameOnly = AppConfig.showReadTitleChapterNameOnly
        upBookView()
        upSeekBar()
    }

    /** 旧壳配色刷新钩子：沉浸式配色在 Compose 令牌体系下由色板直出，保留方法位供宿主调用。 */
    fun refreshMenuColorFilter() = Unit

    fun upBrightnessState() {
        brightnessAuto = brightnessAuto()
        setScreenBrightness(AppConfig.readBrightness.toFloat())
    }

    /**
     * 设置屏幕亮度（旧壳口径保留：自动亮度 / 阳光满亮 ContentObserver 兜底不变）。
     */
    fun setScreenBrightness(value: Float) {
        activity?.run {
            fun setBrightness(value: Float) {
                val params = window.attributes
                params.screenBrightness = value
                window.attributes = params
            }
            val autoBrightness = BRIGHTNESS_OVERRIDE_NONE
            if (brightnessAuto() || value == autoBrightness) {
                setBrightness(autoBrightness)
                return
            }
            val brightness = if (value < 1f) 0.004f else value / 255f
            var isSunMax = false
            if (brightness == 1f) {
                val sysBrightness = getCurrentBrightness(context)
                if (sysBrightness == 255) {
                    isSunMax = true
                }
            }
            if (isSunMax) {
                contentObserver = object : ContentObserver(buildMainHandler()) {
                    override fun onChange(selfChange: Boolean, uri: Uri?) {
                        super.onChange(selfChange, uri)
                        if (contentObserver == null) return
                        if (uri == Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)) {
                            val sysBrightness = getCurrentBrightness(context)
                            if (sysBrightness < 200) {
                                setBrightness(brightness)
                                contentObserver?.let {
                                    context.contentResolver.unregisterContentObserver(it)
                                }
                                contentObserver = null
                            } else if (sysBrightness < 255) {
                                setBrightness(brightness)
                            } else {
                                setBrightness(autoBrightness)
                            }
                        }
                    }
                }
                val brightnessUri = Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS)
                context.contentResolver.registerContentObserver(
                    brightnessUri,
                    false,
                    contentObserver!!
                )
                setBrightness(autoBrightness)
            } else {
                setBrightness(brightness)
            }
        }
    }

    private fun getCurrentBrightness(context: Context): Int {
        return try {
            Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS
            )
        } catch (_: Settings.SettingNotFoundException) {
            -1
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        contentObserver?.let {
            context.contentResolver.unregisterContentObserver(it)
            contentObserver = null
        }
    }

    fun runMenuIn(anim: Boolean = !AppConfig.isEInkMode) {
        // 门控判据与旧 View 版逐字一致：偏好 `showBookMemo` 默认 false；每次呼出菜单（含备忘弹窗关闭后再回菜单）重新求值。
        memoVisible = context.getPrefBoolean(PreferKey.showBookMemo, false)
        callBack.onMenuShow()
        menuVisible = true
        visible(true)
        // 旧壳动画起始回调口径保留：来源名 / 自定义按钮 / 亮度条可见态 / 系统 UI 回调。
        menuEnterSideEffect()
        if (!LocalConfig.readMenuHelpVersionIsLast) {
            callBack.showHelp()
        }
    }

    fun runMenuOut(anim: Boolean = !AppConfig.isEInkMode, onMenuOutEnd: (() -> Unit)? = null) {
        if (isMenuOutAnimating) {
            return
        }
        callBack.onMenuHide()
        this.onMenuOutEnd = onMenuOutEnd
        if (menuVisible) {
            isMenuOutAnimating = true
            menuVisible = false
            canShowMenu = false
            isMenuOutAnimating = false
            onMenuOutEnd?.invoke()
            callBack.upSystemUiVisibility()
        }
    }

    private fun menuEnterSideEffect() {
        sourceLabel = ReadBook.bookSource?.bookSourceName ?: context.getString(R.string.book_source)
        sourceVisible = !ReadBook.isLocalBook
        chapterNameOnly = AppConfig.showReadTitleChapterNameOnly
        ReadBook.bookSource?.let {
            if (it.customButton) {
                customButtonVisible = true
            }
        }
        callBack.upSystemUiVisibility()
    }

    fun upBookView() {
        bookTitle = ReadBook.book?.name.orEmpty()
        ReadBook.curTextChapter?.let {
            chapterTitle = it.title
            chapterUrlText = if (ReadBook.isLocalBook) {
                null
            } else {
                it.chapter.getAbsoluteURL()
            }
            prevEnabled = ReadBook.durChapterIndex != 0
            nextEnabled = ReadBook.durChapterIndex != ReadBook.simulatedChapterSize - 1
        } ?: run {
            chapterTitle = ""
            chapterUrlText = null
        }
    }

    fun upSeekBar() {
        when (AppConfig.progressBarBehavior) {
            "page" -> {
                ReadBook.curTextChapter?.let {
                    seekMax = it.pageSize.minus(1)
                    seekProgress = ReadBook.durPageIndex
                }
            }

            "chapter" -> {
                seekMax = ReadBook.simulatedChapterSize - 1
                seekProgress = ReadBook.durChapterIndex
            }
        }
    }

    fun setSeekPage(seek: Int) {
        seekProgress = seek
    }

    fun setAutoPage(autoPage: Boolean) {
        autoPageActive = autoPage
        ttsLabel = if (autoPage) {
            context.getString(R.string.auto_next_page_stop)
        } else {
            context.getString(R.string.auto_next_page)
        }
    }

    // ── 旧壳条目派发（回调口径不变；Compose 组合内按钮回调到这些私有处理器） ──

    private fun brightnessAuto(): Boolean {
        return context.getPrefBoolean("brightnessAuto", true) || !showBrightnessView
    }

    private fun onSeekFraction(fraction: Float) {
        when (AppConfig.progressBarBehavior) {
            "page" -> {
                val max = seekMax.coerceAtLeast(0)
                val target = (fraction * max).toInt().coerceIn(0, max)
                seekProgress = target
                ReadBook.skipToPage(target)
            }

            "chapter" -> {
                val max = seekMax.coerceAtLeast(0)
                val target = (fraction * max).toInt().coerceIn(0, max)
                seekProgress = target
                if (confirmSkipToChapter) {
                    callBack.skipToChapter(target)
                } else {
                    context.alert("章节跳转确认", "确定要跳转章节吗？") {
                        yesButton {
                            confirmSkipToChapter = true
                            callBack.skipToChapter(target)
                        }
                        noButton { upSeekBar() }
                        onCancelled { upSeekBar() }
                    }
                }
            }
        }
    }

    private fun onClickChapterUrl() {
        if (ReadBook.isLocalBook) return
        val url = chapterUrlText ?: return
        if (AppConfig.readUrlInBrowser) {
            context.openUrl(url.substringBefore(",{"))
        } else {
            Coroutine.async {
                context.startActivity<WebViewActivity> {
                    putExtra("title", chapterTitle)
                    putExtra("url", url)
                    val bookSource = ReadBook.bookSource
                    putExtra("sourceOrigin", bookSource?.bookSourceUrl)
                    putExtra("sourceName", bookSource?.bookSourceName)
                    putExtra("sourceType", bookSource?.getSourceType())
                }
            }
        }
    }

    @SuppressLint("RtlHardcoded")
    private fun onLongClickChapterUrl(): Boolean {
        if (ReadBook.isLocalBook) return true
        context.alert(R.string.open_fun) {
            setMessage(R.string.use_browser_open)
            okButton { AppConfig.readUrlInBrowser = true }
            noButton { AppConfig.readUrlInBrowser = false }
        }
        return true
    }

    private fun onClickCustomButton() {
        val book = ReadBook.book ?: return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        activity?.let { activity ->
            SourceCallBack.callBackBtn(
                activity,
                SourceCallBack.CLICK_CUSTOM_BUTTON,
                ReadBook.bookSource,
                book,
                chapter,
                BookType.text
            )
        }
    }

    private fun onLongClickCustomButton(): Boolean {
        val book = ReadBook.book ?: return true
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        activity?.let { activity ->
            SourceCallBack.callBackBtn(
                activity,
                SourceCallBack.LONG_CLICK_CUSTOM_BUTTON,
                ReadBook.bookSource,
                book,
                chapter,
                BookType.text
            )
        }
        return true
    }

    private fun onClickSourceAction() {
        val hasLogin = ReadBook.bookSource?.hasLogin() == true
        val canPay = hasLogin
                && ReadBook.curTextChapter?.isVip == true
                && ReadBook.curTextChapter?.isPay != true
        popupActionMenu(context) {
            item(context.getString(R.string.login), "login", hasLogin)
            item(context.getString(R.string.chapter_pay), "chapterPay", canPay)
            item(context.getString(R.string.edit_book_source), "editSource")
            item(context.getString(R.string.disable_book_source), "disableSource")
        }.show(this@ReadMenu) { action ->
            when (action) {
                "login" -> callBack.showLogin()
                "chapterPay" -> callBack.payAction()
                "editSource" -> callBack.openSourceEditActivity()
                "disableSource" -> callBack.disableSource()
            }
        }
    }

    private fun onClickNightTheme() {
        AppConfig.isNightTheme = !AppConfig.isNightTheme
        ThemeConfig.applyDayNight(context)
        nightThemeActive = AppConfig.isNightTheme
    }

    private fun onClickBrightnessAuto() {
        context.putPrefBoolean("brightnessAuto", !brightnessAuto())
        upBrightnessState()
    }

    /** 旧壳 vwBrightnessPosAdjust：切换亮度条贴左 / 贴右并持久化（AppConfig.brightnessVwPos）。 */
    private fun onToggleBrightnessPos() {
        AppConfig.brightnessVwPos = !AppConfig.brightnessVwPos
        brightnessVwPos = AppConfig.brightnessVwPos
    }

    private fun onBrightnessProgressChanged(progress: Int) {
        brightnessProgress = progress
        setScreenBrightness(progress.toFloat())
    }

    private fun onBrightnessStopTracking(progress: Int) {
        AppConfig.readBrightness = progress
    }

    // ── Compose 组合 ──

    @Composable
    private fun MenuContent() {
        Box(Modifier.fillMaxWidth()) {
            // 顶栏：书名 / 章节名 / 章节链接 / 来源动作 / 自定义按钮（旧顶栏条目全量保留）。
            Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                TopBarRow()
            }

            // 旧壳 ll_brightness 竖向亮度条：偏好 showBrightnessView 关闭时不进入组合树（等价旧 GONE）；
            // 贴边方位随 AppConfig.brightnessVwPos（旧 vw_brightness_pos_adjust 切换左 / 右）。
            if (showBrightnessView) {
                BrightnessPanel(
                    modifier = Modifier.align(
                        if (brightnessVwPos) Alignment.CenterEnd else Alignment.CenterStart,
                    ),
                )
            }

            // 旧底栏遗留动作簇（上一章 / 下一章 / 搜索 / 自动翻页 / 替换 / 夜间 / 备忘录 / 字体 / 设置），
            // 条目与默认值全量保留，回调仍走既有 CallBack；ink 令牌体系重绘。
            LegacyActionRow(Modifier.align(Alignment.BottomCenter).fillMaxWidth())

            // 承接件：ink 底栏（目录 / 进度金线朱砂点 / 朗读 / 更多）。
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
                InkBottomBar(
                    visible = menuVisible,
                    progress = if (seekMax <= 0) 0f else seekProgress.toFloat() / seekMax,
                    onCatalog = { runMenuOut { callBack.openChapterList() } },
                    onTts = {
                        runMenuOut {
                            if (BaseReadAloudService.isRun) {
                                callBack.showReadAloudDialog()
                            } else {
                                callBack.onClickReadAloud()
                            }
                        }
                    },
                    // 旧壳 llReadAloud.onLongClick：长按直达朗读面板（runMenuOut 后 showReadAloudDialog）。
                    onTtsLongClick = {
                        runMenuOut {
                            callBack.showReadAloudDialog()
                        }
                    },
                    onMenu = { InkReaderMenuBridge.openMoreMenu() },
                    onSeek = { onSeekFraction(it) },
                    ttsLabel = ttsLabel,
                )
            }

            // 承接件：「更多」轻菜单半屏；条目跳转回调仍收口到既有 CallBack。
            InkMoreMenuSheet(
                visible = InkReaderMenuBridge.moreMenuVisible,
                onDismiss = { InkReaderMenuBridge.closeMoreMenu() },
                onOpenContentEdit = {
                    InkReaderMenuBridge.closeMoreMenu()
                    callBack.openReplaceRule()
                },
                onOpenStyle = {
                    InkReaderMenuBridge.closeMoreMenu()
                    callBack.showReadStyle()
                },
                onOpenTypography = {
                    InkReaderMenuBridge.closeMoreMenu()
                    callBack.showMoreSetting()
                },
                onOpenHeaderFooter = {
                    InkReaderMenuBridge.closeMoreMenu()
                    callBack.showBookMemo()
                },
            )
        }
    }

    /** 测试接缝：底栏动作行当前只读快照，仅供 androidTest 状态断言。 */
    fun currentActionRowState(): ReadMenuActionRowUiState = ReadMenuActionRowUiState(
        memoVisible = memoVisible,
        prevEnabled = prevEnabled,
        nextEnabled = nextEnabled,
        autoPageActive = autoPageActive,
        nightThemeActive = nightThemeActive,
    )

    @Composable
    private fun LegacyActionRow(modifier: Modifier = Modifier) {
        ReadMenuActionRow(
            state = currentActionRowState(),
            onPrevChapter = { ReadBook.moveToPrevChapter(upContent = true, toLast = false) },
            onNextChapter = { ReadBook.moveToNextChapter(true) },
            onSearch = { runMenuOut { callBack.openSearchActivity(null) } },
            onAutoPage = { runMenuOut { callBack.autoPage() } },
            onReplaceRule = { callBack.openReplaceRule() },
            onNightTheme = ::onClickNightTheme,
            onShowMemo = { runMenuOut { callBack.showBookMemo() } },
            onShowStyle = { runMenuOut { callBack.showReadStyle() } },
            onShowSetting = { runMenuOut { callBack.showMoreSetting() } },
            modifier = modifier,
        )
    }

    /**
     * 旧壳 ll_brightness 竖向亮度条承接件：顶部自动亮度开关、中部竖向滑杆、底部贴边方位切换。
     * 取值口径照旧版：进度 0..255（旧 seek_brightness max 255）；拖动即改屏亮，松手写回偏好。
     * 底色取旧 @color/transparent30（黑 30%）；滑杆金饰取仓内 brandGold 令牌，不点新配色。
     */
    @Composable
    private fun BrightnessPanel(modifier: Modifier = Modifier) {
        // 自动亮度开启时滑杆禁用（旧 upBrightnessState：seekBrightness.isEnabled = !brightnessAuto()）。
        val sliderEnabled = !brightnessAuto
        Column(
            modifier = modifier
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .background(Color.Black.copy(alpha = 0.30f), RoundedCornerShape(8.dp)),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            InkIconButton(onClick = { onClickBrightnessAuto() }) {
                Image(
                    painter = painterResource(R.drawable.ic_brightness_auto),
                    contentDescription = context.getString(R.string.brightness_auto),
                    modifier = Modifier.size(24.dp),
                    // 旧 upBrightnessState：自动态图标着 accentColor，手动态着 buttonDisabledColor。
                    colorFilter = ColorFilter.tint(
                        if (brightnessAuto) InkTokens.brandGold else InkTokens.textTertiary,
                    ),
                )
            }
            BrightnessSlider(
                progress = brightnessProgress,
                enabled = sliderEnabled,
                onProgress = { onBrightnessProgressChanged(it) },
                onStop = { onBrightnessStopTracking(it) },
            )
            InkIconButton(onClick = { onToggleBrightnessPos() }) {
                Image(
                    painter = painterResource(R.drawable.ic_swap_horiz),
                    contentDescription = context.getString(R.string.adjust_pos),
                    modifier = Modifier.size(24.dp),
                    colorFilter = ColorFilter.tint(InkTokens.textSecondary),
                )
            }
        }
    }

    /**
     * 竖向自绘亮度滑杆（旧 AppCompatSeekBar rotation -90 的 Compose 承接；仓内无 material Slider，
     * 轨道 / 圆点按既有 ProgressTrack 笔法自绘）。顶部为满亮 255、底部为 0，映射同旧旋转方向。
     */
    @Composable
    private fun BrightnessSlider(
        progress: Int,
        enabled: Boolean,
        onProgress: (Int) -> Unit,
        onStop: (Int) -> Unit,
    ) {
        var trackHeightPx by remember { mutableStateOf(1f) }
        val fraction = progress.coerceIn(0, BRIGHTNESS_MAX) / BRIGHTNESS_MAX.toFloat()
        val dotRadius = 5.dp

        Box(
            modifier = Modifier
                .width(24.dp)
                .height(120.dp)
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1).toFloat() }
                // 点按轨道直跳：单独 pointerInput，避免与拖拽识别在同一作用域互相抢占。
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures { offset ->
                        val target = progressFromY(offset.y, trackHeightPx)
                        onProgress(target)
                        onStop(target)
                    }
                }
                // 竖向拖拽：按 change.position 绝对坐标映射，不按增量累加，避免拖程漂移。
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    var pending = progress
                    detectDragGestures(
                        onDragStart = { start ->
                            pending = progressFromY(start.y, trackHeightPx)
                            onProgress(pending)
                        },
                        onDrag = { change, _ ->
                            pending = progressFromY(change.position.y, trackHeightPx)
                            onProgress(pending)
                        },
                        onDragEnd = { onStop(pending) },
                        onDragCancel = { onStop(pending) },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val lineW = 2.dp.toPx()
                // 蚕丝金线轨道（金饰半透），与底栏进度轨道同笔法。
                drawLine(
                    color = InkTokens.brandGold.copy(alpha = 0.5f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, size.height),
                    strokeWidth = lineW,
                )
                // 已亮段自顶向下（旧旋转 -90：左端映射到顶端，左端为低值 → 顶端为高值）。
                val filledH = size.height * fraction
                drawLine(
                    color = InkTokens.brandGold,
                    start = Offset(cx, 0f),
                    end = Offset(cx, filledH),
                    strokeWidth = lineW,
                )
                val thumbY = (size.height * (1f - fraction))
                    .coerceIn(dotRadius.toPx(), size.height - dotRadius.toPx())
                drawCircle(
                    color = InkTokens.textAccent,
                    radius = dotRadius.toPx(),
                    center = Offset(cx, thumbY),
                )
            }
        }
    }

    /** 纵向坐标 → 0..255 亮度进度：顶端满亮、底端归零（旧 seekbar rotation -90 方向）。 */
    private fun progressFromY(y: Float, heightPx: Float): Int {
        val fraction = (1f - y / heightPx).coerceIn(0f, 1f)
        return (fraction * BRIGHTNESS_MAX).roundToInt()
    }

    @Composable
    private fun TopBarRow() {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InkIconButton(onClick = { callBack.openBookInfoActivity() }) {
                BasicText(
                    text = bookTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = InkTokens.textPrimary,
                    ),
                )
            }
            InkIconButton(onClick = { onClickChapterUrl() }) {
                BasicText(
                    text = chapterTitle,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 13.sp,
                        color = InkTokens.textSecondary,
                    ),
                )
            }
            // 章节名-only 开关开启时收起章节 URL 动作；章节名按钮与书源动作保留（旧壳 tvChapterUrl.alpha 口径的 Compose 承接）。
            if (!chapterNameOnly) {
                chapterUrlText?.let { url ->
                    InkIconButton(onClick = { onClickChapterUrl() }) {
                        BasicText(
                            text = url,
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 11.sp,
                                color = InkTokens.textTertiary,
                            ),
                        )
                    }
                }
            }
            if (sourceVisible) {
                InkIconButton(onClick = { onClickSourceAction() }) {
                    BasicText(
                        text = sourceLabel,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            color = InkTokens.brandGold,
                        ),
                    )
                }
            }
            if (customButtonVisible) {
                InkIconButton(onClick = { onClickCustomButton() }) {
                    BasicText(
                        text = context.getString(R.string.book_source),
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            fontSize = 12.sp,
                            color = InkTokens.textAccent,
                        ),
                    )
                }
            }
        }
    }

    interface CallBack {
        fun autoPage()
        fun openReplaceRule()
        fun openChapterList()
        fun openSearchActivity(searchWord: String?)
        fun openSourceEditActivity()
        fun openBookInfoActivity()
        fun showReadStyle()
        fun showMoreSetting()
        fun showBookMemo()
        fun showReadAloudDialog()
        fun upSystemUiVisibility()
        fun onClickReadAloud()
        fun showHelp()
        fun showLogin()
        fun payAction()
        fun disableSource()
        fun skipToChapter(index: Int)
        fun onMenuShow()
        fun onMenuHide()
    }
}

/**
 * 章导航标签色：旧壳 Selector.colorBuild() 默认 textColor / 禁用 textColor@40% 透明度的 Compose 承接。
 * 统一在此一处求值，上一章 / 下一章两个按钮共用同一降级口径，不在两处各写一份透明度。
 * 文件级私有：公开 [ReadMenuActionRow] 接缝与类内旧行共用同一降级口径。
 */
@Composable
private fun chapterNavColor(enabled: Boolean): Color =
    if (enabled) InkTokens.textSecondary else InkTokens.textSecondary.copy(alpha = 0.4f)

@Composable
private fun ActionLabel(text: String, color: Color = InkTokens.textSecondary) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            fontSize = 12.sp,
            color = color,
        ),
    )
}
