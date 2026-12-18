package io.legado.app.help.webView

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.os.Build
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.legado.app.core.port.ClockPort
import io.legado.app.core.port.ScheduledHandle
import io.legado.app.core.port.SchedulerPort
import io.legado.app.constant.AppLog
import io.legado.app.help.SystemClockPort
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.rss.read.VisibleWebView
import io.legado.app.utils.setDarkeningAllowed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import splitties.init.appCtx
import java.util.Stack
import kotlin.random.Random

object WebViewPool {
    const val BLANK_HTML = "about:blank"
    const val DATA_HTML = "data:text/html;charset=utf-8;base64,"
    // 未使用的、已预初始化的WebView池 (使用栈结构，后进先出，复用缓存)
    private val idlePool = Stack<PooledWebView>()
    // 正在使用的WebView集合
    private val inUsePool = mutableMapOf<String, PooledWebView>()

    private var needInitialize = true
    // Q-848：容量固定 3。池只承担闲置实例复用缓存，不是并发额度（在用实例由 acquire 按需新建、不受此上限约束）；
    // 与 threadCount 解耦，避免低线程数下缓存槽被压到 1 造成频繁新建/销毁；旧下限 5 不再保留。
    // Q-851：可见性提为 internal，后台抓取在飞并发闸 BackstageScrapeGate 复用本常量做额度对齐，不另开魔数。
    internal const val CACHED_WEB_VIEW_MAX_NUM = 3
    private const val IDLE_TIME_OUT: Long = 5 * 60 * 1000 // 闲置5分钟后销毁
    private const val IDLE_TIME_OUT_LAST: Long = 30 * 60 * 1000 // 最后一个闲置30分钟后销毁
    // 冷启预热口径：Application 启动后延迟 2s 后台预填闲置实例；目标数对齐池上限，不另开并发额度。
    internal const val PREWARM_DELAY_MILLIS = 2_000L
    private const val PREWARM_TARGET = CACHED_WEB_VIEW_MAX_NUM
    private val cleanupScope by lazy {
        CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    }
    private var cleanupJob: Job? = null

    // 预热调度端口生产实现：延时任务挂主线程协程作用域。池内 WebView 构造沿用既有约定跑在主线程
    // （后台抓取也经 main Handler 入池），不用无 Looper 的 IO 线程；postDelayed 登记即返回，
    // 不在调用线程同步跑任务体（不阻塞首帧）。cancel 撤尚未执行任务；已完成句柄留痕，仅一轮预热不泄漏。
    private val prewarmScope by lazy {
        CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    }
    private val prewarmJobs = mutableMapOf<String, Job>()
    private var prewarmToken = 0
    private val prewarmScheduler: SchedulerPort = object : SchedulerPort {
        override fun postDelayed(task: () -> Unit, delayMillis: Long): ScheduledHandle {
            val token = synchronized(this@WebViewPool) { "prewarm-${prewarmToken++}" }
            val job = prewarmScope.launch {
                delay(delayMillis.coerceAtLeast(0L))
                task()
            }
            synchronized(this@WebViewPool) { prewarmJobs[token] = job }
            return ScheduledHandle(token)
        }

        override fun cancel(handle: ScheduledHandle) {
            synchronized(this@WebViewPool) { prewarmJobs.remove(handle.token) }?.cancel()
        }
    }

    // 时间敏感点：回收入池时刻 / 唯一 id 毫秒段 / 空闲清理基准三处共用；内存态池、不入库，测试可注入固定时钟核对闲置超时口径。
    private val clock: ClockPort = SystemClockPort

    // 预热编排器：判定与建实例分离；建实例走既有 createNewWebView（复用 preInitWebView），
    // 入池口径与 release 回池一致，不另造初始化路径。
    private val prewarmPlanner = WebViewPrewarmPlanner(
        cap = CACHED_WEB_VIEW_MAX_NUM,
        scheduler = prewarmScheduler,
        idleCount = { synchronized(this) { idlePool.size } },
        createOne = {
            synchronized(this) {
                val pooled = createNewWebView()
                // 锚定入池时刻：与 release 回池口径一致，否则 lastUseTime=0 会被闲置清理首轮误杀。
                pooled.lastUseTime = clock.nowMillis()
                idlePool.push(pooled)
            }
        }
    )

    // 获取一个WebView
    @Synchronized
    fun acquire(context: Context, forBackground: Boolean = false): PooledWebView {
        val pooledWebView = when {
            forBackground -> idlePool.indexOfFirst {
                !it.realWebView.hasBeenAttachedToWindow
            }.takeIf { it >= 0 }?.let(idlePool::removeAt)
            !forBackground && idlePool.isNotEmpty() -> idlePool.pop() // 复用闲置实例
            else -> null
        } ?: run {
            if (needInitialize) {
                needInitialize = false
                startCleanupTimer()
            }
            createNewWebView() // 创建新实例
        }
        pooledWebView.upContext(context).apply {
            realWebView.settings.apply {
                setDarkeningAllowed(AppConfig.isNightTheme) //设置是否夜间
                userAgentString = AppConfig.userAgent
            }
            isInUse = true
        }
        inUsePool[pooledWebView.id] = pooledWebView
        return pooledWebView
    }

