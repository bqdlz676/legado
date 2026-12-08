package io.legado.app.help.source

import com.script.rhino.runScriptWithContext
import io.legado.app.data.entities.RssSource
import io.legado.app.exception.NoStackTraceException
import io.legado.app.utils.ACache
import io.legado.app.utils.MD5Utils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val aCache by lazy { ACache.get("rssSortUrl") }

/** 校验订阅源来源 URL；缺失即抛错，避免后续取分类时拿到空链接走空指针。 */
internal fun RssSource.requireSourceUrl() {
    if (sourceUrl.isNullOrBlank()) {
        throw NoStackTraceException("不是订阅源")
    }
}

private fun RssSource.getSortUrlsKey(): String {
    return MD5Utils.md5Encode(sourceUrl + sortUrl)
}

private const val jsPrefix = "@js:"
private const val jsTagPrefix = "<js>"
private const val jsTagSuffix = "</js>"
private val sortSeparator = Regex("(?:&&|\\r?\\n)+")

private fun String?.isRssSortScript(): Boolean {
    return this?.startsWith(jsPrefix) == true || this?.startsWith(jsTagPrefix) == true
}

/**
 * 剥 `@js:` / `<js>` 包裹取脚本正文；缺闭合标签回 null。
 * 为什么残缺串不求值：标签不闭合说明配置损坏，交回退路径比执行半截脚本更安全。
 */
internal fun extractRssSortScript(sortUrl: String): String? {
    return when {
        sortUrl.startsWith(jsPrefix) -> sortUrl.substring(jsPrefix.length).takeIf { it.isNotBlank() }
        sortUrl.startsWith(jsTagPrefix) -> {
            val closeIndex = sortUrl.lastIndexOf(jsTagSuffix)
            if (closeIndex < jsTagPrefix.length) {
                null
            } else {
                sortUrl.substring(jsTagPrefix.length, closeIndex).takeIf { it.isNotBlank() }
            }
        }

        else -> null
    }
}

/**
 * 拆分「名::URL」分类对；空/非法结果回源 URL。
 * 为什么回退源 URL：分类列表不能空，缺配置时退化为整源一条，而不是显示空分类。
 */
internal fun parseRssSortUrls(value: String?, sourceUrl: String): List<Pair<String, String>> {
    val entries = value.orEmpty()
        .split(sortSeparator)
        .mapNotNull { item ->
            val url = item.substringAfter("::", "").trim()
            if (url.isEmpty()) {
                null
            } else {
                item.substringBefore("::").trim() to url
            }
        }
    return entries.ifEmpty { listOf("" to sourceUrl) }
}

/**
 * 解析配置的分类链接；脚本异常与空结果回退源 URL，取消异常向上抛不吞。
 * 为什么区分取消与普通异常：协程取消必须透传给上层，普通脚本失败才走回退。
 */
internal suspend fun resolveRssSortUrls(
    configuredSortUrl: String?,
    sourceUrl: String,
    cachedScriptResult: String? = null,
    evaluateScript: suspend (String) -> String? = { null },
): List<Pair<String, String>> {
    val resolvedValue = try {
        if (configuredSortUrl.isRssSortScript()) {
            extractRssSortScript(configuredSortUrl.orEmpty())?.let { script ->
                cachedScriptResult?.takeIf { it.isNotBlank() } ?: evaluateScript(script)
            }
        } else {
            configuredSortUrl
        }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
    return parseRssSortUrls(resolvedValue, sourceUrl)
}

/**
 * 取分类链接；脚本结果按源+脚本哈希缓存，重复打开免求值，整体走 IO 调度。
 * 为什么缓存脚本结果：分类脚本求值有成本，源与脚本不变时复用上一版结果，不每次跑脚本。
 */
suspend fun RssSource.sortUrls(): List<Pair<String, String>> {
    val configuredSortUrl = sortUrl
    val sortUrlsKey = getSortUrlsKey()
    return withContext(Dispatchers.IO) {
        val cachedResult = if (configuredSortUrl.isRssSortScript()) {
            runCatching { aCache.getAsString(sortUrlsKey) }.getOrNull()
        } else {
            null
        }
        var evaluatedResult: String? = null
        resolveRssSortUrls(configuredSortUrl, sourceUrl, cachedResult) { script ->
            runScriptWithContext {
                evalJS(script)?.toString()
            }.also { evaluatedResult = it }
        }.also {
            if (cachedResult.isNullOrBlank()) {
                evaluatedResult?.takeIf { result -> result.isNotBlank() }?.let { result ->
                    runCatching { aCache.put(sortUrlsKey, result) }
                }
            }
        }
    }
}

/** 清掉该源分类脚本的缓存；换脚本或换源后旧结果不能继续命中。 */
suspend fun RssSource.removeSortCache() {
    withContext(Dispatchers.IO) {
        aCache.remove(getSortUrlsKey())
    }
}
