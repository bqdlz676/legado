package io.legado.app.help.http

import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.webView.WebViewPool
import kotlinx.coroutines.sync.Semaphore

/**
 * Q-858：前台 WebView 屏幕在飞并发闸。
 *
 * 背景：Q-851 落地的 [BackstageScrapeGate] 只罩后台 JS 抓取唯一入口；前台
 * BookInfoActivity / WebViewActivity / WebViewLoginFragment / ReadRssActivity /
 * VideoPlayerActivity / BottomWebViewDialog 六处仍不经任何闸直取 [WebViewPool]，
 * 后台闸许可与前台直取之间没有配额隔离——极端情况下前台把池实例吃满、后台许可空转。
 * 本闸与 [BackstageScrapeGate] 各自持有独立 [Semaphore]，前后台额度互不相占。
 *
 * 上限取值：复用 [WebViewPool.CACHED_WEB_VIEW_MAX_NUM]（=3），不另开魔数；
 * 额度区间满足「不小于 1、不大于池上限」。前后台两闸额度同源同档，口径单一来源，
 * 未来调池容量时两闸跟随，无双写漂移。
 *
 * 降级策略：许可不足时协程挂起排队等位（Semaphore 公平 FIFO），不抛错、不静默丢弃；
 * 排队等待计入调用方既有 `withTimeout` 预算（后台通路自带 60s 预算；前台屏幕通路由
 * 宿主生命周期取消兜底，许可在既有 `WebViewPool.release` 归还口配对释放）。
 * 异常 / 取消路径经 [withForegroundPermit] 的 finally 归还许可，不泄漏、不多还一次。
 *
 * 边界：本闸只罩前台可见 WebView 屏幕；后台 JS 抓取仍走 [BackstageScrapeGate]，
 * 两闸不互相嵌套、不重复套层。
 */
internal object ForegroundWebViewGate {

    // 许可数对齐池上限；额度由 Semaphore 持有，常量仅作文档与测试锚点。
    // 许可数对齐池预算；kotlinx-coroutines 1.11.0 的 Semaphore 公开构造形参表只有 permits，
    // 不存在 fair 形参（CI 报 No parameter with name 'fair'），排队公平性交运行时默认，不在此声明。
    private val permits = Semaphore(WebViewPool.CACHED_WEB_VIEW_MAX_NUM)

    // Q-874：在飞前台许可计数，作为跨闸嵌套守卫的可断言锚点；与 permits 配对增减，供桥入口守卫与契约测试读取。
    internal var heldCount: Int = 0
        private set

    // Q-874：前台桥绑定标记；仅弹窗展示期把自有 JS 桥接入后置真，teardown 复位。
    // 守卫据此区分「前台桥回调嵌套后台闸」与「未绑桥的合法后台并发」，避免误伤后台规则引擎。
    internal var foregroundBridgeBound: Boolean = false
        private set

    /** 获取一个在飞许可；许可不足时挂起排队，可被协程取消打断（取消时未持有许可，无需归还）。 */
    suspend fun acquire() {
        permits.acquire()
        heldCount++
    }

    /** 归还一个在飞许可；必须与 acquire 配对，异常/取消路径经 [withForegroundPermit] 的 finally 归还。 */
    fun release() {
        permits.release()
        // 守卫下限：取消路径自归还/异常补偿可能重复进入，计数不允许为负，避免锚点失真。
        if (heldCount > 0) heldCount--
    }

    /** Q-874：标记当前前台桥是否处于展示期绑定态；弹窗 acquire 后置真、onDestroyView 复位。 */
    internal fun bindForegroundBridge(bound: Boolean) {
        foregroundBridgeBound = bound
    }

    /**
     * Q-874 跨闸嵌套守卫：前台桥绑定态下若仍在飞持有前台许可，禁止再嵌套进后台闸。
     * 未绑桥的后台规则引擎通路（foregroundBridgeBound=false）不受此限，保留合法并发占用。
     */
    internal fun assertNoForegroundNesting() {
        if (foregroundBridgeBound && heldCount > 0) {
            throw NoStackTraceException("前台展示期禁止嵌套进入后台抓取闸（Q-874 跨闸守卫）")
        }
    }

    /** 非阻塞探测是否还有空闲许可（不排队）；仅供单测与诊断核对闸容量口径。 */
    internal fun tryAcquire(): Boolean = permits.tryAcquire()

    /**
     * 生产配对入口：拿到许可执行 [block]，无论正常返回、抛异常还是被取消都归还许可。
     * 若 [acquire] 本身被取消（未拿到许可），不进入 try，不会多归还一次。
     */
    suspend inline fun <T> withForegroundPermit(block: suspend () -> T): T {
        acquire()
        try {
            return block()
        } finally {
            release()
        }
    }
}
