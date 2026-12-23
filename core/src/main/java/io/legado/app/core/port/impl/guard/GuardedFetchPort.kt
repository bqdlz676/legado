package io.legado.app.core.port.impl.guard

import io.legado.app.core.port.FetchFailure
import io.legado.app.core.port.FetchOutcome
import io.legado.app.core.port.FetchPort
import io.legado.app.core.port.FetchRequest

/**
 * 网络抓取端口的守卫包装（guard 档）：先做参数收敛校验，再委托下游；调用 / 失败双计数。
 *
 * 为什么需要它：空白地址、超长 URL、空白请求方法、表头键缺失这类坏请求，若漏到下游网络栈才
 * 报错，往往带出平台异常穿透；本件在入口统一收口为 [FetchOutcome.Failure] 封闭分型，不触网、
 * 不抛异常。
 *
 * 边界口径：
 * - 校验只收敛不抛异常：坏参数换封闭失败分型，绝不 `null` 穿透；
 * - 计数走注入的 [CallCounter]：每次抓取计一次调用；参数被收敛、或下游回 Failure 计一次失败，
 *   Success 计成功；
 * - 本件不改写请求体、不补默认请求头；纯 JVM，不碰 IO / 时钟 / 随机。
 *
 * @param delegate 被包装的下游端口；合法请求才转发给它。
 * @param counter 共享计数器；用例间可 [CallCounter.reset] 归零。
 * @param maxUrlLength URL 超长阈值（字符数）；默认 [DEFAULT_MAX_URL_LENGTH]。
 */
class GuardedFetchPort(
    private val delegate: FetchPort,
    private val counter: CallCounter,
    private val maxUrlLength: Int = DEFAULT_MAX_URL_LENGTH,
) : FetchPort {

    /**
     * 发起一次抓取：先校验，非法落 [FetchOutcome.Failure]；合法转发下游并按结果分型记成功 / 失败。
     */
    override fun fetch(request: FetchRequest): FetchOutcome {
        counter.recordCall()
        val invalid = validate(request)
        if (invalid != null) {
            counter.recordFailure()
            return FetchOutcome.Failure(
                reason = invalid.reason,
                detail = invalid.detail,
            )
        }
        val outcome = delegate.fetch(request)
        if (outcome is FetchOutcome.Failure) {
            counter.recordFailure()
        }
        return outcome
    }

    /** 校验结论：失败原因枚举 + 一句可读说明；`null` 即合法。 */
    private data class Invalid(val reason: FetchFailure, val detail: String)

    /**
     * 参数收敛校验。
     *
     * 校验项：URL 空白、URL 超长、请求方法空白、表头存在空白键。body 字节允许为 `null`
     * （无 body 方法口径），不在本件拒绝。
     */
    private fun validate(request: FetchRequest): Invalid? {
        val url = request.url.trim()
        if (url.isEmpty()) {
            return Invalid(FetchFailure.MALFORMED_URL, "守卫收敛：请求 URL 空白，无法构造请求")
        }
        if (url.length > maxUrlLength) {
            return Invalid(
                FetchFailure.MALFORMED_URL,
                "守卫收敛：URL 超长（${url.length} > $maxUrlLength），请先截断",
            )
        }
        if (request.method.isBlank()) {
            return Invalid(FetchFailure.UNKNOWN, "守卫收敛：请求方法空白，须显式传 GET / POST 等")
        }
        if (request.headers.keys.any { it.isBlank() }) {
            return Invalid(FetchFailure.MALFORMED_URL, "守卫收敛：请求头存在空白键名")
        }
        return null
    }

    private companion object {
        /** URL 超长默认阈值：覆盖常规 http(s) 地址与查询串，超出视为上层误传长文。 */
        const val DEFAULT_MAX_URL_LENGTH: Int = 2048
    }
}
