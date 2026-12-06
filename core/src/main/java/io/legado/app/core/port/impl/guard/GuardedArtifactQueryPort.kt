package io.legado.app.core.port.impl.guard

import io.legado.app.core.port.ArtifactQueryPort
import io.legado.app.core.port.ArtifactQueryRequest
import io.legado.app.core.port.ArtifactQueryResult
import io.legado.app.core.port.MAX_QUERY_LIMIT

/**
 * 名物查询端口的守卫包装（guard 档）：先做参数收敛校验，再委托下游；调用 / 失败双计数。
 *
 * 为什么需要它：下游实现（内存档 / 生产件）只关心合法输入；空白关键字、非正上限、超长检索词、
 * 倒序章范围这类坏参数若散落到各实现里重复判断，口径容易漂移。本件在入口统一收口：非法参数
 * 不触达下游，直接落 [ArtifactQueryResult.InsufficientData] 封闭分型并计一次失败。
 *
 * 边界口径：
 * - 校验只收敛不抛异常：任何坏参数都换成封闭失败分型，绝不 `null` 穿透、绝不裸抛；
 * - 计数走注入的 [CallCounter]：每次查询计一次调用；参数被收敛、或下游回 Unavailable /
 *   InsufficientData 计一次失败；Found / NoHit 计成功；
 * - 本件不改写请求、不持有条目；纯 JVM，不碰 IO / 时钟 / 随机。
 *
 * @param delegate 被包装的下游端口；合法请求才转发给它。
 * @param counter 共享计数器；用例间可 [CallCounter.reset] 归零。
 * @param maxKeywordLength 关键字超长阈值（字符数）；默认 [DEFAULT_MAX_KEYWORD_LENGTH]。
 */
class GuardedArtifactQueryPort(
    private val delegate: ArtifactQueryPort,
    private val counter: CallCounter,
    private val maxKeywordLength: Int = DEFAULT_MAX_KEYWORD_LENGTH,
) : ArtifactQueryPort {

    /** 数据源就绪探测：转发下游；未就绪计一次失败。 */
    override fun isDataSourceReady(): Boolean {
        counter.recordCall()
        val ready = delegate.isDataSourceReady()
        if (!ready) counter.recordFailure()
        return ready
    }

    /**
     * 执行一次查询：先校验，非法落 [ArtifactQueryResult.InsufficientData]；合法转发下游并按
     * 结果分型记成功 / 失败。
     */
    override fun query(request: ArtifactQueryRequest): ArtifactQueryResult {
        counter.recordCall()
        val invalid = validate(request)
        if (invalid != null) {
            counter.recordFailure()
            return ArtifactQueryResult.InsufficientData(invalid)
        }
        val result = delegate.query(request)
        when (result) {
            is ArtifactQueryResult.Found,
            is ArtifactQueryResult.NoHit -> Unit
            else -> counter.recordFailure()
        }
        return result
    }

    /**
     * 参数收敛校验；返回非空说明串即非法。
     *
     * 校验项：关键字空白、关键字超长、上限非正、上限超硬上界、章序号非正、章范围倒序。
     * 类目合法性归下游实现，本件不重复维护类目表。
     */
    private fun validate(request: ArtifactQueryRequest): String? {
        val keyword = request.keyword.trim()
        if (keyword.isEmpty()) {
            return "守卫收敛：检索关键字空白，无法成查"
        }
        if (keyword.length > maxKeywordLength) {
            return "守卫收敛：关键字超长（${keyword.length} > $maxKeywordLength），请先截断"
        }
        if (request.limit <= 0) {
            return "守卫收敛：命中上限非正（${request.limit}），必须 ≥1"
        }
        if (request.limit > MAX_QUERY_LIMIT) {
            return "守卫收敛：命中上限超硬上界（${request.limit} > $MAX_QUERY_LIMIT），须上层先截断"
        }
        val range = request.chapterRange
        if (range != null) {
            if (range.fromChapter < 1 || range.toChapter < 1) {
                return "守卫收敛：章序号必须 ≥1（起 ${range.fromChapter} / 止 ${range.toChapter}）"
            }
            if (range.fromChapter > range.toChapter) {
                return "守卫收敛：章范围倒序（起 ${range.fromChapter} 晚于止 ${range.toChapter}）"
            }
        }
        return null
    }

    private companion object {
        /** 关键字超长默认阈值：检索词口径足够覆盖人名 / 地名 / 草木名，超出视为上层误传长文。 */
        const val DEFAULT_MAX_KEYWORD_LENGTH: Int = 64
    }
}
