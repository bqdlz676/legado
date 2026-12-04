package io.legado.app.core.a2.zipx2

/** 一条魔数签名：[label] 为类型名，[suffix] 为该类型期望的后缀，[bytes] 为文件头前缀。 */
data class MagicSignature(
    val label: String,
    val suffix: String,
    val bytes: List<Int>,
)

/**
 * 魔数登记表。后缀可被伪造或改错，文件头字节才是内容自证；
 * 判定一律以魔数为准，后缀只作旁证。表内只收本阅读器会落盘的常见二进制类型。
 */
object MagicRegistry {

    val signatures: List<MagicSignature> = listOf(
        MagicSignature("PNG", "png", listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)),
        MagicSignature("JPEG", "jpg", listOf(0xFF, 0xD8, 0xFF)),
        MagicSignature("GIF", "gif", listOf(0x47, 0x49, 0x46, 0x38)),
        MagicSignature("ZIP", "zip", listOf(0x50, 0x4B, 0x03, 0x04)),
        MagicSignature("PDF", "pdf", listOf(0x25, 0x50, 0x44, 0x46)),
    )

    /** 后缀别名：同一类型的不同写法视为一致，避免别名误报 mismatch。 */
    private val suffixAliases: Map<String, String> = mapOf("jpeg" to "jpg", "jpe" to "jpg")

    /** 按文件头前缀匹配签名；字节不足或都不命中返 null，不凭后缀补判。 */
    fun matchMagic(bytes: List<Int>?): MagicSignature? {
        if (bytes == null || bytes.isEmpty()) return null
        for (signature in signatures) {
            val prefix = signature.bytes
            if (bytes.size >= prefix.size && prefix.indices.all { prefix[it] == bytes[it] }) {
                return signature
            }
        }
        return null
    }

    /** 取路径末段后缀，小写无点；无后缀返空串。 */
    fun suffixOf(path: String): String {
        val name = path.substringAfterLast('/').substringAfterLast('\\')
        val dot = name.lastIndexOf('.')
        if (dot < 0 || dot == name.length - 1) return ""
        return name.substring(dot + 1).lowercase()
    }

    /** 归一后缀别名，供一致性比对。 */
    fun normalizeSuffix(suffix: String): String = suffixAliases[suffix] ?: suffix
}

/**
 * 选取结果。[matched] 表示魔数命中；[mismatch] 表示后缀与魔数指向的类型不一致。
 * [decidedSuffix] 是魔数为准后的结论后缀：魔数存在取魔数后缀，否则退回路径后缀。
 */
data class PickedEntry(
    val entry: ZipEntry,
    val magicLabel: String?,
    val suffix: String,
    val mismatch: Boolean,
    val matched: Boolean,
    val decidedSuffix: String,
)

/**
 * 双校验选取：后缀与字节魔数同时看，结论以魔数为准。
 * 为什么不独信后缀：重命名即可改后缀，而文件头随内容一起被打包，伪造成本高；
 * 二者冲突时标 [PickedEntry.mismatch] 留痕，但仍按魔数结论走，不中断选取。
 */
object EntryPicker {

    /** 核对单条目：[bytes] 为条目文件头字节（可空，空则只留旁证不判命中）。 */
    fun pick(entry: ZipEntry, bytes: List<Int>?): PickedEntry {
        val magic = MagicRegistry.matchMagic(bytes)
        val suffix = MagicRegistry.suffixOf(entry.path)
        val normalizedSuffix = MagicRegistry.normalizeSuffix(suffix)
        val mismatch = magic != null &&
            suffix.isNotEmpty() &&
            normalizedSuffix != MagicRegistry.normalizeSuffix(magic.suffix)
        val decided = magic?.suffix ?: suffix
        return PickedEntry(
            entry = entry,
            magicLabel = magic?.label,
            suffix = suffix,
            mismatch = mismatch,
            matched = magic != null,
            decidedSuffix = decided,
        )
    }

    /** 批量核对：[bytesByPath] 按条目路径给文件头字节；缺头的条目魔数侧不命中。 */
    fun pickAll(entries: List<ZipEntry>, bytesByPath: Map<String, List<Int>?>): List<PickedEntry> =
        entries.map { pick(it, bytesByPath[it.path]) }
}
