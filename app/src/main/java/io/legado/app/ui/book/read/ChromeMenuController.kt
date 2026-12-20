package io.legado.app.ui.book.read

import io.legado.app.R
import io.legado.app.constant.BookType
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.getSourceType
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadBook
import io.legado.app.model.SourceCallBack
import io.legado.app.ui.book.read.ink.ReaderChromeLoadState
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.widget.popupActionMenu
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.openUrl
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.startActivity

/**
 * 阅读页壳菜单 / 亮度子系统控制器：菜单收起、章节链接、书源动作、自定义按钮与亮度条
 * 交互收口在此。纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；壳菜单视图、
 * 镜像状态件与既有 CallBack 经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class ChromeMenuController(private val activity: ReadBookActivity) {

    /** 收起 Compose 壳菜单：同步镜像位并走既有菜单离场路径，保持系统 UI / 朗读浮条口径一致。 */
    internal fun closeReaderMenu() {
        activity.chromeMenuVisible = false
        activity.exposedReadMenu.runMenuOut()
    }

    /** 底工具条进度拖动：页口径直跳页，章口径走既有章节跳转回调。 */
    internal fun seekFraction(fraction: Float) {
        when (AppConfig.progressBarBehavior) {
            "page" -> {
                val max = (ReadBook.curTextChapter?.pageSize?.minus(1))?.coerceAtLeast(0) ?: 0
                val target = (fraction * max).toInt().coerceIn(0, max)
                ReadBook.skipToPage(target)
            }

            else -> {
                val max = (ReadBook.simulatedChapterSize - 1).coerceAtLeast(0)
                val target = (fraction * max).toInt().coerceIn(0, max)
                activity.skipToChapter(target)
            }
        }
    }

    /** 夜间 / 白天切换：口径同旧壳 onClickNightTheme，翻转偏好后应用日夜主题并回写镜像。 */
    internal fun toggleNightTheme() {
        AppConfig.isNightTheme = !AppConfig.isNightTheme
        ThemeConfig.applyDayNight(activity)
        activity.chromeNightActive = AppConfig.isNightTheme
    }

    /** 自动亮度判定：旧壳 brightnessAuto()——偏好自动亮度或关闭亮度条时视为自动。 */
    internal fun chromeBrightnessAuto(): Boolean {
        return activity.getPrefBoolean("brightnessAuto", true) || !activity.chromeShowBrightnessView
    }

    /** 刷新旧菜单遗留条目壳镜像：章导航 / 链接 / 书源 / 自定义 / 亮度口径照旧壳求值。 */
    internal fun refreshChromeMenuState() {
        val chapter = ReadBook.curTextChapter
        activity.chromePrevEnabled = ReadBook.durChapterIndex != 0
        activity.chromeNextEnabled = ReadBook.durChapterIndex != ReadBook.simulatedChapterSize - 1
        activity.chromeChapterUrl = chapter?.let { if (ReadBook.isLocalBook) null else it.chapter.getAbsoluteURL() }
        activity.chromeSourceLabel = ReadBook.bookSource?.bookSourceName ?: activity.getString(R.string.book_source)
        activity.chromeSourceVisible = !ReadBook.isLocalBook
        activity.chromeCustomVisible = ReadBook.bookSource?.customButton == true
        activity.chromeMemoVisible = activity.getPrefBoolean(PreferKey.showBookMemo, false)
        activity.chromeBrightnessProgress = AppConfig.readBrightness
        activity.chromeBrightnessAuto = chromeBrightnessAuto()
        activity.chromeBrightnessVwPosRight = AppConfig.brightnessVwPos
        activity.chromeShowBrightnessView = activity.getPrefBoolean(PreferKey.showBrightnessView, true)
    }

    /** 章节链接动作：浏览器开 / 站内 WebView 承接，口径照旧壳 onClickChapterUrl。 */
    internal fun openChapterUrl() {
        if (ReadBook.isLocalBook) return
        val url = activity.chromeChapterUrl ?: return
        if (AppConfig.readUrlInBrowser) {
            activity.openUrl(url.substringBefore(",{"))
        } else {
            Coroutine.async {
                activity.startActivity<WebViewActivity> {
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
    internal fun toggleUrlInBrowser() {
        if (ReadBook.isLocalBook) return
        activity.alert(R.string.open_fun) {
            setMessage(R.string.use_browser_open)
            okButton { AppConfig.readUrlInBrowser = true }
            noButton { AppConfig.readUrlInBrowser = false }
        }
    }

    /** 书源动作轻菜单：登录 / 本章付费 / 编辑书源 / 禁用书源，回调收口既有 CallBack。 */
    internal fun openSourceActionMenu() {
        val hasLogin = ReadBook.bookSource?.hasLogin() == true
        val canPay = hasLogin && ReadBook.curTextChapter?.isVip == true && ReadBook.curTextChapter?.isPay != true
        popupActionMenu(activity) {
            item(activity.getString(R.string.login), "login", hasLogin)
            item(activity.getString(R.string.chapter_pay), "chapterPay", canPay)
            item(activity.getString(R.string.edit_book_source), "editSource")
            item(activity.getString(R.string.disable_book_source), "disableSource")
        }.show(activity.exposedReadMenu) { action ->
            when (action) {
                "login" -> activity.showLogin()
                "chapterPay" -> activity.payAction()
                "editSource" -> activity.openSourceEditActivity()
                "disableSource" -> activity.disableSource()
            }
        }
    }

    /** 自定义按钮动作：点按 / 长按走 SourceCallBack.callBackBtn，口径照旧壳。 */
    internal fun triggerCustomButton(longClick: Boolean) {
        val book = ReadBook.book ?: return
        val chapter = appDb.bookChapterDao.getChapter(book.bookUrl, ReadBook.durChapterIndex)
        val event = if (longClick) SourceCallBack.LONG_CLICK_CUSTOM_BUTTON
        else SourceCallBack.CLICK_CUSTOM_BUTTON
        SourceCallBack.callBackBtn(
            activity,
            event,
            ReadBook.bookSource,
            book,
            chapter,
            BookType.text
        )
    }

    /** 自动亮度开关：翻转偏好后回刷亮度态，口径照旧壳 onClickBrightnessAuto。 */
    internal fun toggleBrightnessAuto() {
        activity.putPrefBoolean("brightnessAuto", !activity.chromeBrightnessAuto)
        refreshChromeMenuState()
        activity.exposedReadMenu.upBrightnessState()
    }

    /** 亮度条贴边方位：切换左 / 右并落盘，口径照旧壳 onToggleBrightnessPos。 */
    internal fun toggleBrightnessPos() {
        AppConfig.brightnessVwPos = !AppConfig.brightnessVwPos
        activity.chromeBrightnessVwPosRight = AppConfig.brightnessVwPos
    }

    /** 亮度拖动中：回写进度镜像并改屏亮，口径照旧壳 onBrightnessProgressChanged。 */
    internal fun onBrightnessProgress(progress: Int) {
        activity.chromeBrightnessProgress = progress
        activity.exposedReadMenu.setScreenBrightness(progress.toFloat())
    }

    /** 亮度松手：进度落盘偏好，口径照旧壳 onBrightnessStopTracking。 */
    internal fun onBrightnessStop(progress: Int) {
        AppConfig.readBrightness = progress
    }

    /** 顶栏进度文案：页口径显示页序，章口径显示章序；章未就绪回落空串。 */
    internal fun chromeProgressText(): String {
        val chapter = ReadBook.curTextChapter ?: return ""
        return when (AppConfig.progressBarBehavior) {
            "page" -> "${ReadBook.durPageIndex + 1}/${chapter.pageSize.coerceAtLeast(1)}"
            else -> "${ReadBook.durChapterIndex + 1}/${ReadBook.simulatedChapterSize.coerceAtLeast(1)}"
        }
    }

    /** 三态归类：失败优先于加载，空章单列；真值回读 ReadBook，不另存第二份章 / 页状态。 */
    internal fun chromeLoadState(): ReaderChromeLoadState {
        if (ReadBook.msg != null) return ReaderChromeLoadState.FAILED
        val chapter = ReadBook.curTextChapter ?: return ReaderChromeLoadState.LOADING
        if (!chapter.isCompleted) return ReaderChromeLoadState.LOADING
        if (chapter.getContent().isNullOrBlank()) return ReaderChromeLoadState.EMPTY
        return ReaderChromeLoadState.READY
    }
}
