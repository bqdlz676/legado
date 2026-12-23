package io.legado.app.model.localBook

import me.ag2s.epublib.domain.EpubBook
import me.ag2s.epublib.domain.Resource
import me.ag2s.epublib.domain.Resources
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * EPUB 插图抽取器（X73）——数据层入口。
 *
 * 分工：
 *  - 遍历 spine 章节 XHTML，抽取 `<img src>` 与 SVG `<image xlink:href>`（含 SVG2 裸 `href`）；
 *  - 按 spine 顺序 + 文档内出现顺序建「章节 → 插图列表」索引；
 *  - 每图统计字节数与文件头像素尺寸；
 *  - 包内缺失资源只标记 [EpubImageStatus.MISSING]，不抛异常，统一汇总进 [EpubImageIndex.missing]。
 *
 * 本层不做阅读页渲染、不做图片下载；渲染层后续通过 [EpubImageIndex.chapters] /
 * [EpubImageIndex.imagesOf] 取归属，再按 resolvedHref 走既有 `EpubFile.getImage` 取流。
 */
object EpubImageExtractor {

    /**
     * 从已打开的 EPUB 书籍抽取插图索引。
     *
     * @param book epublib 已解析的书籍对象；调用方负责其生命周期。
     * @return 章节归属索引；解析失败的章节以空列表占位，不抛异常。
     */
    fun extract(book: EpubBook): EpubImageIndex {
        val resources = book.resources
        val spineReferences = book.spine.spineReferences.orEmpty()
        val chapters = mutableListOf<ChapterEpubImages>()
        val missing = mutableListOf<EpubMissingImage>()

        spineReferences.forEachIndexed { chapterIndex, reference ->
            val resource = reference.resource
            if (resource == null) {
                // spine 引用缺资源：占位保留章节位，记一条缺失，不中断整书抽取。
                chapters.add(ChapterEpubImages(chapterIndex, "", null, emptyList()))
                missing.add(
                    EpubMissingImage(chapterIndex, "", -1, "", null, "spine-resource-null")
                )
                return@forEachIndexed
            }

            val chapterHref = resource.href ?: ""
            val images = mutableListOf<EpubImageRef>()
            val body = parseXhtmlBody(resource)

            if (body != null) {
                body.select("img").forEach { element ->
                    val rawSrc = element.attr("src")
                    images.add(
                        extractOne(
                            chapterIndex, chapterHref, images.size,
                            EpubImageSource.IMG, rawSrc, resources, missing,
                        )
                    )
                }
                body.select("svg image").forEach { element ->
                    val rawSrc = element.attr("xlink:href").ifBlank { element.attr("href") }
                    images.add(
                        extractOne(
                            chapterIndex, chapterHref, images.size,
                            EpubImageSource.SVG_IMAGE, rawSrc, resources, missing,
                        )
                    )
                }
            }

            chapters.add(
                ChapterEpubImages(chapterIndex, chapterHref, resource.title, images)
            )
        }

        val allRefs = chapters.flatMap { it.images }
        val found = allRefs.filter { it.status == EpubImageStatus.FOUND }
        val embedded = allRefs.filter { it.status == EpubImageStatus.EMBEDDED }
        val missingRefs = allRefs.filter { it.status == EpubImageStatus.MISSING }

        return EpubImageIndex(
            chapters = chapters,
            totalImages = allRefs.size,
            foundCount = found.size,
            missingCount = missingRefs.size,
            embeddedCount = embedded.size,
            totalBytes = found.sumOf { it.byteSize } + embedded.sumOf { it.byteSize },
            missing = missing,
        )
    }

