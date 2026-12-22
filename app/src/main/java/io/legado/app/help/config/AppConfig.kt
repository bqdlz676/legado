package io.legado.app.help.config

import android.content.Context.MODE_PRIVATE
import android.content.SharedPreferences
import android.os.Build
import io.legado.app.BuildConfig
import io.legado.app.constant.AppConst
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.help.audio.bgm.BgmSwitch
import io.legado.app.help.book.ResourceThemeGeneration
import io.legado.app.utils.GSON
import io.legado.app.utils.canvasrecorder.CanvasRecorderFactory
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.getPrefLong
import io.legado.app.utils.getPrefString
import io.legado.app.utils.isNightMode
import io.legado.app.utils.parseIpsFromString
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.putPrefLong
import io.legado.app.utils.putPrefString
import io.legado.app.utils.removePref
import io.legado.app.utils.sysConfiguration
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import java.net.InetAddress

@Suppress("MemberVisibilityCanBePrivate", "ConstPropertyName")
object AppConfig : SharedPreferences.OnSharedPreferenceChangeListener {
    val paragraphReadMode get() = appCtx.getPrefBoolean(PreferKey.paragraphReadMode, false)
    val paragraphReadControls get() = appCtx.getPrefBoolean(PreferKey.paragraphReadControls, true)
    val paragraphReadProgress get() = appCtx.getPrefBoolean(PreferKey.paragraphReadProgress, true)

    /** 界面皮肤 id：空串表示未选过，交由 SkinRegistry 回落默认；只存字符串，避免配置层依赖 ui2。 */
    var uiSkinId: String
        get() = appCtx.getPrefString(PreferKey.uiSkinId) ?: ""
        set(value) = appCtx.putPrefString(PreferKey.uiSkinId, value)
    private const val JS_SOURCE_API_PREFS = "js_source_api_credentials"
    private const val JS_SOURCE_API_TOKEN = "token"

