package io.legado.app.ui.export

/**
 * 导出文件名去重与后缀序号裁决器：纯函数、零平台依赖，只做校验、扩展名切分与重名避让。
 *
 * 为什么存在：导出落盘前，接线层需要一个「已占名集合 + 期望名 → 确定裁决」的无状态挂点；
 * 重名时按 `(n)` 追加序号且取最小可用值，大小写不敏感判重，无扩展名 / 多段扩展名正确
 * 切分，非法字符整名拒绝。本器不读文件系统、不读时钟、不抛运行时异常，同一输入两次
 * 裁决逐字段一致（幂等）。
 *
 * 口径冻结：
 * - 扩展名取最后一个点之后的段：`archive.tar.gz` → 主干 `archive.tar`、扩展 `gz`；
 *   前导点开头的点文件（`.gitignore`）不切扩展名；尾点（`report.`）扩展名为空。
 * - 判重同时比全名与主干：已占名中存在同主干条目（无论扩展名）即视为占用，避免
 *   `报告.txt` 占住前缀后 `报告.docx` 与之并存产生歧义。
 * - 非法字符拒绝而非替换：与清洗规整器（`core/export/ExportPlanner`）分工不同，本器
 *   只裁决能不能用，不产出规整名。
 */
object ExportNameResolver {

    /**
     * 重名避让序号上限（兜底：规格未单列；与 `core/export/ExportPlanner.MAX_SEGMENT_COUNT`
     * 的 9999 同量级，序号到顶整次拒绝，不无限递增）。
     */
    const val MAX_SUFFIX: Int = 9999

    /**
     * 扩展名段长度上限（兜底：规格未单列；常见扩展名 3–4 位，留余量到 16，超长整名拒绝）。
     */
    const val MAX_EXTENSION_LENGTH: Int = 16

    /** 重名段后缀格式；`%d` 为序号，首个同名文件不加后缀。 */
    private const val SUFFIX_FORMAT: String = "(%d)"

    /** 文件系统非法字符：Windows / FAT32 / NTFS / Android 存储语义下禁用或具特殊含义。 */
    private val ILLEGAL_CHAR_REGEX = Regex("""[\\/:*?"<>|]""")

    /** 控制符码位判定：0–31 与 127 一律非法，不进入文件名。 */
    private fun isControlCode(code: Int): Boolean = code <= 31 || code == 127

    /**
     * 按已占名集合裁决期望文件名（主入口，纯函数）。
     *
     * 校验顺序：占用表畸形闸 → 空名闸 → 非法字符闸 → 扩展名超长闸 → 重名避让。
     *
     * @param occupied 已落盘 / 已占用文件名集合；条目大小写与首尾空白在判重时归一。
     * @param desired 期望文件名原文。
     * @return [ExportNameVerdict.Available] 或五类封闭失败分支；禁 null。
     */
    fun resolve(occupied: Set<String>, desired: String): ExportNameVerdict {
        val blankOccupied = occupied.firstOrNull { it.isBlank() }
        if (blankOccupied != null) {
            return ExportNameVerdict.OccupiedInvalid(
                "已占名集合含空串或纯空白条目，占用表畸形，整次裁决拒绝"
            )
        }

        val trimmed = desired.trim()
        if (trimmed.isEmpty()) {
            return ExportNameVerdict.EmptyName("期望名为空或纯空白，无法产出可用文件名")
        }

        val illegalHit = ILLEGAL_CHAR_REGEX.find(trimmed)
        val controlHit = trimmed.firstOrNull { isControlCode(it.code) }
        if (illegalHit != null || controlHit != null) {
            return ExportNameVerdict.IllegalCharacter(
                "期望名含文件系统非法字符或控制符，整名拒绝，不做字符替换"
            )
        }

        val parts = splitParts(trimmed)
        if (parts.extension.length > MAX_EXTENSION_LENGTH) {
            return ExportNameVerdict.ExtensionTooLong(
                "扩展名长度 ${parts.extension.length} 超过上限 $MAX_EXTENSION_LENGTH"
            )
        }

        val occupiedFull = occupied.map { it.trim().lowercase() }.toSet()
        val occupiedStems = occupied.mapNotNull { stemOf(it) }.map { it.lowercase() }.toSet()

        if (!collides(parts, occupiedFull, occupiedStems)) {
            return ExportNameVerdict.Available(
                fullName = compose(parts),
                parts = parts,
                suffixNo = 1,
            )
        }

        for (suffixNo in 2..MAX_SUFFIX) {
            val candidate = parts.copy(stem = parts.stem + SUFFIX_FORMAT.format(suffixNo))
            if (!collides(candidate, occupiedFull, occupiedStems)) {
                // parts 回见原始切分（主干不带序号）；序号只落在落盘全名 fullName 上。
                return ExportNameVerdict.Available(
                    fullName = compose(candidate),
                    parts = parts,
                    suffixNo = suffixNo,
                )
            }
        }

        return ExportNameVerdict.SuffixExhausted(
            "序号 2 到 $MAX_SUFFIX 全部被占用，无可避让序号"
        )
    }

    /** 切分主干与扩展名：最后一个点之后为扩展；前导点（点文件）与无点均视为无扩展名。 */
    private fun splitParts(name: String): ExportNameParts {
        val dotIndex = name.lastIndexOf('.')
        if (dotIndex <= 0) {
            return ExportNameParts(stem = name, extension = "")
        }
        return ExportNameParts(
            stem = name.substring(0, dotIndex),
            extension = name.substring(dotIndex + 1),
        )
    }

    /** 取已占条目的主干，供主干级占用判定；返回空串表示条目无可识别主干。 */
    private fun stemOf(name: String): String? {
        val dotIndex = name.lastIndexOf('.')
        val stem = if (dotIndex <= 0) name.trim() else name.substring(0, dotIndex).trim()
        return stem.ifEmpty { null }
    }

    /** 碰撞判定：全名归一命中，或主干归一命中，均视为已占用。 */
    private fun collides(
        parts: ExportNameParts,
        occupiedFull: Set<String>,
        occupiedStems: Set<String>,
    ): Boolean {
        val full = compose(parts).lowercase()
        return full in occupiedFull || parts.stem.lowercase() in occupiedStems
    }

    /** 拼回落盘全名：无扩展名时只取主干，有扩展名时主干与扩展以点连接。 */
    private fun compose(parts: ExportNameParts): String {
        if (parts.extension.isEmpty()) {
            return parts.stem
        }
        return "${parts.stem}.${parts.extension}"
    }
}