    /**
     * 冷启后台预热入口：延迟 [PREWARM_DELAY_MILLIS] 把闲置池预填至 [count]（截断到池上限）。
     *
     * 仅登记延时任务后返回，不在 onCreate 主体同步建 WebView，不阻塞首帧；幂等，重复调用
     * 不排第二轮。调度接缝在编排器内可替换，供纯 JVM 单测核对预填数 / 上限 / 不阻塞三条契约。
     */
    @Synchronized
    fun prewarm(count: Int = PREWARM_TARGET) {
        prewarmPlanner.schedule(count, PREWARM_DELAY_MILLIS)
    }

    // 释放WebView回池
    @Synchronized
    fun release(pooledWebView: PooledWebView) {
        if (inUsePool.remove(pooledWebView.id) == null) return
        val recycleGeneration = ++pooledWebView.recycleGeneration
        val recycleUrl = "$BLANK_HTML?legado-recycle=$recycleGeneration"
        // 重置WebView状态
        pooledWebView.realWebView.run {
            (parent as? ViewGroup)?.removeView(this)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            stopLoading()
            removeJavascriptInterface(WebJsExtensions.nameBasic)
            removeJavascriptInterface(WebJsExtensions.nameJava)
            removeJavascriptInterface(WebJsExtensions.nameSource)
            removeJavascriptInterface(WebJsExtensions.nameCache)
            clearFocus() //清除焦点
            isNestedScrollingEnabled = false
            setOnLongClickListener(null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                setOnScrollChangeListener(null)
            }
            setDownloadListener(null)
            outlineProvider = null
            clipToOutline = false
            webChromeClient = null
            clearFormData() //清除表单数据
            clearMatches() //清除查找匹配项
            clearDisappearingChildren() //清除消失中的子视图
            clearAnimation() //清除动画
            pooledWebView.upContext(appCtx)
            if (idlePool.size >= CACHED_WEB_VIEW_MAX_NUM - inUsePool.size) {
                // 池子已满，直接销毁
                pooledWebView.realWebView.destroy()
                return
            }
            webViewClient = object: WebViewClient() {
                @SuppressLint("SetJavaScriptEnabled")
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (url != recycleUrl) return
                    synchronized(this@WebViewPool) {
                        if (!pooledWebView.isInUse || pooledWebView.id in inUsePool) return
                        view?.let { webview ->
                            webview.settings.apply {
                                javaScriptEnabled = false
                                javaScriptEnabled = true // 禁用再启用来重置js环境，注意需要禁用的订阅源需要再次执行
                                blockNetworkImage = false // 确保允许加载网络图片
                                cacheMode = WebSettings.LOAD_DEFAULT // 重置缓存模式
                                useWideViewPort = false // 恢复默认关闭宽视模式
                                loadWithOverviewMode = false // 恢复默认
                                textZoom = 100
                            }
                            webview.onPause()
                        }
                        pooledWebView.isInUse = false
                        // 时间敏感点：回收入池时刻写入内存态 lastUseTime，供清理基准比较；不入库，时钟可注入。
                        pooledWebView.lastUseTime = clock.nowMillis()
                        idlePool.push(pooledWebView)
                    }
                }
            }
            loadUrl(recycleUrl)
        }
    }

    private fun createNewWebView(): PooledWebView {
        val webView = VisibleWebView(MutableContextWrapper(appCtx))
        preInitWebView(webView)
        return PooledWebView(webView, generateId())
    }

    private fun generateId(): String {
        // 时间敏感点：唯一 id 的毫秒段；唯一性由毫秒段 + Random.nextLong() 双保险，随机数与文件名格式不改。
        return "web_${clock.nowMillis()}_${Random.nextLong()}"
    }

    // 初始化
    @SuppressLint("SetJavaScriptEnabled")
    private fun preInitWebView(webView: WebView) {
        webView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        // R15 安全基线：file/content 跨域、混合内容、多窗等统一收口；池内实例均服务远程书源场景。
        WebViewSecurityBaseline.apply(
            webView.settings,
            WebProfile.RemoteSource,
            "WebViewPool"
        )
        webView.settings.apply {
            mediaPlaybackRequiresUserGesture = false
            builtInZoomControls = true
            displayZoomControls = false
            textZoom = 100
        }
        WebViewSecurityBaseline.applyCookiePolicy(webView, "WebViewPool")
    }

    // 定时清理闲置过久的WebView
    private fun startCleanupTimer() {
        if (cleanupJob?.isActive == true) return
        cleanupJob = cleanupScope.launch {
            while (true) {
                delay(30_000) // 每30秒执行一次清理
                // 时间敏感点：空闲 WebView 清理基准时刻；清理周期 delay(30_000) 与超时常量不改，比较方向 > 不改。
                val now = clock.nowMillis()
                val toRemove = mutableListOf<PooledWebView>()
                var shouldCancel = false
                synchronized(this@WebViewPool) {
                    for ((index, pooled) in idlePool.withIndex()) {
                        val timeout = if (index == 0) {
                            IDLE_TIME_OUT_LAST
                        } else {
                            IDLE_TIME_OUT
                        }
                        if (now - pooled.lastUseTime > timeout) {
                            toRemove.add(pooled)
                        }
                    }
                    toRemove.forEach { pooled ->
                        idlePool.remove(pooled)
                        try {
                            pooled.realWebView.destroy()
                        } catch (e: Exception) {
                            AppLog.putDebug("闲置 WebView 销毁失败，条目已从池中移除\n${e.localizedMessage}", e)
                        }
                    }
                    if (idlePool.isEmpty()) {
                        shouldCancel = true
                    }
                }
                if (shouldCancel) {
                    needInitialize = true
                    this@launch.cancel()
                }
            }
        }
    }

}
