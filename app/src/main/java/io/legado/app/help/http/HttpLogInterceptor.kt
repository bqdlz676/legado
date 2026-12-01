package io.legado.app.help.http

import io.legado.app.core.port.ClockPort
import io.legado.app.help.SystemClockPort
import io.legado.app.help.config.AppConfig
import okhttp3.Interceptor
import okhttp3.RequestBody
import okhttp3.Response
import okio.Buffer

class HttpLogInterceptor(
    private val enabled: () -> Boolean = { AppConfig.recordHttpLog },
    private val onRecord: (HttpLogRecord) -> Unit = HttpLogStore::add,
    // 时间敏感点：日志时间戳与请求耗时统计基准；测试可注入固定时钟核对 duration 口径。
    private val clock: ClockPort = SystemClockPort,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        if (!enabled()) return chain.proceed(chain.request())

        val request = chain.request()
        // 时间敏感点：本条日志的起始时刻（落库时间戳），同时作为耗时减法的被减数。
        val startTime = clock.nowMillis()
        val id = HttpLogStore.nextId()
        val requestHeaders = HttpLogSanitizer.formatHeaders(request.headers)
        val requestBody = captureRequestBody(request.body)
        val safeUrl = HttpLogSanitizer.redactUrl(request.url)

        val response = try {
            chain.proceed(request)
        } catch (throwable: Throwable) {
            kotlin.runCatching {
                onRecord(
                    HttpLogRecord(
                        id = id,
                        time = startTime,
                        method = request.method,
                        path = HttpLogSanitizer.redactPath(request.url),
                        url = safeUrl,
                        statusCode = -1,
                        // 时间敏感点：异常分支耗时 = 拦截到抛错时刻 - 起始时刻，口径与成功分支一致。
                        duration = clock.nowMillis() - startTime,
                        requestHeaders = requestHeaders,
                        requestBody = requestBody,
                        responseHeaders = "",
                        responseBody = "",
                        error = throwable.javaClass.simpleName,
                    )
                )
            }
            throw throwable
        }

        kotlin.runCatching {
            onRecord(
                HttpLogRecord(
                    id = id,
                    time = startTime,
                    method = request.method,
                    path = HttpLogSanitizer.redactPath(request.url),
                    url = safeUrl,
                    statusCode = response.code,
                    // 时间敏感点：成功分支耗时 = 响应返回时刻 - 起始时刻，口径与异常分支一致。
                    duration = clock.nowMillis() - startTime,
                    requestHeaders = requestHeaders,
                    requestBody = requestBody,
                    responseHeaders = HttpLogSanitizer.formatHeaders(response.headers),
                    responseBody = captureResponseBody(response),
                    error = null,
                )
            )
        }
        return response
    }

    private fun captureRequestBody(body: RequestBody?): String {
        body ?: return ""
        if (body.isDuplex() || body.isOneShot()) return "[streaming body omitted]"
        return kotlin.runCatching {
            val contentLength = body.contentLength()
            if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
                return@runCatching "[request body omitted: $contentLength bytes]"
            }
            val buffer = Buffer()
            body.writeTo(buffer)
            val size = buffer.size
            val bytes = buffer.readByteArray(minOf(size, MAX_BODY_BYTES))
            HttpLogSanitizer.body(bytes, body.contentType(), truncated = false)
        }.getOrElse { "[request body unavailable]" }
    }

    private fun captureResponseBody(response: Response): String {
        return kotlin.runCatching {
            val contentLength = response.body.contentLength()
            val bytes = response.peekBody(MAX_BODY_BYTES).bytes()
            val truncated = contentLength > MAX_BODY_BYTES ||
                (contentLength < 0 && bytes.size.toLong() >= MAX_BODY_BYTES)
            HttpLogSanitizer.body(bytes, response.body.contentType(), truncated)
        }.getOrElse { "[response body unavailable]" }
    }

    private companion object {
        const val MAX_BODY_BYTES = 8_192L
    }
}
