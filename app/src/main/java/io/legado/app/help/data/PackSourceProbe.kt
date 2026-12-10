package io.legado.app.help.data

/**
 * 数据包分发源可达性探测结论。
 *
 * 五种判定穷尽覆盖「可达 / 尚未发布 / 超时 / 服务异常 / 永久下线」，
 * 每种都对得上 [userHint] 给出的一句人读文案与下一步动作，不留「未知错误」类空白口径。
 * 本类型只表达判定结果，不持有网络句柄、不抛异常。
 */
sealed interface PackSourceVerdict {

    /** 分发源可达：状态 2xx 且单次探测耗时在预算内，可进入既有下载链。 */
    data object Ok : PackSourceVerdict

    /**
     * 分发源尚未发布：404 / 403。
     *
     * 适用条件：Release 还没建、对象存储未放行对应资源。二者都不是网络抖动，重试不会改变结果，
     * 因此不进重试分支；下一步引导用户走本地 zip 导入。
     */
    data object NotPublished : PackSourceVerdict

    /**
     * 单次探测耗时突破预算：弱网 / 建连卡住。
     *
     * 适用条件：响应回来了但慢过 [PROBE_TIMEOUT_MS]；属瞬时问题，允许重试一次，仍超时则提示检查网络。
     */
    data object Timeout : PackSourceVerdict

    /**
     * 服务端 5xx 或请求过程抛异常：瞬时服务端故障。
     *
     * 适用条件：500–599，或连接 / 读流 / URL 解析等异常被执行器收口；允许重试一次，仍失败提示稍后重试。
     */
    data object NetworkError : PackSourceVerdict

    /**
     * 资源已被永久移除：410 Gone。
     *
     * 适用条件：旧清单登记的包已从分发源下线；确定结论，重试无用，需换包 / 更新 App 或本地导入。
     */
    data object ClientStale : PackSourceVerdict
}

/**
 * 探测超时上限（毫秒）：单次 HEAD 超过此值即按 [PackSourceVerdict.Timeout] 收口。
 * 取值依据：轻量探测只问状态码，2500ms 在弱网下不至于秒断，也不会长期挂住下载槽位。
 */
private const val PROBE_TIMEOUT_MS: Long = 2_500L

/**
 * 瞬时失败重试次数：首轮之外再探这么多次。
 * 取值 1：探测只是前置把关，多重探几次意义不大；未发布 / 已下线等确定结论不消耗这次重试。
 */
private const val PROBE_RETRY_COUNT: Int = 1

/**
 * 纯函数核心：按状态码与单次探测耗时收口判定。
 *
 * 不碰网络、不读时钟、不依赖实例状态，可直接在纯 JVM 单测里逐条喂状态码断言。
 *
 * 判定顺序先耗时后状态码：慢到突破预算本身就是失败信号，优先按超时收口；
 * 预算内再按状态码分派。
 *
 * @param statusCode 执行器取回的 HTTP 状态码；异常路径不走本函数，由执行器直接收口为 [PackSourceVerdict.NetworkError]。
 * @param elapsedMs 本次探测实际耗时（毫秒）；小于等于 [PROBE_TIMEOUT_MS] 视为未超时。
 */
fun classifyProbe(statusCode: Int, elapsedMs: Long): PackSourceVerdict {
    // 耗时先判：突破预算即超时，不再纠缠状态码；是否重试由 [PackSourceProbe.probe] 决定。
    if (elapsedMs > PROBE_TIMEOUT_MS) return PackSourceVerdict.Timeout

    return when (statusCode) {
        // 2xx 一律视为可达：HEAD 200 / 204 都说明对象在分发源上，206 分段响应同理。
        in 200..299 -> PackSourceVerdict.Ok

        // 404 资源不存在、403 未发布 / 拒访：都表示分发源尚未放出该包；
        // 确定结论，重试不会改变结果，故不在重试集合内。
        404, 403 -> PackSourceVerdict.NotPublished

        // 410 Gone：资源被永久移除，旧清单登记的包已下线；同样是确定结论，不重试。
        410 -> PackSourceVerdict.ClientStale

        // 5xx 服务端故障：瞬时错误，执行器允许重试一次。
        in 500..599 -> PackSourceVerdict.NetworkError

        // 其余未识别状态码（401 / 408 / 429 等）：按网络 / 服务异常收口，
        // 不另造第五种判定，统一走 NetworkError 的下一步动作，避免出现「未知错误」文案。
        else -> PackSourceVerdict.NetworkError
    }
}

