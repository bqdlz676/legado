package io.legado.app.core.pack

import java.io.InputStream
import java.io.OutputStream

/**
 * 下载结论：完成 / 失败（带原因与尝试次数）/ 取消（断点保留，日后续传）。
 */
sealed interface DownloadOutcome {

    /** 临时件落盘完成，交校验器。 */
    data class Done(val partPath: String, val bytes: Long) : DownloadOutcome

    /** 重试耗尽仍失败；临时件按断点保留，下次从已落盘字节续传。 */
    data class Failed(val reason: String, val attempts: Int) : DownloadOutcome

    /**
     * 运行期被取消（用户撤选）；已落盘字节原样保留在 .part，不删不回滚，
     * 下次选中时从断点续传。
     */
    data class Cancelled(val partPath: String, val bytes: Long) : DownloadOutcome
}

/**
 * 断点续传下载器：按已落盘 .part 字节数发 Range 请求，失败指数退避重试，取消保断点。
 *
 * 续传口径：开场先量 .part 现有长度 [start]，请求从 [start] 起分段追加；
 * 现有长度已达全片长度则直接判完成，不重下。服务端不支持 Range 而回整段时，
 * 追加会造成字节重复，最终由 [PackVerifier] 字节数 / 摘要拒收兜底，下载器不预判服务端行为。
 *
 * 重试口径：首攻 + [maxRetries] 次重试；每次失败后按 [backoffMs] 退避，退避时长经
 * [sleeper] 执行，测试缝注入 0 延迟空转，core 不直读平台时钟做退避调度。
 *
 * 取消口径：[isCancelled] 在每块拷完后检查；命中即停流收尾，已写字节留在 .part，
 * 不触发重试、不删临时件。
 */
class RangeDownloader(
    private val transport: Transport,
    private val disk: PackDiskPort,
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val backoffMs: (attempt: Int) -> Long = { attempt ->
        BASE_BACKOFF_MS * (1L shl attempt.coerceAtLeast(0))
    },
    // 退避执行缝：本层为纯同步内核（runBatch → installOne → download 均非挂起、无协程作用域），
    // 不具备改协程 delay 的条件；退避时长由 backoffMs 决定，sleeper 只负责执行，测试缝注入 0 延迟空转。
    // 被中断时恢复中断标记后上抛（外层 runCatching 收口）；退避时长与缝签名均不变。
    private val sleeper: (ms: Long) -> Unit = { ms ->
        if (ms > 0) {
            try {
                Thread.sleep(ms)
            } catch (ie: InterruptedException) {
                Thread.currentThread().interrupt() // Retain interrupted status.
                throw ie
            }
        }
    },
) {

    /**
     * 下载一片到 [partPath]。
     *
     * @param spec 片清单登记；字节数作为长度未知时的兜底总量。
     * @param url 片地址；由装配层解析，内核不拼域名。
     * @param partPath 临时件落盘路径（`<packId>.part`）。
     * @param onProgress 进度回调：已下载字节 / 总量；回调不可变数据，不持有下载器状态。
     * @param isCancelled 取消探针；每块拷完轮询，true 即停流保断点。
     */
    fun download(
        spec: PackSpec,
        url: String,
        partPath: String,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean = { false },
    ): DownloadOutcome {
        val total = transport.contentLength(url).let { if (it >= 0) it else spec.bytes }
        var lastReason = "下载未启动"

        for (attempt in 0..maxRetries) {
            if (isCancelled()) return cancelOutcome(partPath)

            val start = disk.length(partPath).coerceAtLeast(0L)
            if (total > 0 && start >= total) {
                onProgress(start, total)
                return DownloadOutcome.Done(partPath, start)
            }

            val outcome = runAttempt(url, start, total, partPath, onProgress, isCancelled)
            when (outcome) {
                is AttemptResult.Done ->
                    return DownloadOutcome.Done(partPath, disk.length(partPath).coerceAtLeast(0))
                is AttemptResult.Cancelled -> return cancelOutcome(partPath)
                is AttemptResult.Partial -> lastReason = outcome.reason
            }

            if (attempt < maxRetries) {
                runCatching { sleeper(backoffMs(attempt)) }
            }
        }
        return DownloadOutcome.Failed(lastReason, maxRetries + 1)
    }

    /** 单次尝试：开流 → 分块追加 → 核对落盘长度；异常收口为 Partial 交重试。 */
    private fun runAttempt(
        url: String,
        start: Long,
        total: Long,
        partPath: String,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean,
    ): AttemptResult {
        val stream = transport.open(url, start)
            ?: return AttemptResult.Partial("网络流打开失败：$url（Range 起 $start）")
        val sink = disk.openAppend(partPath)
        if (sink == null) {
            runCatching { stream.close() }
            return AttemptResult.Partial("临时件追加通道不可写：$partPath")
        }

        return runCatching {
            val cancelled = copyChunks(stream, sink, partPath, start, total, onProgress, isCancelled)
            if (cancelled || isCancelled()) return AttemptResult.Cancelled
            val landed = disk.length(partPath).coerceAtLeast(0L)
            if (total > 0 && landed < total) {
                AttemptResult.Partial("分片未完成：已落 $landed / $total 字节")
            } else {
                AttemptResult.Done
            }
        }.getOrElse { error ->
            runCatching { sink.close() }
            runCatching { stream.close() }
            AttemptResult.Partial("读流异常：${error.message ?: error.javaClass.simpleName}")
        }
    }

    /**
     * 分块拷进追加槽；每块回调一次进度并轮询取消。
     *
     * @return true 表示被取消，调用方保断点收尾。
     */
    private fun copyChunks(
        stream: InputStream,
        sink: OutputStream,
        partPath: String,
        start: Long,
        total: Long,
        onProgress: (downloaded: Long, total: Long) -> Unit,
        isCancelled: () -> Boolean,
    ): Boolean {
        val buf = ByteArray(CHUNK)
        var copied = 0L
        var cancelled = false
        stream.use { input ->
            sink.use { out ->
                while (true) {
                    if (isCancelled()) {
                        cancelled = true
                        break
                    }
                    val n = input.read(buf)
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    copied += n
                    onProgress(start + copied, total)
                }
            }
        }
        onProgress(disk.length(partPath).coerceAtLeast(0L), total)
        return cancelled
    }

    /** 取消结论：保留 .part 现有字节，不删。 */
    private fun cancelOutcome(partPath: String): DownloadOutcome =
        DownloadOutcome.Cancelled(partPath, disk.length(partPath).coerceAtLeast(0L))

    /** 单次尝试内部结论：完成 / 未竟（交上层退避重试）/ 取消。 */
    private sealed interface AttemptResult {
        object Done : AttemptResult
        object Cancelled : AttemptResult
        data class Partial(val reason: String) : AttemptResult
    }

    companion object {
        /** 首攻之外的重试次数：契约第三节「失败退避 3 次后停到下次时机」。 */
        const val DEFAULT_MAX_RETRIES: Int = 3

        /** 首次退避基数 1 秒，指数翻倍；测试缝可整段覆盖。 */
        const val BASE_BACKOFF_MS: Long = 1_000L

        /** 拷贝块 8 KiB：续传期内存占用封顶，2 核 3G 口径。 */
        const val CHUNK: Int = 8 * 1024
    }
}
