package io.legado.app.model.contentgate

/**
 * 图片字节级探针（R56）。
 *
 * 只做本地字节比较，不发网络请求、不解码位图；不新增 Gradle 依赖，魔数全部手写比较。
 * 两级口径：
 * - [inspectTransport] 传输层：非零长度；若响应带声明长度，须与实读字节数一致。
 *   加密图片在传输层可能还是密文，此层不判魔数。
 * - [inspectPayload] 落盘层：非零长度；须命中五类常见图片魔数之一。
 *
 * 识别不了的字节不在此判 Allow；是否落盘由调用方结合既有解码器口径收口。
 */
internal object ImageByteProbe {

    /** 已识别的图片格式（魔数判据见 [detectFormat]）。 */
    enum class Format(val label: String) {
        JPEG("JPEG"),
        PNG("PNG"),
        GIF("GIF"),
        WEBP("WebP"),
        AVIF("AVIF"),
    }

    /** 校验未通过原因；message 用于 Review 留痕片段。 */
    sealed class Issue {
        /** 零字节 / 空响应体。 */
        data object EmptyBody : Issue()

        /** 声明长度与实读字节数不一致（截断 / 超额下载）。 */
        data class LengthMismatch(val declared: Long, val actual: Int) : Issue()

        /** 非零但识别不出五类图片魔数（坏图 / HTML 错误页 / 截断图）。 */
        data object UnknownFormat : Issue()

        val message: String
            get() = when (this) {
                EmptyBody -> "空图片字节（零长度）"
                is LengthMismatch -> "声明长度 $declared 与实读 $actual 字节不一致"
                UnknownFormat -> "未识别图片魔数（JPEG/PNG/GIF/WebP/AVIF）"
            }
    }

    data class Inspection(
        val ok: Boolean,
        val issue: Issue?,
        val format: Format?,
    ) {
        val reason: String = issue?.message ?: "OK"
    }

    /** 传输层校验：非零 + 声明长度一致；声明长度缺失（chunked / data: 内联）时跳过长度比对。 */
    fun inspectTransport(bytes: ByteArray, declaredLength: Long?): Inspection {
        if (bytes.isEmpty()) return Inspection(ok = false, issue = Issue.EmptyBody, format = null)
        if (declaredLength != null && declaredLength >= 0 && declaredLength != bytes.size.toLong()) {
            return Inspection(
                ok = false,
                issue = Issue.LengthMismatch(declaredLength, bytes.size),
                format = null,
            )
        }
        return Inspection(ok = true, issue = null, format = null)
    }

    /** 落盘层校验：非零 + 命中五类魔数之一。 */
    fun inspectPayload(bytes: ByteArray): Inspection {
        if (bytes.isEmpty()) return Inspection(ok = false, issue = Issue.EmptyBody, format = null)
        val format = detectFormat(bytes)
            ?: return Inspection(ok = false, issue = Issue.UnknownFormat, format = null)
        return Inspection(ok = true, issue = null, format = format)
    }

    /**
     * 五类魔数判据：
     * - JPEG：`FF D8 FF`
     * - PNG：`89 50 4E 47 0D 0A 1A 0A`
     * - GIF：`GIF87a` / `GIF89a`（`47 49 46 38 37/39 61`）
     * - WebP：`RIFF` + 4 字节长度 + `WEBP`
     * - AVIF：ISO-BMFF，offset 4 为 `ftyp`，offset 8 主品牌为 `avif` / `avis`
     */
    fun detectFormat(bytes: ByteArray): Format? {
        when {
            at(bytes, 0, 0xFF, 0xD8, 0xFF) -> return Format.JPEG
            at(bytes, 0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> return Format.PNG
            at(bytes, 0, 0x47, 0x49, 0x46, 0x38, 0x37, 0x61) -> return Format.GIF
            at(bytes, 0, 0x47, 0x49, 0x46, 0x38, 0x39, 0x61) -> return Format.GIF
            at(bytes, 0, 0x52, 0x49, 0x46, 0x46) &&
                at(bytes, 8, 0x57, 0x45, 0x42, 0x50) -> return Format.WEBP
            at(bytes, 4, 0x66, 0x74, 0x79, 0x70) && (
                at(bytes, 8, 0x61, 0x76, 0x69, 0x66) ||
                    at(bytes, 8, 0x61, 0x76, 0x69, 0x73)
                ) -> return Format.AVIF
        }
        return null
    }

    private fun at(bytes: ByteArray, offset: Int, vararg sig: Int): Boolean {
        if (offset < 0 || offset + sig.size > bytes.size) return false
        for (i in sig.indices) {
            if (bytes[offset + i].toInt() and 0xFF != sig[i]) return false
        }
        return true
    }
}
