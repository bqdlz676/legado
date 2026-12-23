package io.legado.app.model.localBook

import java.io.File

/**
 * EPUB 插图索引取书委托结果（X83）。
 *
 * 与 [EpubFile] companion 入口配套：入口不抛异常，失败态一律收口到下面的密封分支，
 * 调用方按分支分派，不允许把异常透出到阅读页装配层。
 */
sealed interface EpubImageIndexResult {

    /** 索引就绪，可按章节经 [EpubImageIndex.imagesOf] 取插图引用。 */
    data class Ready(val index: EpubImageIndex) : EpubImageIndexResult

    /** 非本地 EPUB（类型 / 扩展名判定不通过），本层不处理。 */
    data object NotEpub : EpubImageIndexResult

    /** 本地书籍文件不存在，或文件描述符无法打开。 */
    data class BookMissing(val cause: Throwable?) : EpubImageIndexResult

    /** EPUB 解压 / 解析失败（包损坏、格式非法等）。 */
    data class ReadFailed(val cause: Throwable?) : EpubImageIndexResult
}

/**
 * 插图落盘缓存结果（X83）。
 *
 * 经既有 `ImageProvider.cacheImage` 链路把包内图片写入 `book_cache/<书目录>/images`；
 * 包内未命中或流为空时收口到 [NotFound]，不抛异常。
 */
sealed interface EpubImageCacheResult {

    /** 已落盘到既有图片缓存目录，[file] 为缓存文件。 */
    data class Cached(val file: File) : EpubImageCacheResult

    /** 包内未命中 / 流为空 / 落盘无字节。 */
    data object NotFound : EpubImageCacheResult
}
