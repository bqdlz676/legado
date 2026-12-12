package io.legado.app.ui.book.read.page.provider

import android.util.Size
import io.legado.app.data.entities.Book
import io.legado.app.model.localBook.EpubFile
import io.legado.app.model.localBook.EpubImageCacheResult
import io.legado.app.model.localBook.EpubImageIndex
import io.legado.app.model.localBook.EpubImageIndexResult
import io.legado.app.model.localBook.EpubImageRef
import io.legado.app.model.localBook.EpubImageStatus
import io.legado.app.utils.BitmapUtils
import io.legado.app.utils.SvgUtils
import java.io.File

/**
 * EPUB 插图索引装配 / 章节对齐 / 取流缓存桥（X88）。
 *
 * 分工（只读调用 `model/localBook/`，不在本层解析包体）：
 *  - [loadChapter] 经 `EpubFile.getEpubImageIndex` 取整书插图索引，按章节 URL 对齐到本章；
 *  - [prepare] 对单条索引引用走 `EpubFile.cacheEpubImage` 真落盘缓存，命中既有缓存不重复解压、
 *    不重复写盘；失败 / 缺失 / 内嵌一律收口到 [PreparedImage.Placeholder]，由排版层画可读占位；
 *  - 非 EPUB、书文件缺失、索引解压解析失败三类边界各自分派，不把异常透出到阅读页装配层。
 */
internal object EpubImageBridge {

    /** 本章插图对齐结果（装配态）。 */
    sealed interface ChapterImages {
        /** 索引就绪，[images] 为本章归属插图，按文档内出现顺序排列。 */
        data class Ready(val images: List<EpubImageRef>) : ChapterImages

        /** 非 EPUB：本层不接管，既有正文流保持不变。 */
        data object NotEpub : ChapterImages

        /** 索引不可用（书文件缺失 / 解压解析失败）：降级为既有正文流，不抛异常。 */
        data class Unavailable(val reason: String) : ChapterImages
    }

    /** 单条插图取流 / 落盘准备结果。 */
    sealed interface PreparedImage {
        /** 已落盘可解码；[cacheFile] 为既有图片缓存文件，[size] 取文件头像素尺寸（可能为 null）。 */
        data class Ready(
            val ref: EpubImageRef,
            val cacheFile: File,
            val size: Size?,
        ) : PreparedImage

        /** 不可渲染：[reason] 为可读原因；占位行由排版层绘制。 */
        data class Placeholder(val ref: EpubImageRef, val reason: String) : PreparedImage
    }

    /**
     * 取本章插图索引并对齐章节。
     *
     * 入口内部已按 `bookUrl` 单槽复用索引缓存；本层再包一层 `runCatching` 兜底，
     * 任何未预期异常都收口为 [ChapterImages.Unavailable]，不炸阅读页。
     */
    fun loadChapter(book: Book, chapterUrl: String): ChapterImages {
        val result = runCatching { EpubFile.getEpubImageIndex(book) }.getOrElse {
            return ChapterImages.Unavailable(it.localizedMessage ?: it.javaClass.simpleName)
        }
        return when (result) {
            is EpubImageIndexResult.Ready -> ChapterImages.Ready(align(result.index, chapterUrl))
            EpubImageIndexResult.NotEpub -> ChapterImages.NotEpub
            is EpubImageIndexResult.BookMissing ->
                ChapterImages.Unavailable("书籍文件缺失：${result.cause?.localizedMessage ?: "未知"}")
            is EpubImageIndexResult.ReadFailed ->
                ChapterImages.Unavailable("插图索引解析失败：${result.cause?.localizedMessage ?: "未知"}")
        }
    }

    /** 章节 URL 去 fragment 后与索引章节归属对齐；匹配不到回落空表，不抛异常。 */
    private fun align(index: EpubImageIndex, chapterUrl: String): List<EpubImageRef> {
        val normalized = chapterUrl.substringBeforeLast("#")
        val chapter = index.chapters.firstOrNull { it.chapterUrl == normalized }
            ?: index.chapters.firstOrNull { it.chapterUrl.substringBeforeLast("#") == normalized }
        return chapter?.images.orEmpty()
    }

    /**
     * 准备单条索引插图。
     *
     * 口径（X92）：
     *  - [EpubImageStatus.MISSING]：包内资源未命中，直接可读占位；
     *  - [EpubImageStatus.EMBEDDED]：`data:` 内嵌 URI 走 [EpubDataUriDecoder] 真解码，
     *    字节落盘到既有书图缓存，头尺寸回填后再交排版；解码失败 / 落盘失败收口占位；
     *  - [EpubImageStatus.FOUND]：经 `cacheEpubImage` 落盘；索引头尺寸缺失时从缓存文件头
     *    回填真实尺寸（位图头 → SVG 兜底），避免排版按 null 尺寸错位。
     *
     * 落盘文件存在且字节数 > 0 才记 [PreparedImage.Ready]；未命中 / 流空 / 落盘无字节 / 异常
     * 一律 [PreparedImage.Placeholder]，不返回空 bitmap、不留白块。
     */
    suspend fun prepare(book: Book, ref: EpubImageRef): PreparedImage {
        when (ref.status) {
            EpubImageStatus.MISSING ->
                return PreparedImage.Placeholder(ref, "插图缺失：包内资源未命中")
            EpubImageStatus.EMBEDDED -> return prepareEmbedded(book, ref)
            EpubImageStatus.FOUND -> Unit
        }
        val href = ref.resolvedHref ?: return PreparedImage.Placeholder(ref, "插图地址为空")
        val cached = runCatching { EpubFile.cacheEpubImage(book, href) }.getOrElse {
            return PreparedImage.Placeholder(
                ref,
                "插图缓存失败：${it.localizedMessage ?: "未知"}",
            )
        }
        return when (cached) {
            is EpubImageCacheResult.Cached -> PreparedImage.Ready(
                ref,
                cached.file,
                size = resolveSize(ref, cached.file),
            )
            EpubImageCacheResult.NotFound ->
                PreparedImage.Placeholder(ref, "插图未落盘：资源未命中或流为空")
        }
    }

    /**
     * 内嵌 `data:` 插图：解码字节 → 读头尺寸 → 落盘复用。
     * 解码 / 落盘任一环失败收口 [PreparedImage.Placeholder]，不抛异常。
     */
    private fun prepareEmbedded(book: Book, ref: EpubImageRef): PreparedImage {
        val decoded = EpubDataUriDecoder.decode(ref.rawSrc)
            ?: return PreparedImage.Placeholder(ref, "内嵌插图解码失败：data URI 非法或为空")
        val size = EpubDataUriDecoder.boundsSize(decoded)
        val file = EpubDataUriDecoder.persist(book, ref.rawSrc, decoded.bytes)
            ?: return PreparedImage.Placeholder(ref, "内嵌插图落盘失败：图片缓存不可写")
        return PreparedImage.Ready(ref, file, size)
    }

    /**
     * 尺寸回填：优先取索引头记录的宽高；索引头为 null（读不到 / 格式未识别）时，
     * 从已落盘缓存文件头回填真实像素尺寸，位图头读不到再按 SVG 兜底；仍读不到返回 null，
     * 交排版层走占位，避免按 0 / null 尺寸排错位。
     */
    private fun resolveSize(ref: EpubImageRef, file: File): Size? {
        ref.pixelWidth?.let { w ->
            ref.pixelHeight?.let { h -> return Size(w, h) }
        }
        return runCatching { BitmapUtils.getImageSize(file.absolutePath) }.getOrNull()
            ?: runCatching { SvgUtils.getSize(file.absolutePath) }.getOrNull()
    }
}
