package io.legado.app.help.data

import io.legado.app.core.pack.Transport
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * [Transport] 的生产实现：基于 [HttpURLConnection]，只走 JDK 自带网络栈，
 * 不引入 OkHttp / 系统下载器等私有能力，代理沿用系统默认设置。
 *
 * 为什么用 HttpURLConnection：core 下载内核只认 [Transport] 这道接缝，网络栈可换；
 * 此处接标准库实现，避免把平台依赖绑进 core，也便于在出问题时逐段收口。
 *
 * 故障口径（与 [Transport] 契约一致，不把异常抛到编排层）：
 * - [open] 连接 / 读超时、非 2xx/206 响应、URL 非法、流打开异常一律返 null，
 *   由 [io.legado.app.core.pack.RangeDownloader] 走退避重试；
 * - [contentLength] 取不到长度返 -1，下载侧回退到清单登记的 `spec.bytes`；
 * - 每次请求都在失败分支显式 [HttpURLConnection.disconnect]，不泄漏连接句柄。
 *
 * 续传口径：[rangeStart] > 0 时带 `Range: bytes=<rangeStart>-`；服务端回 206 为分段，
 * 回 200 为不支持 Range 而返回整段（此时追加续传会产生重复字节，最终由
 * [io.legado.app.core.pack.PackVerifier] 按字节数 / 摘要拒收兜底，本层不预判服务端行为）。
 */
class HttpTransport(
    /** 连接超时上限（毫秒）；建连卡住不无限等。 */
    private val connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
    /** 读超时上限（毫秒）；流中断后不无限挂读。 */
    private val readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
) : Transport {

    override fun open(url: String, rangeStart: Long): InputStream? {
        var conn: HttpURLConnection? = null
        return runCatching {
            val c = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                requestMethod = "GET"
                if (rangeStart > 0) {
                    // Range 续传：从已落盘字节起取尾段；rangeStart=0 不带头，从头下。
                    setRequestProperty("Range", "bytes=$rangeStart-")
                }
            }
            conn = c
            when (c.responseCode) {
                // 200：服务端给整段；206：服务端按 Range 给分段。两种都可喂给下载器。
                HttpURLConnection.HTTP_OK,
                HttpURLConnection.HTTP_PARTIAL -> c.inputStream
                else -> {
                    // 4xx / 5xx / 416（越界）等：不取流，断连后返 null 交重试。
                    c.disconnect()
                    conn = null
                    null
                }
            }
        }.getOrNull() ?: run {
            // 异常路径（超时 / URL 非法 / 流打开失败）：补断连，避免句柄泄漏。
            conn?.disconnect()
            null
        }
    }

    override fun contentLength(url: String): Long = runCatching {
        // 第一记：HEAD 取 Content-Length；有些对象存储不支持 HEAD，再用 Range 0-0 退避记。
        headLength(url) ?: rangedLength(url) ?: -1L
    }.getOrElse { -1L }

    /** HEAD 取整段字节数；不支持 HEAD / 未登记长度返 null（不在这里判失败）。 */
    private fun headLength(url: String): Long? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            requestMethod = "HEAD"
        }
        return try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            conn.getHeaderField("Content-Length")?.trim()?.toLongOrNull()?.takeIf { it >= 0L }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 退避记：GET `Range: bytes=0-0`，从 `Content-Range: bytes 0-0/<total>` 解析总量；
     * 解析不到返 null，由上层回退清单字节数。
     */
    private fun rangedLength(url: String): Long? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            requestMethod = "GET"
            setRequestProperty("Range", "bytes=0-0")
        }
        return try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) return null
            val range = conn.getHeaderField("Content-Range") ?: return null
            // 形如 `bytes 0-0/123456`；总量未知段为 `*`，这里认数字。
            range.substringAfterLast('/', "").trim().toLongOrNull()?.takeIf { it >= 0L }
        } finally {
            // 1 字节响应体也要收掉，避免连接句柄悬挂。
            runCatching { conn.inputStream?.close() }
            conn.disconnect()
        }
    }

    companion object {
        /** 建连超时 15 秒：弱网下不至于秒断，也不会长期挂死槽位。 */
        const val DEFAULT_CONNECT_TIMEOUT_MS: Int = 15_000

        /** 读取超时 30 秒：分片下载按块推进，单块停顿超过此值即判失败重试。 */
        const val DEFAULT_READ_TIMEOUT_MS: Int = 30_000
    }
}