    /** 抽取单条插图引用；缺失/内嵌同时登记进 [missing]。 */
    private fun extractOne(
        chapterIndex: Int,
        chapterHref: String,
        indexInChapter: Int,
        source: EpubImageSource,
        rawSrc: String,
        resources: Resources,
        missing: MutableList<EpubMissingImage>,
    ): EpubImageRef {
        val resolved = EpubImagePathResolver.resolve(chapterHref, rawSrc)

        when (resolved.reason) {
            "data-uri" -> {
                val (payload, mediaType) = decodeDataUri(rawSrc)
                val dimension = EpubImageHeaderReader.readDimension(payload, null, mediaType)
                val ref = EpubImageRef(
                    chapterIndex = chapterIndex,
                    chapterUrl = chapterHref,
                    indexInChapter = indexInChapter,
                    source = source,
                    rawSrc = rawSrc,
                    resolvedHref = null,
                    status = EpubImageStatus.EMBEDDED,
                    mediaType = mediaType,
                    byteSize = payload.size.toLong(),
                    pixelWidth = dimension?.width,
                    pixelHeight = dimension?.height,
                    dataUri = true,
                )
                return ref
            }

            "external-uri", "empty-src", "decode-failed" -> {
                missing.add(
                    EpubMissingImage(
                        chapterIndex = chapterIndex,
                        chapterUrl = chapterHref,
                        indexInChapter = indexInChapter,
                        rawSrc = rawSrc,
                        resolvedHref = resolved.packageHref,
                        reason = resolved.reason,
                    )
                )
                return EpubImageRef(
                    chapterIndex = chapterIndex,
                    chapterUrl = chapterHref,
                    indexInChapter = indexInChapter,
                    source = source,
                    rawSrc = rawSrc,
                    // 模型契约：MISSING 的 resolvedHref 为 null；候选包内路径只登记进 EpubMissingImage。
                    resolvedHref = null,
                    status = EpubImageStatus.MISSING,
                    mediaType = null,
                    byteSize = 0L,
                    pixelWidth = null,
                    pixelHeight = null,
                    dataUri = false,
                )
            }

            else -> {
                val hit = EpubImagePathResolver.lookup(resolved.packageHref, resources)
                if (hit == null) {
                    missing.add(
                        EpubMissingImage(
                            chapterIndex = chapterIndex,
                            chapterUrl = chapterHref,
                            indexInChapter = indexInChapter,
                            rawSrc = rawSrc,
                            resolvedHref = resolved.packageHref,
                            reason = "not-in-resources",
                        )
                    )
                    return EpubImageRef(
                        chapterIndex = chapterIndex,
                        chapterUrl = chapterHref,
                        indexInChapter = indexInChapter,
                        source = source,
                        rawSrc = rawSrc,
                        // 未命中清单即缺失：resolvedHref 按模型契约为 null（候选包内路径只登记进 EpubMissingImage）。
                        resolvedHref = null,
                        status = EpubImageStatus.MISSING,
                        mediaType = null,
                        byteSize = 0L,
                        pixelWidth = null,
                        pixelHeight = null,
                        dataUri = false,
                    )
                }

                val dimension = EpubImageHeaderReader.readDimension(hit)
                return EpubImageRef(
                    chapterIndex = chapterIndex,
                    chapterUrl = chapterHref,
                    indexInChapter = indexInChapter,
                    source = source,
                    rawSrc = rawSrc,
                    resolvedHref = hit.href,
                    status = EpubImageStatus.FOUND,
                    mediaType = hit.mediaType?.name,
                    byteSize = EpubImageHeaderReader.byteSize(hit),
                    pixelWidth = dimension?.width,
                    pixelHeight = dimension?.height,
                    dataUri = false,
                )
            }
        }
    }

    /** 解析章节 XHTML 正文；字节读取 / 解析异常返回 null，不向上抛。 */
    private fun parseXhtmlBody(resource: Resource): Element? = runCatching {
        val encoding = resource.inputEncoding
        val charset = runCatching { Charset.forName(encoding) }
            .getOrDefault(StandardCharsets.UTF_8)
        val text = String(resource.data, charset)
        Jsoup.parse(text).body()
    }.getOrNull()

    /**
     * 解析 `data:` URI。
     *
     * @return 解码后字节串与声明的 media-type（无声明为 null）。
     */
    private fun decodeDataUri(raw: String): Pair<ByteArray, String?> {
        val comma = raw.indexOf(',')
        if (comma < 0) return ByteArray(0) to null
        val header = raw.substring("data:".length, comma)
        val payload = raw.substring(comma + 1)
        val mediaType = header.substringBefore(';').ifBlank { null }
        val isBase64 = header.contains(";base64", ignoreCase = true)
        val bytes = if (isBase64) {
            runCatching { Base64.getDecoder().decode(payload) }.getOrDefault(ByteArray(0))
        } else {
            payload.toByteArray(StandardCharsets.UTF_8)
        }
        return bytes to mediaType
    }
}
