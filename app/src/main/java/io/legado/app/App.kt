package io.legado.app

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.res.Configuration
import android.os.Build
import com.github.liuyueyi.quick.transfer.constants.TransType
import com.jeremyliao.liveeventbus.LiveEventBus
import com.jeremyliao.liveeventbus.logger.DefaultLogger
import com.script.rhino.ReadOnlyJavaObject
import com.script.rhino.RhinoScriptEngine
import com.script.rhino.RhinoWrapFactory
import io.legado.app.api.ShortCuts
import io.legado.app.base.AppContextWrapper
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppConst.channelIdDownload
import io.legado.app.constant.AppConst.channelIdReadAloud
import io.legado.app.constant.AppConst.channelIdWeb
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.HttpTTS
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.rule.BookInfoRule
import io.legado.app.data.entities.rule.ContentRule
import io.legado.app.data.entities.rule.ExploreRule
import io.legado.app.data.entities.rule.SearchRule
import io.legado.app.core.bootstrap.BootResult
import io.legado.app.core.bootstrap.CoreBootstrap
import io.legado.app.core.data.source.MapAssetSource
import io.legado.app.help.AndroidDeviceBudget
import io.legado.app.help.AndroidPackDiskPort
import io.legado.app.help.AndroidPersistencePort
import io.legado.app.help.AppFreezeMonitor
import io.legado.app.help.AppWebDav
import io.legado.app.help.CrashHandler
import io.legado.app.help.DefaultData
import io.legado.app.help.DispatchersMonitor
import io.legado.app.help.LifecycleHelp
import io.legado.app.help.RuleBigDataHelp
import io.legado.app.help.book.BookHelp
import io.legado.app.help.book.ResourceThemeGeneration
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ThemeConfig.applyDayNight
import io.legado.app.help.config.ThemeConfig.applyDayNightInit
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.http.Cronet
import io.legado.app.help.http.ObsoleteUrlFactory
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.rhino.NativeBaseSource
import io.legado.app.help.source.SourceHelp
import io.legado.app.help.storage.Backup
import io.legado.app.lib.theme.WallpaperTheme
import io.legado.app.model.BookCover
import io.legado.app.model.AutoTask
import io.legado.app.service.AutoTaskScheduler
import io.legado.app.utils.ChineseUtils
import io.legado.app.utils.LogUtils
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.isDebuggable
import kotlinx.coroutines.launch
import org.chromium.base.ThreadUtils
import splitties.init.appCtx
import splitties.systemservices.notificationManager
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.logging.Level

class App : Application() {

    private lateinit var oldConfig: Configuration

    /**
     * core 装配产物：随 App 进程存活，只在预热块构造一次；禁止重复 boot、禁止每帧新建端口。
     * 缺域时门面字段为 null，消费方各自降级，不在此处放假壳。
     */
    private var coreBootResult: BootResult? = null

