package io.legado.app.model.localBook

import me.ag2s.epublib.domain.Resource
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * 插图文件头读取器（X73）。
 *
 * 口径：只读文件头字节判断格式与像素尺寸，**不解码全图**（不经过 BitmapFactory / 不做像素级解码）。
 * 支持 PNG / JPEG / GIF / BMP / WebP(VP8X、VP8L) / SVG；读不到尺寸时返回 null，不抛异常。
 * 字节数取资源入口尺寸（懒加载资源取 zip entry 缓存大小，已加载取 data 长度），不强制全量解压。
 */
internal object EpubImageHeaderReader {

    /** 头读取上限：足够覆盖各格式尺寸字段，避免大图全量入内存。 */
    private const val HEAD_CAPACITY = 64 * 1024

    /** 像素尺寸；宽高读不到时整体为 null。 */
    data class Dimension(val width: Int, val height: Int)

    /**
     * 读取资源尺寸。
     *
     * @return 解析成功的 [Dimension]；格式不识别 / 头读取失败 / 尺寸字段缺失返回 null。
     */
    fun readDimension(resource: Resource): Dimension? {
        val head = readHead(resource) ?: return null
        return readDimension(head, resource.href, resource.mediaType?.name)
    }

    /**
     * 按头部字节解析尺寸（供 `data:` 内嵌字节复用，避免再走资源流）。
     *
     * @param head 头部字节。
     * @param href 资源 href（可空，用于按扩展名兜底判 SVG）。
     * @param mediaType 资源 media-type（可空）。
     */
    fun readDimension(head: ByteArray, href: String?, mediaType: String?): Dimension? {
        return when {
            isPng(head) -> pngDimension(head)
            isJpeg(head) -> jpegDimension(head)
            isGif(head) -> gifDimension(head)
            isBmp(head) -> bmpDimension(head)
            isWebp(head) -> webpDimension(head)
            isSvg(href.orEmpty(), mediaType.orEmpty(), head) -> svgDimension(head)
            else -> null
        }
    }

    /** 资源字节数；读取异常返回 0。 */
    fun byteSize(resource: Resource): Long = runCatching { resource.size }.getOrDefault(0L)

    /** 只读头部字节；流异常返回 null，不向上抛。 */
    private fun readHead(resource: Resource): ByteArray? = runCatching {
        resource.inputStream.use { input: InputStream ->
            val buffer = ByteArray(4096)
            val out = ByteArrayOutputStream()
            var remaining = HEAD_CAPACITY
            while (remaining > 0) {
                val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                if (read <= 0) break
                out.write(buffer, 0, read)
                remaining -= read
            }
            out.toByteArray()
        }
    }.getOrNull()

    private fun isPng(b: ByteArray): Boolean = b.size >= 8 &&
        b[0] == 0x89.toByte() && b[1] == 0x50.toByte() && b[2] == 0x4E.toByte() && b[3] == 0x47.toByte()

    private fun isJpeg(b: ByteArray): Boolean = b.size >= 3 &&
        b[0] == 0xFF.toByte() && b[1] == 0xD8.toByte() && b[2] == 0xFF.toByte()

    private fun isGif(b: ByteArray): Boolean = b.size >= 6 &&
        b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() &&
        b[3] == '8'.code.toByte() && (b[4] == '7'.code.toByte() || b[4] == '9'.code.toByte()) &&
        b[5] == 'a'.code.toByte()

    private fun isBmp(b: ByteArray): Boolean = b.size >= 2 &&
        b[0] == 'B'.code.toByte() && b[1] == 'M'.code.toByte()

    private fun isWebp(b: ByteArray): Boolean = b.size >= 12 &&
        b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() &&
        b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte() &&
        b[8] == 'W'.code.toByte() && b[9] == 'E'.code.toByte() &&
        b[10] == 'B'.code.toByte() && b[11] == 'P'.code.toByte()

    private fun isSvg(href: String, mediaType: String, head: ByteArray): Boolean {
        if (href.endsWith(".svg", ignoreCase = true)) return true
        if (mediaType.contains("svg", ignoreCase = true)) return true
        // 未标类型时，头文本含 `<svg` 标签也按 SVG 兜底识别。
        val text = head.decodeToString(0, minOf(head.size, 512), false)
        return text.contains("<svg", ignoreCase = true)
    }

    // ---- PNG：IHDR 宽高为大端 32 位，偏移 16 / 20 ----

    private fun pngDimension(b: ByteArray): Dimension? {
        if (b.size < 24) return null
        return Dimension(u32be(b, 16), u32be(b, 20))
    }

    // ---- JPEG：遍历标记段，定位 SOF 段读高宽 ----

