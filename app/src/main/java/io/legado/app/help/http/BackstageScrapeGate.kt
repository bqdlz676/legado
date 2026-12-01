package io.legado.app.help.http

import io.legado.app.help.webView.WebViewPool
import kotlinx.coroutines.sync.Semaphore

/**
 * Q-851：后台 JS 抓取在飞并发闸。
 *
 * 背景：[WebViewPool] 的 `CACHED_WEB_VIEW_MAX_NUM` 只约束闲置复用缓存槽，
 * `acquire` 在闲置为空时无条件 `createNewWebView()`，从不等待或拒绝；因此突发大量
 * JS 源并发时，在用 WebView 数量没有任何上限（Q-848 报告「新发现问题」第 2 条）。
 * 本闸挂在后台抓取唯一入口 [BackstageWebView.getStrResponse] 上，把同时在飞的
 * 后台抓取数压到与池预算对齐的档位。
 *
 * 上限取值：复用 [WebViewPool.CACHED_WEB_VIEW_MAX_NUM]（=3），不另开魔数。
 * 3 个在飞档位与 3 个闲置缓存槽一一对应：归还实例大概率命中缓存复用，避免在飞数
 * 远超缓存槽时每个实例用完即销毁、池复用率归零。
 *
 * 降级策略：许可不足时协程挂起排队等位（Semaphore 公平 FIFO），不静默丢弃；排队
 * 等待计入 `getStrResponse` 既有的 `withTimeout` 预算，超时由上层按既有错误通路
 * 回调业务层（`onError` / 异常上抛），不存在「请求被吞掉无回执」的空白态。
 * 本闸只覆盖后台 WebView 抓取；前台阅读/RSS/登录等 Activity 用例不经此入口，不在域内。
 */
internal object BackstageScrapeGate {

    // 许可数对齐池上限；额度由 Semaphore 持有，常量仅作文档与测试锚点。
    // 许可数对齐池预算；kotlinx-coroutines 1.11.0 的 Semaphore 公开构造形参表只有 permits，
    // 不存在 fair 形参（CI 报 No parameter with name 'fair'），排队公平性交运行时默认，不在此声明。
    private val permits = Semaphore(WebViewPool.CACHED_WEB_VIEW_MAX_NUM)

    /** 获取一个在飞许可；许可不足时挂起排队，可被协程取消打断（取消时未持有许可，无需归还）。 */
    suspend fun acquire() = permits.acquire()

    /** 归还一个在飞许可；必须与 acquire 配对，异常/取消路径经 [withScrapePermit] 的 finally 归还。 */
    fun release() = permits.release()

    /** 非阻塞探测是否还有空闲许可（不排队）；仅供单测与诊断核对闸容量口径。 */
    internal fun tryAcquire(): Boolean = permits.tryAcquire()

    /**
     * 生产配对入口：拿到许可执行 [block]，无论正常返回、抛异常还是被取消都归还许可。
     * 若 [acquire] 本身被取消（未拿到许可），不进入 try，不会多归还一次。
     */
    suspend inline fun <T> withScrapePermit(block: suspend () -> T): T {
        acquire()
        try {
            return block()
        } finally {
            release()
        }
    }
}