    val isCronet: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.cronet)
    var showSourceCheckStatus: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showSourceCheckStatus, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.showSourceCheckStatus, value)
    var showSourceBookshelfCount: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showSourceBookshelfCount, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.showSourceBookshelfCount, value)
    var blockSourceNavigation: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.blockSourceNavigation, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.blockSourceNavigation, value)
    // 以下字段由 eager 初始器改为按需懒读：对象首次触碰不再批量读 SP，首读命中默认值语义不变；
    // 并发首读只初始化一次，set() 同步刷新缓存并回写 SP。委托收口见文件底部 [LazyPref]。
    private val _useAntiAlias = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.antiAlias, false) },
        write = { appCtx.putPrefBoolean(PreferKey.antiAlias, it) },
    )
    var useAntiAlias: Boolean
        get() = _useAntiAlias.get()
        set(value) = _useAntiAlias.set(value)

    private val _userAgent = LazyPref(
        read = { getPrefUserAgent() },
        write = { appCtx.putPrefString(PreferKey.userAgent, it) },
    )
    var userAgent: String
        get() = _userAgent.get()
        set(value) = _userAgent.set(value)

    private val _customHosts = LazyPref(
        read = { appCtx.getPrefString(PreferKey.customHosts) },
        write = { appCtx.putPrefString(PreferKey.customHosts, it) },
    )
    var customHosts: String?
        get() = _customHosts.get()
        set(value) = _customHosts.set(value)

    // 手动检查更新的清单地址：留空表示未配置更新源，检查入口直接提示，不发网络请求。
    // 直读直写 SP，不走 LazyPref 委托——AppConfigLazyDefaultsContractTest 钉死基线委托计数 26。
    var updateCheckUrl: String
        get() = appCtx.getPrefString(PreferKey.updateCheckUrl) ?: ""
        set(value) = appCtx.putPrefString(PreferKey.updateCheckUrl, value)

    private val _editTheme = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.editTheme, 0) },
        write = { appCtx.putPrefInt(PreferKey.editTheme, it) },
    )
    var editTheme: Int
        get() = _editTheme.get()
        set(value) = _editTheme.set(value)

    private val _editThemeDark = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.editThemeDark, 0) },
        write = { appCtx.putPrefInt(PreferKey.editThemeDark, it) },
    )
    var editThemeDark: Int
        get() = _editThemeDark.get()
        set(value) = _editThemeDark.set(value)

    private val _editTemeAuto = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.editTemeAuto, false) },
        write = { appCtx.putPrefBoolean(PreferKey.editTemeAuto, it) },
    )
    var editTemeAuto: Boolean
        get() = _editTemeAuto.get()
        set(value) = _editTemeAuto.set(value)

    // 由 themeMode 派生，无独立持久化键；保持只读派生，不再写内存缓存。
    val isEInkMode: Boolean
        get() = appCtx.getPrefString(PreferKey.themeMode) == "3"

    private val _clickActionTL = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionTL, 2) },
        write = { appCtx.putPrefInt(PreferKey.clickActionTL, it) },
    )
    var clickActionTL: Int
        get() = _clickActionTL.get()
        set(value) = _clickActionTL.set(value)

    private val _clickActionTC = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionTC, 2) },
        write = { appCtx.putPrefInt(PreferKey.clickActionTC, it) },
    )
    var clickActionTC: Int
        get() = _clickActionTC.get()
        set(value) = _clickActionTC.set(value)

    private val _clickActionTR = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionTR, 1) },
        write = { appCtx.putPrefInt(PreferKey.clickActionTR, it) },
    )
    var clickActionTR: Int
        get() = _clickActionTR.get()
        set(value) = _clickActionTR.set(value)

    private val _clickActionML = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionML, 2) },
        write = { appCtx.putPrefInt(PreferKey.clickActionML, it) },
    )
    var clickActionML: Int
        get() = _clickActionML.get()
        set(value) = _clickActionML.set(value)

    private val _clickActionMC = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionMC, 0) },
        write = { appCtx.putPrefInt(PreferKey.clickActionMC, it) },
    )
    var clickActionMC: Int
        get() = _clickActionMC.get()
        set(value) = _clickActionMC.set(value)

    private val _clickActionMR = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionMR, 1) },
        write = { appCtx.putPrefInt(PreferKey.clickActionMR, it) },
    )
    var clickActionMR: Int
        get() = _clickActionMR.get()
        set(value) = _clickActionMR.set(value)

    private val _clickActionBL = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionBL, 2) },
        write = { appCtx.putPrefInt(PreferKey.clickActionBL, it) },
    )
    var clickActionBL: Int
        get() = _clickActionBL.get()
        set(value) = _clickActionBL.set(value)

    private val _clickActionBC = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionBC, 1) },
        write = { appCtx.putPrefInt(PreferKey.clickActionBC, it) },
    )
    var clickActionBC: Int
        get() = _clickActionBC.get()
        set(value) = _clickActionBC.set(value)

    private val _clickActionBR = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.clickActionBR, 1) },
        write = { appCtx.putPrefInt(PreferKey.clickActionBR, it) },
    )
    var clickActionBR: Int
        get() = _clickActionBR.get()
        set(value) = _clickActionBR.set(value)

    private val _themeMode = LazyPref(
        // getPrefString 返回 String?；属性口径为非空模式串，缺偏好回落默认 "0"。
        read = { appCtx.getPrefString(PreferKey.themeMode, "0") ?: "0" },
        write = { appCtx.putPrefString(PreferKey.themeMode, it) },
    )
    var themeMode: String
        get() = _themeMode.get()
        set(value) = _themeMode.set(value)

    /**
     * D26 BGM 三态开关码（0 开 / 1 低 / 2 关）；缺偏好回落 [BgmSwitch.DEFAULT] 码。
     * 非基线 26 字段，按本类非基线设置（uiSkinId / showSourceCheckStatus 等）同族形态直读直写 SP，
     * 不进 [LazyPref] 委托——基线委托计数由契约钉死为 26，后加设置不占位。
     */
    var bgmSwitch: Int
        get() = appCtx.getPrefInt(PreferKey.bgmSwitch, BgmSwitch.DEFAULT.code)
        set(value) = appCtx.putPrefInt(PreferKey.bgmSwitch, value)

    private val _useDefaultCover = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.useDefaultCover, false) },
        write = { appCtx.putPrefBoolean(PreferKey.useDefaultCover, it) },
    )
    var useDefaultCover: Boolean
        get() = _useDefaultCover.get()
        set(value) = _useDefaultCover.set(value)

    private val _optimizeRender = LazyPref(
        read = { CanvasRecorderFactory.isSupport && appCtx.getPrefBoolean(PreferKey.optimizeRender, false) },
        write = { appCtx.putPrefBoolean(PreferKey.optimizeRender, it) },
    )
    var optimizeRender: Boolean
        get() = _optimizeRender.get()
        set(value) = _optimizeRender.set(value)

    private val _recordLog = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.recordLog, false) },
        write = { appCtx.putPrefBoolean(PreferKey.recordLog, it) },
    )
    var recordLog: Boolean
        get() = _recordLog.get()
        set(value) = _recordLog.set(value)

    private val _recordHttpLog = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.recordHttpLog, false) },
        write = { appCtx.putPrefBoolean(PreferKey.recordHttpLog, it) },
    )
    var recordHttpLog: Boolean
        get() = _recordHttpLog.get()
        set(value) = _recordHttpLog.set(value)

    // 宽松证书校验：只读直读偏好，缺省 false；每次取客户端时现读，开关改变后无需重启即生效。
    val trustAllCerts get() = appCtx.getPrefBoolean(PreferKey.trustAllCerts, false)

    private val _editFontScale = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.editFontScale, 16) },
        write = { appCtx.putPrefInt(PreferKey.editFontScale, it) },
    )
    var editFontScale: Int
        get() = _editFontScale.get()
        set(value) = _editFontScale.set(value)

    private val _editNonPrintable = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.editNonPrintable, 0) },
        write = { appCtx.putPrefInt(PreferKey.editNonPrintable, it) },
    )
    var editNonPrintable: Int
        get() = _editNonPrintable.get()
        set(value) = _editNonPrintable.set(value)

    private val _editAutoWrap = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.editAutoWrap, true) },
        write = { appCtx.putPrefBoolean(PreferKey.editAutoWrap, it) },
    )
    var editAutoWrap: Boolean
        get() = _editAutoWrap.get()
        set(value) = _editAutoWrap.set(value)

    private val _editAutoComplete = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.editAutoComplete, true) },
        write = { appCtx.putPrefBoolean(PreferKey.editAutoComplete, it) },
    )
    var editAutoComplete: Boolean
        get() = _editAutoComplete.get()
        set(value) = _editAutoComplete.set(value)

    private val _showBoardLine = LazyPref(
        read = { appCtx.getPrefInt(PreferKey.showBoardLine, 1).coerceIn(1, 5) },
        write = { appCtx.putPrefInt(PreferKey.showBoardLine, it) },
    )
    var showBoardLine: Int
        get() = _showBoardLine.get()
        set(value) = _showBoardLine.set(value)

    private val _adaptSpecialStyle = LazyPref(
        read = { appCtx.getPrefBoolean(PreferKey.adaptSpecialStyle, true) },
        write = { appCtx.putPrefBoolean(PreferKey.adaptSpecialStyle, it) },
    )
    var adaptSpecialStyle: Boolean
        get() = _adaptSpecialStyle.get()
        set(value) = _adaptSpecialStyle.set(value)
    var readPaddingLargeControls: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.readPaddingLargeControls, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.readPaddingLargeControls, value)

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        when (key) {
            PreferKey.editFontScale -> editFontScale = appCtx.getPrefInt(PreferKey.editFontScale, 16)
            PreferKey.editNonPrintable -> editNonPrintable = appCtx.getPrefInt(PreferKey.editNonPrintable, 0)
            PreferKey.editAutoWrap -> editAutoWrap = appCtx.getPrefBoolean(PreferKey.editAutoWrap, true)
            PreferKey.editAutoComplete -> editAutoComplete = appCtx.getPrefBoolean(PreferKey.editAutoComplete, true)
            PreferKey.showBoardLine ->
                showBoardLine = appCtx.getPrefInt(PreferKey.showBoardLine, 1).coerceIn(1, 5)
            PreferKey.adaptSpecialStyle -> adaptSpecialStyle = appCtx.getPrefBoolean(PreferKey.adaptSpecialStyle, true)

            // 关 3D：任意落盘口（含绕过 setter 的裸偏好写 / 备份恢复）都回填实时态，渲染面跟随。
            PreferKey.no3D -> No3DRuntimeState.setNo3D(appCtx.getPrefBoolean(PreferKey.no3D, false))

            // 关粒子：任意落盘口（含绕过 setter 的裸偏好写 / 备份恢复）都回填实时态，渲染面跟随。
            PreferKey.noParticle -> NoParticleRuntimeState.setNoParticle(appCtx.getPrefBoolean(PreferKey.noParticle, false))

            PreferKey.dThemeName, PreferKey.dNThemeName,
            PreferKey.cPrimary, PreferKey.cNPrimary, PreferKey.cAccent, PreferKey.cNAccent,
            PreferKey.cBackground, PreferKey.cNBackground, PreferKey.cBBackground, PreferKey.cNBBackground,
            PreferKey.bgImage, PreferKey.bgImageN -> ResourceThemeGeneration.changed()

            PreferKey.themeMode -> {
                // Each preference mutation invalidates resources, including A -> B -> A
                // before queued preference callbacks observe the final value.
                themeMode = appCtx.getPrefString(PreferKey.themeMode, "0") ?: "0"
                // isEInkMode 由 themeMode 派生，读取时实时计算，无需在此回填。
                ResourceThemeGeneration.changed()
            }

            PreferKey.clickActionTL -> clickActionTL =
                appCtx.getPrefInt(PreferKey.clickActionTL, 2)

            PreferKey.clickActionTC -> clickActionTC =
                appCtx.getPrefInt(PreferKey.clickActionTC, 2)

            PreferKey.clickActionTR -> clickActionTR =
                appCtx.getPrefInt(PreferKey.clickActionTR, 1)

            PreferKey.clickActionML -> clickActionML =
                appCtx.getPrefInt(PreferKey.clickActionML, 2)

            PreferKey.clickActionMC -> clickActionMC =
                appCtx.getPrefInt(PreferKey.clickActionMC, 0)

            PreferKey.clickActionMR -> clickActionMR =
                appCtx.getPrefInt(PreferKey.clickActionMR, 1)

            PreferKey.clickActionBL -> clickActionBL =
                appCtx.getPrefInt(PreferKey.clickActionBL, 2)

            PreferKey.clickActionBC -> clickActionBC =
                appCtx.getPrefInt(PreferKey.clickActionBC, 1)

            PreferKey.clickActionBR -> clickActionBR =
                appCtx.getPrefInt(PreferKey.clickActionBR, 1)

            PreferKey.readBodyToLh -> ReadBookConfig.readBodyToLh =
                appCtx.getPrefBoolean(PreferKey.readBodyToLh, true)

            PreferKey.useZhLayout -> ReadBookConfig.useZhLayout =
                appCtx.getPrefBoolean(PreferKey.useZhLayout)

            PreferKey.userAgent -> userAgent = getPrefUserAgent()

            PreferKey.customHosts -> {
                customHosts = appCtx.getPrefString(PreferKey.customHosts)
                _hostMap = null
                _addressCache = null
            }

            PreferKey.editTheme -> editTheme = appCtx.getPrefInt(PreferKey.editTheme, 0)

            PreferKey.editThemeDark -> editThemeDark = appCtx.getPrefInt(PreferKey.editThemeDark, 0)

            PreferKey.editTemeAuto -> editTemeAuto = appCtx.getPrefBoolean(PreferKey.editTemeAuto)

            PreferKey.antiAlias -> useAntiAlias = appCtx.getPrefBoolean(PreferKey.antiAlias)

            PreferKey.useDefaultCover -> useDefaultCover =
                appCtx.getPrefBoolean(PreferKey.useDefaultCover, false)

            PreferKey.optimizeRender -> optimizeRender = CanvasRecorderFactory.isSupport
                    && appCtx.getPrefBoolean(PreferKey.optimizeRender, false)

            PreferKey.recordLog -> recordLog = appCtx.getPrefBoolean(PreferKey.recordLog)
            PreferKey.recordHttpLog -> recordHttpLog =
                appCtx.getPrefBoolean(PreferKey.recordHttpLog)

        }
    }

    //dns配置
    private var _hostMap: Map<String, Any?>? = null
    val hostMap: Map<String, Any?>
        get() = _hostMap ?: run {
            val cache = GSON.fromJsonObject<Map<String, Any?>>(customHosts).getOrNull() ?: emptyMap()
            _hostMap = cache
            cache
        }
    private var _addressCache: Map<String, List<InetAddress>>? = null
    val addressCache: Map<String, List<InetAddress>>
        get() = _addressCache ?: run {
            val cache = hostMap.mapNotNull { (host, ipValue) ->
                val addresses = when (ipValue) {
                    is String -> ipValue.parseIpsFromString()
                    is List<*> -> ipValue.parseIpsFromList()
                    else -> null
                }
                addresses?.let { host to it }
            }.toMap()
            _addressCache = cache
            cache
        }
    private fun List<*>.parseIpsFromList(): List<InetAddress> =
        mapNotNull { element ->
            (element as? String)?.trim()?.takeIf { it.isNotEmpty() }
                ?.runCatching { InetAddress.getByName(this) }
                ?.getOrNull()
        }

    var isNightTheme: Boolean
        get() = when (themeMode) {
            "1" -> false
            "2" -> true
            "3" -> false
            else -> sysConfiguration.isNightMode
        }
        set(value) {
            if (isNightTheme != value) {
                if (value) {
                    appCtx.putPrefString(PreferKey.themeMode, "2")
                } else {
                    appCtx.putPrefString(PreferKey.themeMode, "1")
                }
            }
        }
    var showBookname: Int
        get() = appCtx.getPrefInt(PreferKey.showBooknameLayout, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.showBooknameLayout, value)
        }
    var bookshelfMargin: Int
        get() = appCtx.getPrefInt(PreferKey.bookshelfMargin, 12)
        set(value) {
            appCtx.putPrefInt(PreferKey.bookshelfMargin, value)
        }

    var showUnread: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showUnread, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showUnread, value)
        }

    var showLastUpdateTime: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showLastUpdateTime, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showLastUpdateTime, value)
        }

    var showSearchReadRecord: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showSearchReadRecord, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showSearchReadRecord, value)
        }

    /** 全文搜索范围: 0 全书 / 1 向下 / 2 向上, 记住上次选择 */
    var contentSearchScope: Int
        get() = appCtx.getPrefInt(PreferKey.contentSearchScope, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.contentSearchScope, value)
        }

    /** 全文搜索: 是否启用替换净化, 记住上次选择(默认关, 与原行为一致) */
    var contentSearchReplace: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.contentSearchReplace, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.contentSearchReplace, value)
        }

    /** 全文搜索: 是否启用正则模式, 记住上次选择(默认关, 与原行为一致) */
    var contentSearchRegex: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.contentSearchRegex, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.contentSearchRegex, value)
        }

    var bookshelfReadProgressMode: Int
        get() = BookshelfReadProgressMode.resolve(
            appCtx.defaultSharedPreferences.all[PreferKey.bookshelfReadProgressMode],
            appCtx.defaultSharedPreferences.all[PreferKey.showBookshelfReadProgress],
        )
        set(value) {
            val mode = BookshelfReadProgressMode.normalize(value)
            appCtx.putPrefInt(PreferKey.bookshelfReadProgressMode, mode)
            appCtx.putPrefBoolean(
                PreferKey.showBookshelfReadProgress,
                mode != BookshelfReadProgressMode.HIDDEN,
            )
        }

    var showBookshelfReadProgress: Boolean
        get() = bookshelfReadProgressMode != BookshelfReadProgressMode.HIDDEN
        set(value) {
            bookshelfReadProgressMode =
                if (value) BookshelfReadProgressMode.STANDARD else BookshelfReadProgressMode.HIDDEN
        }

    var showBookshelfRecentReading: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showBookshelfRecentReading, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showBookshelfRecentReading, value)
        }

    var showBookshelfStats: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showBookshelfStats, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showBookshelfStats, value)
        }

    /** 书架陀螺仪视差（Q441）：默认开；关闭后卡片静止、宿主不再注册传感器。 */
    var shelfParallaxEnabled: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.shelfParallaxEnabled, true)
        set(value) = appCtx.putPrefBoolean(PreferKey.shelfParallaxEnabled, value)

    var showWaitUpCount: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showWaitUpCount, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showWaitUpCount, value)
        }

    var readBrightness: Int
        get() = if (isNightTheme) {
            appCtx.getPrefInt(PreferKey.nightBrightness, 100)
        } else {
            appCtx.getPrefInt(PreferKey.brightness, 100)
        }
        set(value) {
            if (isNightTheme) {
                appCtx.putPrefInt(PreferKey.nightBrightness, value)
            } else {
                appCtx.putPrefInt(PreferKey.brightness, value)
            }
        }

    val textSelectAble: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.textSelectAble, true)

    val longPressSelectParagraph: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.longPressSelectParagraph, false)

    val twoFingerReplacePreview: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.twoFingerReplacePreview, false)

    val isTransparentStatusBar: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.transparentStatusBar, true)

    val immNavigationBar: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.immNavigationBar, true)

    val disablePredictiveBack: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.disablePredictiveBack, false)

    val screenOrientation: String?
        get() = appCtx.getPrefString(PreferKey.screenOrientation)

    // 旧版书柜分组样式双路偏好（bookGroupStyle）随书架单路改造拆除，不再读取 / 写入；
    // 历史遗留的同名 SharedPreferences 键保留在旧数据里不迁移，属于无害死键。

    var bookshelfLayout: Int
        get() = appCtx.getPrefInt(PreferKey.bookshelfLayout, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.bookshelfLayout, value)
        }

    var saveTabPosition: Int
        get() = appCtx.getPrefInt(PreferKey.saveTabPosition, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.saveTabPosition, value)
        }

    var bookExportFileName: String?
        get() = appCtx.getPrefString(PreferKey.bookExportFileName)
        set(value) {
            appCtx.putPrefString(PreferKey.bookExportFileName, value)
        }

    // 保存 自定义导出章节模式 文件名js表达式
    var episodeExportFileName: String?
        get() = appCtx.getPrefString(PreferKey.episodeExportFileName, "")
        set(value) {
            appCtx.putPrefString(PreferKey.episodeExportFileName, value)
        }

    var bookImportFileName: String?
        get() = appCtx.getPrefString(PreferKey.bookImportFileName)
        set(value) {
            appCtx.putPrefString(PreferKey.bookImportFileName, value)
        }

    var backupPath: String?
        get() = appCtx.getPrefString(PreferKey.backupPath)
        set(value) {
            if (value.isNullOrEmpty()) {
                appCtx.removePref(PreferKey.backupPath)
            } else {
                appCtx.putPrefString(PreferKey.backupPath, value)
            }
        }

    // 书籍保存位置
    var defaultBookTreeUri: String?
        get() = appCtx.getPrefString(PreferKey.defaultBookTreeUri)
        set(value) {
            if (value.isNullOrEmpty()) {
                appCtx.removePref(PreferKey.defaultBookTreeUri)
            } else {
                appCtx.putPrefString(PreferKey.defaultBookTreeUri, value)
            }
        }

    val showDiscovery: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showDiscovery, true)

    val showDiscoveryFastScroller: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showDiscoveryFastScroller, false)

    var showExploreCategories: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showExploreCategories, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.showExploreCategories, value)

    val showRSS: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showRss, true)

    val autoRefreshBook: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.autoRefresh)

    val onlyUpdateRead: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.onlyUpdateRead)

    var enableReview: Boolean
        get() = BuildConfig.DEBUG && appCtx.getPrefBoolean(PreferKey.enableReview, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableReview, value)
        }

    var threadCount: Int
        get() = appCtx.getPrefInt(PreferKey.threadCount, 32)
        set(value) {
            appCtx.putPrefInt(PreferKey.threadCount, value)
        }

    var remoteServerId: Long
        get() = appCtx.getPrefLong(PreferKey.remoteServerId)
        set(value) {
            appCtx.putPrefLong(PreferKey.remoteServerId, value)
        }

    // 添加本地选择的目录
    var importBookPath: String?
        get() = appCtx.getPrefString("importBookPath")
        set(value) {
            if (value == null) {
                appCtx.removePref("importBookPath")
            } else {
                appCtx.putPrefString("importBookPath", value)
            }
        }

    var ttsFlowSys: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.ttsFollowSys, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.ttsFollowSys, value)
        }

    val noAnimScrollPage: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.noAnimScrollPage, false)

    /**
     * R14 关粒子：墨爆 / 粒子层组合期读此值。setter 落盘并同步刷新 [NoParticleRuntimeState] 实时态，
     * 已打开的渲染面跟随跳过 / 恢复；缺偏好回落 false（默认出粒子）。
     */
    var noParticle: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.noParticle, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.noParticle, value)
            NoParticleRuntimeState.setNoParticle(value)
        }

    /**
     * R14 关 3D：地球仪 / 沙盘组合期读此值。setter 落盘并同步刷新 [No3DRuntimeState] 实时态，
     * 已打开的渲染面跟随降级 / 恢复；缺偏好回落 false（默认出 3D）。
     */
    var no3D: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.no3D, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.no3D, value)
            No3DRuntimeState.setNo3D(value)
        }

    const val defaultSpeechRate = 5

    var ttsSpeechRate: Int
        get() = appCtx.getPrefInt(PreferKey.ttsSpeechRate, defaultSpeechRate)
        set(value) {
            appCtx.putPrefInt(PreferKey.ttsSpeechRate, value)
        }

    var ttsTimer: Int
        get() = appCtx.getPrefInt(PreferKey.ttsTimer, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.ttsTimer, value)
        }

    var sleepTimerPreferChapter: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.sleepTimerPreferChapter, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.sleepTimerPreferChapter, value)
        }

    val speechRatePlay: Int get() = if (ttsFlowSys) defaultSpeechRate else ttsSpeechRate

    var chineseConverterType: Int
        get() = appCtx.getPrefInt(PreferKey.chineseConverterType)
        set(value) {
            appCtx.putPrefInt(PreferKey.chineseConverterType, value)
        }

    var systemTypefaces: Int
        get() = appCtx.getPrefInt(PreferKey.systemTypefaces)
        set(value) {
            appCtx.putPrefInt(PreferKey.systemTypefaces, value)
        }

    var elevation: Int
        get() = if (isEInkMode) 0 else appCtx.getPrefInt(
            PreferKey.barElevation,
            AppConst.sysElevation
        )
        set(value) {
            appCtx.putPrefInt(PreferKey.barElevation, value)
        }

    var readUrlInBrowser: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.readUrlOpenInBrowser)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.readUrlOpenInBrowser, value)
        }

    var exportCharset: String
        get() {
            val c = appCtx.getPrefString(PreferKey.exportCharset)
            if (c.isNullOrBlank()) {
                return "UTF-8"
            }
            return c
        }
        set(value) {
            appCtx.putPrefString(PreferKey.exportCharset, value)
        }

    var exportUseReplace: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.exportUseReplace, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.exportUseReplace, value)
        }

    var exportToWebDav: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.exportToWebDav)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.exportToWebDav, value)
        }
    var exportNoChapterName: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.exportNoChapterName)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.exportNoChapterName, value)
        }

    // 是否启用自定义导出 default->false
    var enableCustomExport: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.enableCustomExport, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableCustomExport, value)
        }

    var exportType: Int
        get() = appCtx.getPrefInt(PreferKey.exportType)
        set(value) {
            appCtx.putPrefInt(PreferKey.exportType, value)
        }
    var exportPictureFile: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.exportPictureFile, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.exportPictureFile, value)
        }

    var parallelExportBook: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.parallelExportBook, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.parallelExportBook, value)
        }

    var changeSourceCheckAuthor: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.changeSourceCheckAuthor)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.changeSourceCheckAuthor, value)
        }

    var ttsEngine: String?
        get() = appCtx.getPrefString(PreferKey.ttsEngine)
        set(value) {
            appCtx.putPrefString(PreferKey.ttsEngine, value)
        }

    var webPort: Int
        get() = appCtx.getPrefInt(PreferKey.webPort, 1122)
        set(value) {
            appCtx.putPrefInt(PreferKey.webPort, value)
        }

    var mcpPort: Int
        get() = appCtx.getPrefInt(PreferKey.mcpPort, 1236)
        set(value) {
            appCtx.putPrefInt(PreferKey.mcpPort, value)
        }

    val jsSourceApiTokenRequired: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.jsSourceApiTokenRequired, true)

    var jsSourceApiToken: String?
        get() {
            val dedicated = appCtx.getSharedPreferences(JS_SOURCE_API_PREFS, MODE_PRIVATE)
            var token = dedicated?.getString(JS_SOURCE_API_TOKEN, null)
            // 一次性兜底迁移：旧版本设置页把 Token 写在默认 SP 键下；专用 SP 为空时把旧值规范化迁入专用 SP 并清掉默认键。
            // 迁移幂等：迁入后默认键已移除，后续 getter 不再进入该分支；整段包 runCatching，异常不外抛，避免鉴权链路读 getter 崩溃。
            if (token == null) {
                runCatching {
                    val legacy = appCtx.defaultSharedPreferences
                        .getString(PreferKey.jsSourceApiToken, null)
                    val migrated = normalizeJsSourceApiToken(legacy) ?: return@runCatching null
                    val committed = dedicated?.edit()
                        ?.apply { putString(JS_SOURCE_API_TOKEN, migrated) }?.commit() ?: false
                    if (committed) {
                        appCtx.defaultSharedPreferences.edit()
                            .remove(PreferKey.jsSourceApiToken).commit()
                    }
                    migrated
                }.getOrNull()?.let { token = it }
            }
            return token
        }
        set(value) {
            val normalizedValue = normalizeJsSourceApiToken(value)
            appCtx.getSharedPreferences(JS_SOURCE_API_PREFS, MODE_PRIVATE)
                .edit()
                .apply {
                    if (normalizedValue == null) {
                        remove(JS_SOURCE_API_TOKEN)
                    } else {
                        putString(JS_SOURCE_API_TOKEN, normalizedValue)
                    }
                }
                .commit()
        }

    var tocUiUseReplace: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.tocUiUseReplace)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.tocUiUseReplace, value)
        }

    var tocCountWords: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.tocCountWords, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.tocCountWords, value)
        }

    var readRecordSimpleLayout: Boolean
        get() = appCtx.getPrefBoolean("readRecordSimpleLayout", true)
        set(value) { appCtx.putPrefBoolean("readRecordSimpleLayout", value) }

    var readRecordUseDays: Boolean
        get() = appCtx.getPrefBoolean("readRecordUseDays", false)
        set(value) { appCtx.putPrefBoolean("readRecordUseDays", value) }

    var readRecordShowSeconds: Boolean
        get() = appCtx.getPrefBoolean("readRecordShowSeconds", true)
        set(value) { appCtx.putPrefBoolean("readRecordShowSeconds", value) }

    var readRecordFixedCard: Boolean
        get() = appCtx.getPrefBoolean("readRecordFixedCard", true)
        set(value) { appCtx.putPrefBoolean("readRecordFixedCard", value) }

    val bookMetadataSync: String
        get() = appCtx.getPrefString(PreferKey.bookMetadataSync) ?: "never"

    var enableReadRecord: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.enableReadRecord, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableReadRecord, value)
        }

    var enableRssReadRecord: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.enableRssReadRecord, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableRssReadRecord, value)
        }

    val autoChangeSource: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.autoChangeSource, true)

    var changeSourceLoadInfo: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.changeSourceLoadInfo)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.changeSourceLoadInfo, value)
        }

    var changeSourceLoadToc: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.changeSourceLoadToc)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.changeSourceLoadToc, value)
        }

    var changeSourceLoadWordCount: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.changeSourceLoadWordCount) ||
                appCtx.getPrefBoolean(PreferKey.changeSourceSortRespondTime) ||
                appCtx.getPrefInt(PreferKey.changeSourceWordCountFilterMode) != 0
        set(value) {
            appCtx.putPrefBoolean(PreferKey.changeSourceLoadWordCount, value)
            if (!value) {
                changeSourceSortRespondTime = false
                changeSourceWordCountFilterMode = 0
            }
        }

    var changeSourceSortRespondTime: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.changeSourceSortRespondTime)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.changeSourceSortRespondTime, value)
        }

    var changeSourceWordCountFilterMode: Int
        get() = appCtx.getPrefInt(PreferKey.changeSourceWordCountFilterMode).coerceIn(0, 2)
        set(value) {
            val mode = value.coerceIn(0, 2)
            appCtx.putPrefInt(PreferKey.changeSourceWordCountFilterMode, mode)
        }

    var changeSourceWordCountFilterMin: Int
        get() = appCtx.getPrefInt(PreferKey.changeSourceWordCountFilterMin)
        set(value) {
            appCtx.putPrefInt(PreferKey.changeSourceWordCountFilterMin, value.coerceAtLeast(0))
        }

    var changeSourceWordCountFilterMax: Int
        get() = appCtx.getPrefInt(PreferKey.changeSourceWordCountFilterMax)
        set(value) {
            appCtx.putPrefInt(PreferKey.changeSourceWordCountFilterMax, value.coerceAtLeast(0))
        }

    var openBookInfoByClickTitle: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.openBookInfoByClickTitle, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.openBookInfoByClickTitle, value)
        }

    var showBookshelfFastScroller: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showBookshelfFastScroller, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showBookshelfFastScroller, value)
        }

    var contentSelectSpeakMod: Int
        get() = appCtx.getPrefInt(PreferKey.contentSelectSpeakMod)
        set(value) {
            appCtx.putPrefInt(PreferKey.contentSelectSpeakMod, value)
        }

    var batchChangeSourceDelay: Int
        get() = appCtx.getPrefInt(PreferKey.batchChangeSourceDelay)
        set(value) {
            appCtx.putPrefInt(PreferKey.batchChangeSourceDelay, value)
        }

    val importKeepName get() = appCtx.getPrefBoolean(PreferKey.importKeepName)
    val importKeepGroup get() = appCtx.getPrefBoolean(PreferKey.importKeepGroup)
    var importKeepEnable: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.importKeepEnable, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.importKeepEnable, value)
        }
    var importShowComment: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.importShowComment, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.importShowComment, value)
        }
    var importReplaceSource: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.importReplaceSource, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.importReplaceSource, value)
        }

    var importRememberGroup: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.importRememberGroup, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.importRememberGroup, value)
            if (!value) {
                importLastGroup = null
                importLastGroupAdd = false
            }
        }
    var importLastGroup: String?
        get() = appCtx.getPrefString(PreferKey.importLastGroup)
        set(value) { appCtx.putPrefString(PreferKey.importLastGroup, value) }
    var importLastGroupAdd: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.importLastGroupAdd, false)
        set(value) { appCtx.putPrefBoolean(PreferKey.importLastGroupAdd, value) }

    val clickImgWay: String?
        get() = appCtx.getPrefString(PreferKey.clickImgWay)

    val highlightActionTrigger: String?
        get() = appCtx.getPrefString(PreferKey.highlightActionTrigger, "click")

    var preDownloadNum
        get() = appCtx.getPrefInt(PreferKey.preDownloadNum, 2)
        set(value) {
            appCtx.putPrefInt(PreferKey.preDownloadNum, value)
        }

    val syncBookProgress get() = appCtx.getPrefBoolean(PreferKey.syncBookProgress, true)

    val syncBookProgressPlus get() = appCtx.getPrefBoolean(PreferKey.syncBookProgressPlus, false)

    val mediaButtonOnExit get() = appCtx.getPrefBoolean("mediaButtonOnExit", true)

    val readAloudByMediaButton
        get() = appCtx.getPrefBoolean(PreferKey.readAloudByMediaButton, false)

    val readAloudStartAtSentence
        get() = appCtx.getPrefString(PreferKey.readAloudStart, "sentence") != "page"

    val readAloudFollowManualPage
        get() = appCtx.getPrefBoolean(PreferKey.readAloudFollowManualPage, false)

    val replaceEnableDefault get() = appCtx.getPrefBoolean(PreferKey.replaceEnableDefault, true)

    var manualReplaceRule: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.manualReplaceRule, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.manualReplaceRule, value)

    val webDavDir get() = appCtx.getPrefString(PreferKey.webDavDir, "legado")

    val webDavDeviceName get() = appCtx.getPrefString(PreferKey.webDavDeviceName, Build.MODEL)

    val webDavBookAutoRestore
        get() = appCtx.getPrefBoolean(PreferKey.webDavBookAutoRestore, false)

    /**
     * WebDAV 上保留的备份份数，默认 0 表示**不自动清理**。
     *
     * 之所以默认不清理：已有用户可能积累了大量备份，升级后若默认取一个小数字，
     * 会在下一次备份时把历史备份一次性删掉。设成 0 则对存量用户零影响，
     * 需要清理的用户自行填一个正整数（填 1 即只保留最新一份）。
     */
    val webDavBackupKeepCount: Int
        get() = appCtx.getPrefString(PreferKey.webDavBackupKeepCount)
            ?.trim()?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    val webDavBookAutoUpload
        get() = appCtx.getPrefBoolean(PreferKey.webDavBookAutoUpload, false)

    val recordHeapDump get() = appCtx.getPrefBoolean(PreferKey.recordHeapDump, false)

    val loadCoverOnlyWifi get() = appCtx.getPrefBoolean(PreferKey.loadCoverOnlyWifi, false)

    val showAddToShelfAlert get() = appCtx.getPrefBoolean(PreferKey.showAddToShelfAlert, true)

    val ignoreAudioFocus get() = appCtx.getPrefBoolean(PreferKey.ignoreAudioFocus, false)

    var pauseReadAloudWhilePhoneCalls
        get() = appCtx.getPrefBoolean(PreferKey.pauseReadAloudWhilePhoneCalls, false)
        set(value) = appCtx.putPrefBoolean(PreferKey.pauseReadAloudWhilePhoneCalls, value)

    val onlyLatestBackup get() = appCtx.getPrefBoolean(PreferKey.onlyLatestBackup, true)

    val autoCheckNewBackup get() = appCtx.getPrefBoolean(PreferKey.autoCheckNewBackup, true)

    val autoBackup get() = appCtx.getPrefBoolean(PreferKey.autoBackup, true)

    val autoBackupWebDav get() = appCtx.getPrefBoolean(PreferKey.autoBackupWebDav, true)

    val autoBackupIntervalDays get() = appCtx.getPrefInt(PreferKey.autoBackupIntervalDays, 1).coerceAtLeast(1)

    val liveUpdateNotifications
        get() = appCtx.getPrefBoolean(PreferKey.liveUpdateNotifications, false)

    val defaultHomePage get() = appCtx.getPrefString(PreferKey.defaultHomePage, "bookshelf")

    val updateToVariant get() = appCtx.getPrefString(PreferKey.updateToVariant, "default_version")

    val streamReadAloudAudio get() = appCtx.getPrefBoolean(PreferKey.streamReadAloudAudio, false)

    var audioSkipOpenCredits: Int
        get() = appCtx.getPrefInt(PreferKey.audioSkipOpenCredits, 0)
        set(value) = appCtx.putPrefInt(PreferKey.audioSkipOpenCredits, value.coerceAtLeast(0))

    var audioSkipCloseCredits: Int
        get() = appCtx.getPrefInt(PreferKey.audioSkipCloseCredits, 0)
        set(value) = appCtx.putPrefInt(PreferKey.audioSkipCloseCredits, value.coerceAtLeast(0))

    var audioCacheTreeUri: String?
        get() = appCtx.getPrefString(PreferKey.audioCacheTreeUri)
        set(value) {
            if (value.isNullOrBlank()) {
                appCtx.removePref(PreferKey.audioCacheTreeUri)
            } else {
                appCtx.putPrefString(PreferKey.audioCacheTreeUri, value)
            }
        }

    val doublePageHorizontal: String?
        get() = appCtx.getPrefString(PreferKey.doublePageHorizontal)

    val progressBarBehavior: String?
        get() = appCtx.getPrefString(PreferKey.progressBarBehavior, "page")

    val keyPageOnLongPress
        get() = appCtx.getPrefBoolean(PreferKey.keyPageOnLongPress, false)

    val volumeKeyPage
        get() = appCtx.getPrefBoolean(PreferKey.volumeKeyPage, true)

    val volumeKeyPageOnPlay
        get() = appCtx.getPrefBoolean(PreferKey.volumeKeyPageOnPlay, true)

    val mouseWheelPage
        get() = appCtx.getPrefBoolean(PreferKey.mouseWheelPage, true)

    val mouseWheelScrollSpeed
        get() = appCtx.getPrefInt(PreferKey.mouseWheelScrollSpeed, 100).coerceIn(10, 400)

    val paddingDisplayCutouts
        get() = appCtx.getPrefBoolean(PreferKey.paddingDisplayCutouts, false)

    var searchScope: String
        get() = appCtx.getPrefString("searchScope") ?: ""
        set(value) {
            appCtx.putPrefString("searchScope", value)
        }

    var searchGroup: String
        get() = appCtx.getPrefString("searchGroup") ?: ""
        set(value) {
            appCtx.putPrefString("searchGroup", value)
        }

    var pageTouchSlop: Int
        get() = appCtx.getPrefInt(PreferKey.pageTouchSlop, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.pageTouchSlop, value)
        }

    var pageTouchClick: Int
        get() = appCtx.getPrefInt(PreferKey.pageTouchClick, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.pageTouchClick, value)
        }

    val pullToToggleBookmark
        get() = appCtx.getPrefBoolean(PreferKey.pullToToggleBookmark, false)

    var pullBookmarkDistance: Int
        get() = appCtx.getPrefInt(PreferKey.pullBookmarkDistance, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.pullBookmarkDistance, value)
        }

    var bookshelfSort: Int
        get() = appCtx.getPrefInt(PreferKey.bookshelfSort, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.bookshelfSort, value)
        }

    fun getBookSortByGroupId(groupId: Long): Int {
        return appDb.bookGroupDao.getByID(groupId)?.getRealBookSort()
            ?: bookshelfSort
    }

    private fun getPrefUserAgent(): String {
        val ua = appCtx.getPrefString(PreferKey.userAgent)
        if (ua.isNullOrBlank()) {
            return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/" + BuildConfig.Cronet_Main_Version + " Safari/537.36"
        }
        return ua
    }

    var bitmapCacheSize: Int
        get() = appCtx.getPrefInt(PreferKey.bitmapCacheSize, 50)
        set(value) {
            appCtx.putPrefInt(PreferKey.bitmapCacheSize, value)
        }

    var imageRetainNum: Int
        get() = appCtx.getPrefInt(PreferKey.imageRetainNum, 0)
        set(value) {
            appCtx.putPrefInt(PreferKey.imageRetainNum, value)
        }

    var showReadTitleBarAddition: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showReadTitleAddition, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showReadTitleAddition, value)
        }

    var showReadTitleChapterNameOnly: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showReadTitleChapterNameOnly, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.showReadTitleChapterNameOnly, value)
        }

    var readBarStyleFollowPage: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.readBarStyleFollowPage, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.readBarStyleFollowPage, value)
        }

    var sourceEditMaxLine: Int
        get() {
            val maxLine = appCtx.getPrefInt(PreferKey.sourceEditMaxLine, Int.MAX_VALUE)
            if (maxLine < 10) {
                return Int.MAX_VALUE
            }
            return maxLine
        }
        set(value) {
            appCtx.putPrefInt(PreferKey.sourceEditMaxLine, value)
        }

    var audioPlayUseWakeLock: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.audioPlayWakeLock)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.audioPlayWakeLock, value)
        }

    var brightnessVwPos: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.brightnessVwPos)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.brightnessVwPos, value)
        }

    fun detectClickArea() {
        if (clickActionTL * clickActionTC * clickActionTR
            * clickActionML * clickActionMC * clickActionMR
            * clickActionBL * clickActionBC * clickActionBR != 0
        ) {
            appCtx.putPrefInt(PreferKey.clickActionMC, 0)
            appCtx.toastOnUi("当前没有配置菜单区域,自动恢复中间区域为菜单.")
        }
    }

    //跳转到漫画界面不使用富文本模式
    val showMangaUi: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.showMangaUi, true)

    //禁用漫画缩放
    var disableMangaScale: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.disableMangaScale, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.disableMangaScale, value)
        }

    var mangaLongClickSaveImage: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.mangaLongClickSaveImage, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.mangaLongClickSaveImage, value)
        }

    var disableMangaPageAnim: Boolean
        get() = appCtx.getPrefBoolean(PreferKey.disableMangaPageAnim, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.disableMangaPageAnim, value)
        }

    //漫画预加载数量
    var mangaPreDownloadNum
        get() = appCtx.getPrefInt(PreferKey.mangaPreDownloadNum, 10)
        set(value) {
            appCtx.putPrefInt(PreferKey.mangaPreDownloadNum, value)
        }

    //点击翻页
    var disableClickScroll
        get() = appCtx.getPrefBoolean(PreferKey.disableClickScroll, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.disableClickScroll, value)
        }

    //漫画滚动速度
    var mangaAutoPageSpeed
        get() = appCtx.getPrefInt(PreferKey.mangaAutoPageSpeed, 3)
        set(value) {
            appCtx.putPrefInt(PreferKey.mangaAutoPageSpeed, value)
        }

    //漫画页脚配置
    var mangaFooterConfig
        get() = appCtx.getPrefString(PreferKey.mangaFooterConfig, "")
        set(value) {
            appCtx.putPrefString(PreferKey.mangaFooterConfig, value)
        }

    //漫画水平滚动
    var enableMangaHorizontalScroll
        get() = appCtx.getPrefBoolean(PreferKey.enableMangaHorizontalScroll, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableMangaHorizontalScroll, value)
        }

    var mangaRightToLeft
        get() = appCtx.getPrefBoolean(PreferKey.mangaRightToLeft, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.mangaRightToLeft, value)
        }

    var mangaColorFilter
        get() = appCtx.getPrefString(PreferKey.mangaColorFilter, "")
        set(value) {
            appCtx.putPrefString(PreferKey.mangaColorFilter, value)
        }

    //禁用漫画内标题
    var hideMangaTitle
        get() = appCtx.getPrefBoolean(PreferKey.hideMangaTitle, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.hideMangaTitle, value)
        }

    //开启墨水屏模式
    var enableMangaEInk
        get() = appCtx.getPrefBoolean(PreferKey.enableMangaEInk, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableMangaEInk, value)
        }

    var mangaEInkThreshold
        get() = appCtx.getPrefInt(PreferKey.mangaEInkThreshold, 150)
        set(value) {
            appCtx.putPrefInt(PreferKey.mangaEInkThreshold, value)
        }

    var disableHorizontalPageSnap
        get() = appCtx.getPrefBoolean(PreferKey.disableHorizontalPageSnap, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.disableHorizontalPageSnap, value)
        }

    var enableMangaGray
        get() = appCtx.getPrefBoolean(PreferKey.enableMangaGray, false)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.enableMangaGray, value)
        }

    var welcomeImage
        get() = appCtx.getPrefString(PreferKey.welcomeImage)
        set(value) {
            appCtx.putPrefString(PreferKey.welcomeImage, value)
        }

    var welcomeShowText
        get() = appCtx.getPrefBoolean(PreferKey.welcomeShowText, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.welcomeShowText, value)
        }

    var welcomeShowIcon
        get() = appCtx.getPrefBoolean(PreferKey.welcomeShowIcon, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.welcomeShowIcon, value)
        }

    var welcomeImageDark
        get() = appCtx.getPrefString(PreferKey.welcomeImageDark)
        set(value) {
            appCtx.putPrefString(PreferKey.welcomeImageDark, value)
        }

    var welcomeShowTextDark
        get() = appCtx.getPrefBoolean(PreferKey.welcomeShowTextDark, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.welcomeShowTextDark, value)
        }

    var welcomeShowIconDark
        get() = appCtx.getPrefBoolean(PreferKey.welcomeShowIconDark, true)
        set(value) {
            appCtx.putPrefBoolean(PreferKey.welcomeShowIconDark, value)
        }

    /**
     * 首启三步速览已读标记。读失败回落 true（按已读处理），避免偏好损坏时首启循环弹窗；
     * 写失败静默吞掉，不上抛 UI。与 bgmSwitch 同族直读直写 SP，不占 LazyPref 委托计数。
     */
    var onboardingSeen: Boolean
        get() = runCatching { appCtx.getPrefBoolean(PreferKey.onboardingSeen, false) }
            .getOrElse { true }
        set(value) {
            // 写失败静默吞掉：Result 不上抛 UI，与注释承诺的「写失败静默」一致；setter 必须返回 Unit。
            runCatching { appCtx.putPrefBoolean(PreferKey.onboardingSeen, value) }
        }

    /**
     * 当前隐私政策版本号。政策文案（assets/privacyPolicy.md）实质变更时 +1：已装旧版本用户
     * 落库版本号低于此值，启动链重新征询同意。md 首行暂无可读版本号，版本以本常数为准。
     */
    const val privacyPolicyVersion = 1

    /**
     * 隐私同意落库版本号；读失败回落 0（未同意）。与 onboardingSeen 兜底方向相反——合规闸
     * fail-closed：偏好损坏时不视为已同意，避免绕过同意页。
     */
    var privacyConsentVersion: Int
        get() = runCatching { appCtx.getPrefInt(PreferKey.privacyConsentVersion, 0) }
            .getOrElse { 0 }
        set(value) {
            runCatching { appCtx.putPrefInt(PreferKey.privacyConsentVersion, value) }
        }

    /** 同意时间戳（epoch millis），仅作留痕展示，不参与同意判定；读失败回落 0。 */
    var privacyAgreedAt: Long
        get() = runCatching { appCtx.getPrefLong(PreferKey.privacyAgreedAt, 0L) }
            .getOrElse { 0L }
        set(value) {
            runCatching { appCtx.putPrefLong(PreferKey.privacyAgreedAt, value) }
        }

    /**
     * 隐私同意闸：落库版本等于当前 [privacyPolicyVersion] 即视为已同意；版本升高或从未同意，
     * 启动链拦截进同意页。读偏好异常按未同意处理，不抛、不造成死循环。
     */
    val privacyConsentAgreed: Boolean
        get() = runCatching {
            appCtx.getPrefInt(PreferKey.privacyConsentVersion, 0) == privacyPolicyVersion
        }.getOrElse { false }

    /** 落库同意版本与时间戳；写失败静默吞掉，UI 不抛异常。 */
    fun recordPrivacyConsentAgreed() {
        runCatching {
            appCtx.putPrefInt(PreferKey.privacyConsentVersion, privacyPolicyVersion)
            appCtx.putPrefLong(PreferKey.privacyAgreedAt, System.currentTimeMillis())
        }
    }

    val autoUpdateVariant get() = appCtx.getPrefBoolean("autoUpdateVariant", true)
}

internal fun normalizeJsSourceApiToken(value: String?): String? {
    return value?.trim()?.takeIf { it.isNotEmpty() }
}

/**
 * 按需读取的偏好委托：首次 [get] 才执行 [read] 读 SP，并发首读只初始化一次；
 * [set] 同步刷新内存缓存并调用 [write] 回写 SP。供 AppConfig 既有 var 字段替换 eager 初始器，
 * 对外读取默认值语义与原字段保持一致。
 */
internal class LazyPref<T>(
    private val read: () -> T,
    private val write: (T) -> Unit,
) {
    @Volatile
    private var value: Any? = null
    private val initialized = java.util.concurrent.atomic.AtomicBoolean(false)
    private val lock = Any()

    fun get(): T {
        if (!initialized.get()) {
            synchronized(lock) {
                if (!initialized.get()) {
                    value = read()
                    initialized.set(true)
                }
            }
        }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }

    fun set(newValue: T) {
        synchronized(lock) {
            value = newValue
            initialized.set(true)
        }
        write(newValue)
    }
}

