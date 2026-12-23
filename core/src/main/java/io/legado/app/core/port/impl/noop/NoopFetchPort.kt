package io.legado.app.core.port.impl.noop

import io.legado.app.core.port.FetchFailure
import io.legado.app.core.port.FetchOutcome
import io.legado.app.core.port.FetchPort
import io.legado.app.core.port.FetchRequest

/**
 * 网络抓取端口的空实现（noop 档）。
 *
 * 为什么需要它：未接平台网络栈时，编排器官仍需要一个可替换的占位件；本件不发任何请求、
 * 不读系统时钟、不造假响应体，所有调用收口为封闭失败分型，绝不返回 `null`、绝不抛
 * `NotImplementedError`。
 *
 * 边界口径：恒返回 [FetchOutcome.Failure]，原因取 [FetchFailure.NETWORK_UNREACHABLE]
 * （语义即「线路未接」，比 MALFORMED_URL 更贴近 noop 占位）；detail 为非空说明串。
 */
class NoopFetchPort : FetchPort {

    /**
     * 抓取收口为网络不可达失败分型；请求原样保留不改写。
     * 返回值永不为 `null`，不携带任何平台异常对象。
     */
    override fun fetch(request: FetchRequest): FetchOutcome =
        FetchOutcome.Failure(
            reason = FetchFailure.NETWORK_UNREACHABLE,
            detail = "noop: 抓取端口未接实现，无网络线路可用",
        )
}