    override fun onCreate() {
        super.onCreate()
        CrashHandler(this)
        if (isDebuggable) {
            ThreadUtils.hasSubtleSideEffectsSetThreadAssertsDisabledForTesting(true)
        }
        oldConfig = Configuration(resources.configuration)
        ResourceThemeGeneration.observeSystemNight(
            oldConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
            AppConfig.themeMode !in listOf("1", "2", "3"),
        )
        WallpaperTheme.syncWithPreferences(this)
        applyDayNightInit(this)
        registerActivityLifecycleCallbacks(LifecycleHelp)
        // 动态快捷方式原由已移除的跨 App ContentProvider.onCreate 承载；封死后迁此重建。
        // 快捷方式失败属可降级项，runCatching 兜底，绝不把启动拖成崩溃。
        runCatching { ShortCuts.buildShortCuts(this) }
            .onFailure { AppLog.put("重建桌面快捷方式失败", it) }
        defaultSharedPreferences.registerOnSharedPreferenceChangeListener(AppConfig)
        initRhino()
        Coroutine.async {
            LogUtils.init(this@App)
            LogUtils.d("App", "onCreate")
            LogUtils.logDeviceInfo()
            //预下载Cronet so
            if (AppConfig.isCronet) {
                runCatching { Cronet.preDownload() }
                    .onFailure { AppLog.put("预下载Cronet失败", it) }
            }
            createNotificationChannels()
            LiveEventBus.config()
                .lifecycleObserverAlwaysActive(true)
                .autoClear(false)
                .enableLogger(BuildConfig.DEBUG || AppConfig.recordLog)
                .setLogger(EventLogger())
            DefaultData.upVersion()
            DefaultData.importDefaultBookSourcesIfEmpty()
            DefaultData.importBundledBooks()
            AppFreezeMonitor.init(this@App)
            DispatchersMonitor.init()
            URL.setURLStreamHandlerFactory(ObsoleteUrlFactory(okHttpClient))
            launch { installGmsTlsProvider(appCtx) }
            // 首触零卡顿：只预热新模块链。chrono 纪年显式预热；bubble 装配内部触达 dict 字表、
            // 重绑人物消歧入口；D2 人物 L1 手校核心库随启动预载灌入目录，同名分组（dup）与
            // CBDB 兜底全量（bulk）按需 / 后台加载，不进启动热路径；allusion/place 惰性，首查时加载。
            // 旧扁平根（help.ChineseDict / help.AllusionDict / help.PlaceTimeDict /
            // help.PlaceGeo）不再启动预热，遗留消费方惰性加载；旧 help.relation 人物扁平栈已拆除。
            // 任何一张表失败都不影响其它表——各自 runCatching，绝不把启动拖成崩溃。
            launch { runCatching { io.legado.app.help.chrono.Chronology.ensureLoaded(appCtx) } }
            // 气泡引擎预热：注入 Context 并触达纪年 / 典故 / 人物 / 地名 / 字 各字典惰性加载，
            // 对齐冷启首触气泡 ≤300ms、热路径 ≤80ms 红线；任一表失败不阻启动、不崩。
            launch { runCatching { io.legado.app.help.bubble.BubbleResolver.preload(appCtx) } }
            // D2 人物预载：仅 L1 核心（core + l1 互校 + 别名归并）灌入 PersonDirectory；
            // dup 同名分组 / bulk 全量候选池体积大，留待首查或后台按需加载，不堆进启动路径
            // （对齐数据分层口径：APK 只内置核心小数据，大词典 / 全量库按需下载预缓存）。
            launch { runCatching { io.legado.app.help.person.PersonAssets.loadCore(appCtx) } }
            // core 组合根：单次拉起 CoreBootstrap，注入资产源 / 打包磁盘口 / 会话持久化口 /
            // 设备预算快照；boot 内部逐域 try/catch 收口，整轮异常再由本 runCatching 兜住，
            // 不阻启动、不崩。
            launch {
                runCatching {
                    if (coreBootResult != null) return@runCatching
                    val appContext = this@App.applicationContext
                    val assets = MapAssetSource { path ->
                        runCatching { appContext.assets.open(path)?.use { it.readBytes() } }.getOrNull()
                    }
                    val diskPort = AndroidPackDiskPort(appContext)
                    val persistence = AndroidPersistencePort(appContext)
                    val budget = AndroidDeviceBudget(appContext).snapshot()
                    coreBootResult = CoreBootstrap.boot(
                        assets = assets,
                        disk = diskPort,
                        persistence = persistence,
                        budget = budget,
                    )
                }.onFailure { AppLog.put("CoreBootstrap 装配失败", it) }
            }
            //初始化封面
            BookCover.toString()
            //清除过期数据
            appDb.cacheDao.clearDeadline(System.currentTimeMillis())
            if (getPrefBoolean(PreferKey.autoClearExpired, true)) {
                val clearTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)
                appDb.searchBookDao.clearExpired(clearTime)
            }
            RuleBigDataHelp.clearInvalid()
            BookHelp.clearInvalidCache()
            Backup.clearCache()
            ReadBookConfig.clearBgAndCache()
//            ThemeConfig.clearBg() //每次手动切换主题时清理多余图片
            //初始化简繁转换引擎
            when (AppConfig.chineseConverterType) {
                1 -> {
                    ChineseUtils.fixT2sDict()
                    ChineseUtils.preLoad(true, TransType.TRADITIONAL_TO_SIMPLE)
                }

                2 -> ChineseUtils.preLoad(true, TransType.SIMPLE_TO_TRADITIONAL)
            }
            //调整排序序号
            SourceHelp.adjustSortNumber()
            AutoTask.all()
            AutoTaskScheduler.refresh(this@App)
            //同步阅读记录
            if (AppConfig.syncBookProgress) {
                AppWebDav.downloadAllBookProgress()
            }
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppContextWrapper.wrap(base))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val diff = newConfig.diff(oldConfig)
        if ((diff and ActivityInfo.CONFIG_UI_MODE) != 0) {
            ResourceThemeGeneration.observeSystemNight(
                newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
                AppConfig.themeMode !in listOf("1", "2", "3"),
            )
            applyDayNight(this)
        }
        oldConfig = Configuration(newConfig)
    }

    /**
     * 尝试在安装了GMS的设备上(GMS或者MicroG)使用GMS内置的Conscrypt
     * 作为首选JCE提供程序，而使Okhttp在低版本Android上
     * 能够启用TLSv1.3
     * https://f-droid.org/zh_Hans/2020/05/29/android-updates-and-tls-connections.html
     * https://developer.android.google.cn/reference/javax/net/ssl/SSLSocket
     *
     * @param context
     * @return
     */
    private fun installGmsTlsProvider(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return
        }
        try {
            val gmsPackageName = "com.google.android.gms"
            val appInfo = packageManager.getApplicationInfo(gmsPackageName, 0)
            if ((appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0) {
                return
            }
            val gms = context.createPackageContext(
                gmsPackageName,
                CONTEXT_INCLUDE_CODE or CONTEXT_IGNORE_SECURITY
            )
            gms.classLoader
                .loadClass("com.google.android.gms.common.security.ProviderInstallerImpl")
                .getMethod("insertProvider", Context::class.java)
                .invoke(null, gms)
        } catch (e: java.lang.Exception) {
            e.printStackTrace()
        }
    }

    /**
     * 创建通知ID
     */
    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val downloadChannel = NotificationChannel(
            channelIdDownload,
            getString(R.string.action_download),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val readAloudChannel = NotificationChannel(
            channelIdReadAloud,
            getString(R.string.read_aloud),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val webChannel = NotificationChannel(
            channelIdWeb,
            getString(R.string.web_service),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        //向notification manager 提交channel
        notificationManager.createNotificationChannels(
            listOf(
                downloadChannel,
                readAloudChannel,
                webChannel
            )
        )
    }

    private fun initRhino() {
        RhinoScriptEngine.initialize()
        RhinoWrapFactory.register(BookSource::class.java, NativeBaseSource.factory)
        RhinoWrapFactory.register(RssSource::class.java, NativeBaseSource.factory)
        RhinoWrapFactory.register(HttpTTS::class.java, NativeBaseSource.factory)
        RhinoWrapFactory.register(ExploreRule::class.java, ReadOnlyJavaObject.factory)
        RhinoWrapFactory.register(SearchRule::class.java, ReadOnlyJavaObject.factory)
        RhinoWrapFactory.register(BookInfoRule::class.java, ReadOnlyJavaObject.factory)
        RhinoWrapFactory.register(ContentRule::class.java, ReadOnlyJavaObject.factory)
        RhinoWrapFactory.register(BookChapter::class.java, ReadOnlyJavaObject.factory)
        RhinoWrapFactory.register(Book.ReadConfig::class.java, ReadOnlyJavaObject.factory)
    }

    class EventLogger : DefaultLogger() {

        override fun log(level: Level, msg: String) {
            super.log(level, msg)
            LogUtils.d(TAG, msg)
        }

        override fun log(level: Level, msg: String, th: Throwable?) {
            super.log(level, msg, th)
            LogUtils.d(TAG, "$msg\n${th?.stackTraceToString()}")
        }

        companion object {
            private const val TAG = "[LiveEventBus]"
        }
    }

    companion object {
        init {
            if (BuildConfig.DEBUG) {
                System.setProperty("kotlinx.coroutines.debug", "on")
            }
        }
    }

}
