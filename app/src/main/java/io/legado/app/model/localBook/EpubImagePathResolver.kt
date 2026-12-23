package io.legado.app.model.localBook

import me.ag2s.epublib.domain.Resource
import me.ag2s.epublib.domain.Resources
import java.io.UnsupportedEncodingException
import java.net.URLDecoder

/**
 * EPUB 插图 href → 包内真实资源路径解析器（X73）。
 *
 * 解析口径（与 `EpubFile.getBody` 的 src 解析同尺子，但补齐清单命中的容错阶梯）：
 *  1. 去掉 fragment（`#...`）；去空白；
 *  2. `data:` 开头判为内嵌 URI，不在包内清单查找；
 *  3. 其余先按 UTF-8 做 URL 解码；解码失败保留原文并标记；
 *  4. 相对路径以章节 XHTML 所在目录为基址拼接，再规范化 `.` / `..` / 重复斜杠；
 *  5. 清单命中阶梯：精确相等 → 忽略大小写精确相等 → 剥/补 `OEBPS/` 前缀（忽略大小写）→ 后缀路径相等；
 *  6. 外部绝对 URI（http/https）不抓取，按未命中处理。
 */
internal object EpubImagePathResolver {

    /** `OEBPS/` 包内常见前缀；部分清单带前缀、部分不带，两种口径都要能对上。 */
    private const val OEBPS_PREFIX = "OEBPS/"

    /** 一次解析结果。 */
    data class Resolved(
        /** 规范化后的包内相对路径；内嵌 / 外部 / 空值为 null。 */
        val packageHref: String?,
        /** 解码后的原始 src（未做相对拼接）；便于回执与回源。 */
        val decodedSrc: String?,
        /** 命中/归类原因；null 表示已得到包内候选路径。 */
        val reason: String?,
    )

    /**
     * 解析章节内 src。
     *
     * @param chapterHref 章节 XHTML 资源 href（清单口径，已解码）。
     * @param rawSrc HTML 属性原文。
     */
    fun resolve(chapterHref: String, rawSrc: String): Resolved {
        val trimmed = rawSrc.trim()
        if (trimmed.isEmpty()) {
            return Resolved(null, null, "empty-src")
        }
        if (trimmed.startsWith("data:", ignoreCase = true)) {
            return Resolved(null, trimmed, "data-uri")
        }
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return Resolved(null, trimmed, "external-uri")
        }

        val decoded = decodeUtf8(trimmed)
            ?: return Resolved(null, trimmed, "decode-failed")

        val normalized = normalizeAgainst(chapterHref, decoded)
        return Resolved(normalized, decoded, null)
    }

    /**
     * 在清单资源中按容错阶梯查找命中项。
     *
     * @param packageHref [resolve] 产出的规范化包内路径；null 直接返回 null。
     * @return 命中的 [Resource]；未命中返回 null（不抛异常）。
     */
    fun lookup(packageHref: String?, resources: Resources): Resource? {
        if (packageHref.isNullOrBlank()) return null
        val hrefs = resources.allHrefs
        val exact = hrefs.firstOrNull { it == packageHref }
        if (exact != null) return resources.getByHref(exact)

        val ignoreCase = hrefs.firstOrNull { it.equals(packageHref, ignoreCase = true) }
        if (ignoreCase != null) return resources.getByHref(ignoreCase)

        val strippedTarget = stripOebps(packageHref)
        val prefixHit = hrefs.firstOrNull { stripOebps(it).equals(strippedTarget, ignoreCase = true) }
        if (prefixHit != null) return resources.getByHref(prefixHit)

        val prefixedTarget = withOebps(packageHref)
        val prefixedHit = hrefs.firstOrNull { it.equals(prefixedTarget, ignoreCase = true) }
        if (prefixedHit != null) return resources.getByHref(prefixedHit)

        // 兜底：末段文件名相同且剥前缀后的后缀路径相等（应对非标准 zip 目录层级）。
        val targetBase = packageHref.substringAfterLast('/')
        val suffixHit = hrefs.firstOrNull {
            val base = it.substringAfterLast('/')
            base.equals(targetBase, ignoreCase = true) &&
                stripOebps(it).endsWith(strippedTarget, ignoreCase = true)
        }
        return suffixHit?.let { resources.getByHref(it) }
    }

    /** UTF-8 解码；非法转义返回 null，由调用方记 `decode-failed`。 */
    private fun decodeUtf8(raw: String): String? = try {
        URLDecoder.decode(raw, "UTF-8")
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: UnsupportedEncodingException) {
        null
    }

    /**
     * 以章节所在目录为基址规范化相对路径。
     *
     * 基址取 chapterHref 去掉末段后的目录；`..` 向上回退，`.` 跳过，重复斜杠合并；
     * 开头的 `/` 视为包内根路径，剥掉后与清单相对路径对齐。
     */
    private fun normalizeAgainst(chapterHref: String, relative: String): String {
        val baseDir = chapterHref.substringBeforeLast('/', "")
        val combined = if (baseDir.isEmpty()) relative else "$baseDir/$relative"
        val cleaned = combined.removePrefix("/")

        val segments = mutableListOf<String>()
        for (segment in cleaned.split('/')) {
            when (segment) {
                "", "." -> continue
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments.add(segment)
            }
        }
        return segments.joinToString("/")
    }

    /** 剥掉开头的 `OEBPS/`（忽略大小写）。 */
    private fun stripOebps(href: String): String =
        if (href.regionMatches(0, OEBPS_PREFIX, 0, OEBPS_PREFIX.length, ignoreCase = true)) {
            href.substring(OEBPS_PREFIX.length)
        } else {
            href
        }

    /** 补 `OEBPS/` 前缀（仅当尚未带前缀时）。 */
    private fun withOebps(href: String): String =
        if (href.regionMatches(0, OEBPS_PREFIX, 0, OEBPS_PREFIX.length, ignoreCase = true)) href else OEBPS_PREFIX + href
}