/**
 * 面向用户的一句提示：每种判定都带明确的下一步动作，不写「出错了」「未知错误」这类无口径措辞。
 *
 * 文案只给结论与动作，不暴露状态码、异常堆栈等内部细节；UI 层直接展示本句即可。
 */
fun userHint(v: PackSourceVerdict): String = when (v) {
    PackSourceVerdict.Ok -> "分发源可达，可以继续下载。"
    PackSourceVerdict.NotPublished -> "数据包分发源尚未发布，请用本地 zip 导入。"
    PackSourceVerdict.Timeout -> "连接分发源超时，当前网络可能较慢；请检查网络后重试，仍不可用时改用本地 zip 导入。"
    PackSourceVerdict.NetworkError -> "分发源暂时不可用（服务端异常）；请稍后重试，仍不可用时改用本地 zip 导入。"
    PackSourceVerdict.ClientStale -> "该数据包已从分发源永久下线；请更新 App 后重试，或使用本地 zip 导入。"
}

/**
 * 可注入的探测执行器：网络细节与时钟全部由调用方注入，类内不 new URL、不开线程、不连真实网络。
 *
 * 为什么这么拆：探测判定要能在纯 JVM 单测里跑通，网络缝（HEAD 请求）与时钟缝（耗时统计）
 * 都从构造器进；生产装配在 `PackRuntime`，测试喂假的状态码读取器与固定时钟。
 *
 * @param fetchHead 取一次状态码的接缝：入参为探测地址，返 HTTP 状态码；连接失败可抛异常，由本类收口。
 * @param clockMs 取当前毫秒时间戳的接缝：用于前后打点算耗时；测试可固定或步进。
 */
class PackSourceProbe(
    private val fetchHead: (String) -> Int,
    private val clockMs: () -> Long,
) {

    /**
     * 探一次给定地址：首轮判定为瞬时可恢复结论时，按 [PROBE_RETRY_COUNT] 补探，返回最终判定。
     *
     * 重试集合只含 [PackSourceVerdict.Timeout] 与 [PackSourceVerdict.NetworkError]：
     * 尚未发布 / 永久下线 / 可达都是确定结论，补探不会改变结果，直接收口。
     */
    fun probe(url: String): PackSourceVerdict {
        var verdict = runAttempt(url)
        var retries = 0
        while (isRetryable(verdict) && retries < PROBE_RETRY_COUNT) {
            retries += 1
            verdict = runAttempt(url)
        }
        return verdict
    }

    /**
     * 单轮探测：前后打点算耗时，状态码交 [classifyProbe]；异常不外抛，收口为 [PackSourceVerdict.NetworkError]。
     *
     * 异常口径：断连 / 读流失败 / URL 非法等都在这里接住，不穿透到编排层；
     * 异常轮次同样计入耗时，但没有状态码可分派，故直接归网络异常。
     */
    private fun runAttempt(url: String): PackSourceVerdict {
        val start = clockMs()
        val outcome = runCatching { fetchHead(url) }
        val elapsed = clockMs() - start
        return outcome.fold(
            onSuccess = { code -> classifyProbe(code, elapsed) },
            onFailure = { PackSourceVerdict.NetworkError },
        )
    }
}

/**
 * 判定是否属于可重试的瞬时结论。
 * 确定结论（未发布 / 永久下线 / 可达）不在集合内，避免无效补探连发请求。
 */
private fun isRetryable(v: PackSourceVerdict): Boolean =
    v is PackSourceVerdict.Timeout || v is PackSourceVerdict.NetworkError
