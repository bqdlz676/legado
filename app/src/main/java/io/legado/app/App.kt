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
import io.legado.app.audio.AudioBootstrap
import io.legado.app.base.AppContextWrapper
import io.legado.app.constant.AppLog
import io.legado.app.constant.AppConst.channelIdDownload
import io.legado.app.constant.AppConst.channelIdReadAloud
import io.legado.app.constant.AppConst.channelIdWeb
import io.legado.app.constant.AppConst.channelIdNotebook
import io.legado.app.constant.AppConst.channelIdAnnualReport
import io.legado.app.constant.PreferKey
import io.legado.app.help.annual.AnnualReportScheduler
import io.legado.app.core.data.health.HealthBootstrap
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
import io.legado.app.help.AppFreezeMonitor
import io.legado.app.help.AppWebDav
import io.legado.app.help.cloudread.CloudReadSync
import io.legado.app.help.cloudread.SyncReason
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
import io.legado.app.help.data.DataAssets
import io.legado.app.help.http.Cronet
import io.legado.app.help.http.ObsoleteUrlFactory
import io.legado.app.help.http.okHttpClient
import io.legado.app.help.rhino.NativeBaseSource
import io.legado.app.help.security.AuditLevel
import io.legado.app.help.security.SecurityAudit
import io.legado.app.help.source.SourceHelp
import io.legado.app.help.storage.Backup
import io.legado.app.lib.theme.WallpaperTheme
import io.legado.app.model.BookCover
import io.legado.app.model.AutoTask
import io.legado.app.model.bookshelf.BundledBooksBootstrap
import io.legado.app.model.contentgate.GateRuleBootstrap
import io.legado.app.service.AutoTaskScheduler
import io.legado.app.ui2.dailyquote.DailyQuoteScheduler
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

    override fun onCreate() {
        super.onCreate()
        CrashHandler(this)
        // D27 音效池 + D26 BGM 控制器生产装配：绑桩口、预加载短音效；失败各自降级不拖启动。
        AudioBootstrap.init()
        // R20 内容净化闸门规则装配：绑定规则 provider，三类内容落库前过闸，不再直通。
        GateRuleBootstrap.install()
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
        // 规格 §1：App 切后台推一次云同步；回调只触发编排层，失败由编排层收口。
        LifecycleHelp.onEnterBackground = { CloudReadSync.trigger(SyncReason.BACKGROUND) }
        // 动态快捷方式原由已移除的跨 App ContentProvider.onCreate 承载；封死后迁此重建。
        // 快捷方式失败属可降级项，runCatching 兜底，绝不把启动拖成崩溃。
        runCatching { ShortCuts.buildShortCuts(this) }
            .onFailure { AppLog.put("重建桌面快捷方式失败", it) }
        defaultSharedPreferences.registerOnSharedPreferenceChangeListener(AppConfig)
        // 通知渠道在 onCreate 主线程同步注册：避免冷启后朗读/缓存/下载先于渠道注册发通知，
        // API26+ 对未注册渠道的通知不予显示（服务在跑但通知栏无入口，且系统不补发）。
        createNotificationChannels()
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
            // 年报年度推送：12/31 20:00 一次性任务，失败收口不阻启动。
            AnnualReportScheduler.ensure(this@App)
            LiveEventBus.config()
                .lifecycleObserverAlwaysActive(true)
                .autoClear(false)
                .enableLogger(BuildConfig.DEBUG || AppConfig.recordLog)
                .setLogger(EventLogger())
            DefaultData.upVersion()
            DefaultData.importDefaultBookSourcesIfEmpty()
            DefaultData.importBundledBooks()
            // 内置公版古籍装机：目录准入条目落既有书架表，正文走数据包 / 内置资产链；
            // 后台 IO 批量落库，缺件条目落待装态并给补齐入口，不阻首屏、不写空章节。
            // 异常由 Bootstrap 内部收口（try/catch），此处不再套非 suspend 的 runCatching。
            launch { BundledBooksBootstrap.installIfNeeded() }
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
            // 生字本复习周期提醒：注册 6 小时 WorkManager 轮询；注册失败只记日志，不阻启动。
            launch { runCatching { io.legado.app.help.bubble.NotebookReviewScheduler.ensure(appCtx) } }
            // D2 人物预载：仅 L1 核心（core + l1 互校 + 别名归并）灌入 PersonDirectory；
            // dup 同名分组 / bulk 全量候选池体积大，留待首查或后台按需加载，不堆进启动路径
            // （对齐数据分层口径：APK 只内置核心小数据，大词典 / 全量库按需下载预缓存）。
            launch { runCatching { io.legado.app.help.person.PersonAssets.loadCore(appCtx) } }
            // 数据体检首轮装配：探针取 DataAssets 同源、同清单、同降级日志的 core 解析器，后台跑
            // 全域对账；体检只读，不改既有包优先 / 内置回落解析链。不进 onCreate 主体、不碰冷启红线；
            // HealthBootstrap 自身未内置异常捕获，本处 runCatching 收口；入口缺席时数据馆回落既有
            // missSnapshot 空态，不假定入口在场。
            launch {
                runCatching { HealthBootstrap.boot(DataAssets.newHealthProbe()) }
                    .onFailure { AppLog.put("数据体检首轮装配失败：${it.message ?: it.javaClass.simpleName}", it) }
            }
            // D27 音效生产接线（patch2xx-音效可听）：真 SoundPool + 三态偏好 + 音量档 + 铃声态闸门
            // 一次绑定并预加载 12 条随包资产。放启动异步段，不进 onCreate 主体，不碰 1.8s 冷启红线。
            launch { io.legado.app.audio.SfxPlaybackWiring.ensure(appCtx) }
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
            // 每日一句：WorkManager 周期任务，每天 08:00 推当日句；失败收口不阻启动。
            runCatching { DailyQuoteScheduler.schedule(this@App) }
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
            AppLog.putDebug("GMS TLS Provider 反射安装失败，沿用默认 SSL 回退\n${e.localizedMessage}", e)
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

        val notebookChannel = NotificationChannel(
            channelIdNotebook,
            getString(R.string.notebook_review),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val annualReportChannel = NotificationChannel(
            channelIdAnnualReport,
            getString(R.string.annual_report_channel),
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
                webChannel,
                notebookChannel,
                annualReportChannel
            )
        )
    }

    private fun initRhino() {
        RhinoScriptEngine.initialize()
        // R15：脚本墙钟耗尽回调回安全证据管线，可回源到脚本 sourceName 与预算。
        RhinoScriptEngine.onScriptTimeout = { sourceName, budgetMillis ->
            SecurityAudit.record(
                level = AuditLevel.WARN,
                area = "script",
                source = sourceName,
                field = "js",
                ruleId = "SCRIPT-TIMEOUT-01",
                excerpt = "budget=${budgetMillis}ms",
                message = "脚本执行超过 ${budgetMillis}ms 墙钟预算被中断",
            )
        }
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