    private fun jpegDimension(b: ByteArray): Dimension? {
        var i = 2
        while (i + 1 < b.size) {
            if (b[i].toInt() and 0xFF != 0xFF) {
                i++
                continue
            }
            var marker = b[i + 1].toInt() and 0xFF
            while (marker == 0xFF && i + 2 < b.size) {
                i++
                marker = b[i + 1].toInt() and 0xFF
            }
            // SOF0/2/3/5/6/7/9/10/11/13/14/15；排除 DHT(C4) / DAC(C8) / COM(FE) 等非帧段。
            val isSof = marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC
            if (isSof) {
                if (i + 9 >= b.size) return null
                val height = u16be(b, i + 5)
                val width = u16be(b, i + 7)
                if (width <= 0 || height <= 0) return null
                return Dimension(width, height)
            }
            // SOI / EOI / RSTn 无长度段；其余段按段长跳过。
            if (marker == 0xD8 || marker == 0xD9 || marker in 0xD0..0xD7) {
                i += 2
                continue
            }
            if (i + 3 >= b.size) return null
            val length = u16be(b, i + 2)
            if (length < 2) return null
            i += length
        }
        return null
    }

    // ---- GIF：逻辑屏幕描述符，宽高为小端 16 位，偏移 6 / 8 ----

    private fun gifDimension(b: ByteArray): Dimension? {
        if (b.size < 10) return null
        return Dimension(u16le(b, 6), u16le(b, 8))
    }

    // ---- BMP：信息头宽高为小端 32 位有符号，偏移 18 / 22（顶向下高度为负，取绝对值） ----

    private fun bmpDimension(b: ByteArray): Dimension? {
        if (b.size < 26) return null
        val width = i32le(b, 18)
        val height = kotlin.math.abs(i32le(b, 22))
        if (width <= 0 || height <= 0) return null
        return Dimension(width, height)
    }

    // ---- WebP：VP8X / VP8L 头解析；纯 VP8 损失流尺寸字段藏在比特流内，本层不强解，返回 null ----

    private fun webpDimension(b: ByteArray): Dimension? {
        if (b.size < 16) return null
        val chunk = String(b, 12, 4, Charsets.US_ASCII)
        when (chunk) {
            "VP8X" -> {
                if (b.size < 30) return null
                val width = u24le(b, 24) + 1
                val height = u24le(b, 27) + 1
                return Dimension(width, height)
            }
            "VP8L" -> {
                if (b.size < 25) return null
                // VP8L 负载从偏移 20 起：低 14 位为 width-1，接下来 14 位为 height-1。
                val bits = u32le(b, 20)
                val width = (bits and 0x3FFF) + 1
                val height = ((bits shr 14) and 0x3FFF) + 1
                return Dimension(width, height)
            }
            else -> return null
        }
    }

    // ---- SVG：从根标签 width/height 属性取值，缺失时回退 viewBox 宽高 ----

    private fun svgDimension(b: ByteArray): Dimension? {
        val text = b.decodeToString(0, minOf(b.size, 4096), false)
        val rootTag = Regex("<svg\\b[^>]*>", RegexOption.IGNORE_CASE).find(text)?.value ?: return null
        val width = svgLength(rootTag, "width")
        val height = svgLength(rootTag, "height")
        if (width != null && height != null) return Dimension(width, height)

        val viewBox = Regex("""viewBox\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
            .find(rootTag)?.groupValues?.get(1)?.trim()
        if (!viewBox.isNullOrBlank()) {
            val parts = viewBox.split(Regex("""[\s,]+""")).filter { it.isNotEmpty() }
            if (parts.size >= 4) {
                val vbWidth = parts[2].toFloatOrNull()?.toInt()
                val vbHeight = parts[3].toFloatOrNull()?.toInt()
                if (vbWidth != null && vbHeight != null && vbWidth > 0 && vbHeight > 0) {
                    return Dimension(vbWidth, vbHeight)
                }
            }
        }
        return if (width != null && height != null) Dimension(width, height) else null
    }

    private fun svgLength(tag: String, attr: String): Int? {
        val value = Regex("""$attr\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
            .find(tag)?.groupValues?.get(1) ?: return null
        val numeric = value.trim().removeSuffix("px").removeSuffix("pt").removeSuffix("em")
            .removeSuffix("rem").removeSuffix("%").trim()
        return numeric.toFloatOrNull()?.takeIf { it > 0 }?.toInt()
    }

    private fun u16be(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun u32be(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)

    private fun u16le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8)

    private fun u24le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16)

    private fun u32le(b: ByteArray, off: Int): Int =
        (b[off].toInt() and 0xFF) or ((b[off + 1].toInt() and 0xFF) shl 8) or
            ((b[off + 2].toInt() and 0xFF) shl 16) or ((b[off + 3].toInt() and 0xFF) shl 24)

    private fun i32le(b: ByteArray, off: Int): Int = u32le(b, off)
}
