package io.legado.app.core.port.impl.memory

import io.legado.app.core.port.FetchFailure
import io.legado.app.core.port.FetchOutcome
import io.legado.app.core.port.FetchPort
import io.legado.app.core.port.FetchRequest

/**
 * 网络抓取端口的内存实现（memory 档）：按 URL 登记 canned 响应，带容量上限与最旧淘汰。
 *
 * 与端口文件内既有 [io.legado.app.core.port.FakeFetchPort] 的分工：既有件是不可变静态查表，
 * 无容量、不可清空；本件是可增可清的登记表，受 [MemoryCapacity] 收口上限、FIFO 淘汰最旧。
 * URL 合法性校验归 guard 档，本件把入参原样当键。
 *
 * 边界口径：纯内存 [HashMap]，不发网络请求、不碰文件 IO / 系统时钟；未登记 URL 落
 * [FetchOutcome.Failure]（[FetchFailure.NETWORK_UNREACHABLE]），不返回 `null`、不抛异常。
 *
 * @param capacity 登记 URL 上限；<1 由 [MemoryCapacity] 钳为 1。
 */
class MemoryFetchPort(
    private val capacity: Int = DEFAULT_CAPACITY,
) : FetchPort {

    /** URL → 预置响应分型。 */
    private val outcomeByUrl = HashMap<String, FetchOutcome>()

    /** 容量闸：登记次序与淘汰裁决。 */
    private val tracker = MemoryCapacity<String>(capacity)

    /**
     * 发起一次抓取：按请求 URL 查表；命中回预置分型，未登记落网络不可达失败分型。
     */
    override fun fetch(request: FetchRequest): FetchOutcome =
        outcomeByUrl[request.url] ?: FetchOutcome.Failure(
            reason = FetchFailure.NETWORK_UNREACHABLE,
            detail = "memory: 无 URL「${request.url}」的预置响应",
        )

    /**
     * 登记一条 URL → 响应；重复登记刷新为最新。
     *
     * 越过容量上限时淘汰最旧 URL 及其响应。
     *
     * @return 本次被淘汰的 URL；未淘汰返回 `null`。
     */
    fun register(url: String, outcome: FetchOutcome): String? {
        outcomeByUrl[url] = outcome
        val evicted = tracker.insert(url)
        if (evicted != null && evicted != url) {
            outcomeByUrl.remove(evicted)
        }
        return evicted
    }

    /** 当前登记 URL 数。 */
    fun size(): Int = outcomeByUrl.size

    /** 清空登记表与容量次序；清空后所有请求落未登记失败分型。 */
    fun clear() {
        outcomeByUrl.clear()
        tracker.clear()
    }

    private companion object {
        /** 默认登记上限：内存档占位用，超出由调用方显式传容量。 */
        const val DEFAULT_CAPACITY: Int = 16
    }
}
