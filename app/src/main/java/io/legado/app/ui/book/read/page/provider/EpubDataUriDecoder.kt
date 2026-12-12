package io.legado.app.ui.book.read.page.provider

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Size
import io.legado.app.data.entities.Book
import io.legado.app.help.book.BookHelp
import io.legado.app.model.localBook.EpubImageHeaderReader
import java.io.File
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * `data:` 内嵌插图解码口径（X92）。
 *
 * 分工：只做字节解析 / 限尺寸采样 / 落盘复用，不触碰阅读页 UI 状态；
 * 任何解析 / 解码异常一律收口为 null，不把异常透出到章节装配层。
 *
 * X150 门禁归类：本对象是纯解码 / 加载器（后台装配协程解码后把位图交
 * [io.legado.app.model.ImageProvider] LRU 持有），文件 basename 以 `Decoder`
 * 收尾，命中 `check-gpu-contention.py` 的 Loader/Decoder/Cache/Provider/Store
 * 加载器命名豁免口径；bounds 探测 `inJustDecodeBounds=true` 不分配位图。
 *
 * 解码口径：
 *  - 形如 `data:[<mediatype>][;base64],<payload>`；无逗号、空 payload 视为非法；
 *  - 带 `;base64` 头按 Base64 解码（先剥除空白字符），否则按 URL 编码字节串还原；
 *  - 尺寸先只读文件头（[EpubImageHeaderReader]），头读不到再用 BitmapFactory bounds 兜底；
 *  - 全量解码按目标宽高算 inSampleSize，并受单边 / 像素总量上限约束，超大内嵌图先降采样再解码，避免 OOM。
 */
internal object EpubDataUriDecoder {

    /** 解码后单图像素总量上限：超出则继续抬高 inSampleSize，防止超大内嵌图撑爆内存。 */
    private const val MAX_PIXELS = 40_000_000

    /** 单边像素上限，防御极端长条 / 长图。 */
    private const val MAX_SIDE = 8192

    /** 解码结果：[bytes] 为还原后的图片字节，[mediaType] 为 URI 声明的 mime（可空）。 */
    data class Decoded(val bytes: ByteArray, val mediaType: String?)

    /** 是否为 `data:` 内嵌 URI；null 安全。 */
    fun isDataUri(src: String?): Boolean = src != null && src.startsWith("data:")

    /**
     * 解析 data URI 字节。
     * @return 解码结果；非法 / 空 payload / base64 失败返回 null，不抛异常。
     */
    fun decode(rawSrc: String): Decoded? {
        val comma = rawSrc.indexOf(',')
        if (comma <= 0) return null
        val header = rawSrc.substring("data:".length, comma)
        val payload = rawSrc.substring(comma + 1)
        if (payload.isEmpty()) return null
        val mediaType = header.substringBefore(';').ifBlank { null }
        val bytes = runCatching {
            if (header.contains(";base64", ignoreCase = true)) {
                Base64.getDecoder().decode(payload.filterNot { it.isWhitespace() })
            } else {
                URLDecoder.decode(payload, StandardCharsets.UTF_8.name())
                    .toByteArray(StandardCharsets.UTF_8)
            }
        }.getOrNull() ?: return null
        if (bytes.isEmpty()) return null
        return Decoded(bytes, mediaType)
    }

    /** 只读头取像素尺寸；头与 bounds 都读不到时返回 null，不解码全图。 */
    fun boundsSize(decoded: Decoded): Size? {
        EpubImageHeaderReader.readDimension(decoded.bytes, null, decoded.mediaType)
            ?.let { return Size(it.width, it.height) }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(decoded.bytes, 0, decoded.bytes.size, opts)
        return if (opts.outWidth > 0 && opts.outHeight > 0) {
            Size(opts.outWidth, opts.outHeight)
        } else {
            null
        }
    }

    /**
     * 限尺寸解码为 bitmap。
     *
     * 先读 bounds 取原图宽高，按 [maxWidth] / [maxHeight] 算采样率；
     * 解码后像素总量超 [MAX_PIXELS] 或单边超 [MAX_SIDE] 时倍增采样率重试；失败返回 null。
     */
    fun decodeSampled(decoded: Decoded, maxWidth: Int, maxHeight: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(decoded.bytes, 0, decoded.bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = sampleSize(bounds.outWidth, bounds.outHeight, maxWidth, maxHeight)
        while (
            (bounds.outWidth / sample) * (bounds.outHeight / sample) > MAX_PIXELS
            || bounds.outWidth / sample > MAX_SIDE
            || bounds.outHeight / sample > MAX_SIDE
        ) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return runCatching {
            BitmapFactory.decodeByteArray(decoded.bytes, 0, decoded.bytes.size, opts)
        }.getOrNull()
    }

    /**
     * 字节落盘到既有书图缓存目录；缓存已存在不重复写盘。
     * @return 缓存文件；落盘异常返回 null。
     */
    fun persist(book: Book, rawSrc: String, bytes: ByteArray): File? = runCatching {
        val file = BookHelp.getImage(book, rawSrc)
        if (!file.exists()) BookHelp.writeImage(book, rawSrc, bytes)
        file
    }.getOrNull()

    /** 与既有 BitmapUtils 同口径：按请求宽高取采样率，缺省返回 1。 */
    private fun sampleSize(imageWidth: Int, imageHeight: Int, width: Int?, height: Int?): Int {
        val wRatio = width?.takeIf { it > 0 }?.let { imageWidth / it } ?: -1
        val hRatio = height?.takeIf { it > 0 }?.let { imageHeight / it } ?: -1
        return when {
            wRatio > 1 && hRatio > 1 -> maxOf(wRatio, hRatio)
            wRatio > 1 -> wRatio
            hRatio > 1 -> hRatio
            else -> 1
        }
    }
}
