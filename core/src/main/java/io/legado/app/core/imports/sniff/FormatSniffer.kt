package io.legado.app.core.imports.sniff

/**
 * 格式嗅探器：按扩展名 + 内容首字节特征归一到 [FormatKind]，纯 JVM 纯函数，不读文件、不抛异常。
 *
 * 口径：
 * 1. 扩展名先归一（去点、小写），扩展名表见 [extKind]；
 * 2. 首字节魔数表见 [magicKind]，越界访问一律先判长度，短头/空头不崩溃；
 * 3. 双路一致 → 印证；双路冲突 → 内容魔数优先（字节不会说谎，扩展名可被随意改）；
 * 4. 只命中一路 → 按命中路给结论；两路都不中 → [SniffResult.Unknown] 并留原因。
 */
object FormatSniffer {

    /**
     * 嗅探一条导入记录。
     *
     * @param ext 扩展名（可带点、可空）；null/空白走缺扩展名分支。
     * @param head 文件头字节（可取前 N 字节）；null/空数组走缺头字节分支。
     */
    fun sniff(ext: String?, head: ByteArray?): SniffResult {
        val extHit = extKind(ext)
        val magicHit = magicKind(head)
        val notes = mutableListOf<SniffNote>()
        val reasons = mutableListOf<String>()

        // 缺扩展名 / 缺头字节：先记账，不中断，后续结论基于可用路数给。
        if (ext.isNullOrBlank()) {
            notes += SniffNote.NoExtension
            reasons += "扩展名缺失"
        }
        if (head == null || head.isEmpty()) {
            notes += SniffNote.NoHeadBytes
            reasons += "文件头字节缺失"
        }

        return when {
            // 双命中且一致：两路互相印证，结论最稳。
            extHit != FormatKind.UNKNOWN && magicHit != FormatKind.UNKNOWN && extHit == magicHit -> {
                notes += listOf(SniffNote.ExtMatched, SniffNote.MagicMatched, SniffNote.ExtMagicConsistent)
                SniffResult.Known(
                    kind = extHit,
                    byExtension = true,
                    byMagic = true,
                    notes = notes.toList(),
                    reason = "扩展名与首字节魔数一致指向 ${extHit.name}",
                )
            }
            // 双命中冲突：魔数优先；留冲突痕，供上层复核是否被改了后缀。
            extHit != FormatKind.UNKNOWN && magicHit != FormatKind.UNKNOWN && extHit != magicHit -> {
                notes += listOf(SniffNote.ExtMatched, SniffNote.MagicMatched, SniffNote.ExtMagicConflict)
                SniffResult.Known(
                    kind = magicHit,
                    byExtension = false,
                    byMagic = true,
                    notes = notes.toList(),
                    reason = "扩展名 ${extHit.name} 与魔数 ${magicHit.name} 冲突，按内容魔数判为 ${magicHit.name}",
                )
            }
            // 仅魔数命中：扩展名缺或对不上，以内容为准。
            magicHit != FormatKind.UNKNOWN -> {
                notes += SniffNote.MagicMatched
                SniffResult.Known(
                    kind = magicHit,
                    byExtension = false,
                    byMagic = true,
                    notes = notes.toList(),
                    reason = "首字节魔数指向 ${magicHit.name}",
                )
            }
            // 仅扩展名命中：头字节缺或未识别，退而依扩展名。
            extHit != FormatKind.UNKNOWN -> {
                notes += SniffNote.ExtMatched
                SniffResult.Known(
                    kind = extHit,
                    byExtension = true,
                    byMagic = false,
                    notes = notes.toList(),
                    reason = "仅扩展名指向 ${extHit.name}，头字节未提供或未识别",
                )
            }
            // 两路皆不中：兜底 UNKNOWN；原因至少有一条，禁止空理由。
            else -> {
                notes += SniffNote.UnknownMagic
                if (reasons.none { it.contains("魔数") }) reasons += "首字节魔数未识别"
                SniffResult.Unknown(reasons = reasons.toList(), notes = notes.toList())
            }
        }
    }

    /** 扩展名归一到格式；空串/未知扩展名回 UNKNOWN，不猜。 */
    private fun extKind(ext: String?): FormatKind {
        val e = ext?.trim()?.lowercase()?.removePrefix(".").orEmpty()
        if (e.isEmpty()) return FormatKind.UNKNOWN
        return when (e) {
            "txt" -> FormatKind.TXT
            "epub" -> FormatKind.EPUB
            "pdf" -> FormatKind.PDF
            "mobi" -> FormatKind.MOBI
            "azw3", "azw" -> FormatKind.AZW3
            else -> FormatKind.UNKNOWN
        }
    }

    /** 首字节魔数识别；短头先判长度再取字节，越界即回 UNKNOWN，不抛下标异常。 */
    private fun magicKind(head: ByteArray?): FormatKind {
        if (head == null || head.isEmpty()) return FormatKind.UNKNOWN
        // PDF：头 5 字节固定 "%PDF-"。
        if (head.size >= 5 && head[0] == 0x25.toByte() && head[1] == 0x50.toByte() &&
            head[2] == 0x44.toByte() && head[3] == 0x46.toByte() && head[4] == 0x2D.toByte()
        ) return FormatKind.PDF
        // EPUB：zip 本地文件头 PK\x03\x04。
        if (head.size >= 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() &&
            head[2] == 0x03.toByte() && head[3] == 0x04.toByte()
        ) return FormatKind.EPUB
        // MOBI：PalmDOC 头部偏移 60 起 4 字节 "MOBI"。
        if (head.size >= 64 && head[60] == 0x4D.toByte() && head[61] == 0x4F.toByte() &&
            head[62] == 0x42.toByte() && head[63] == 0x49.toByte()
        ) return FormatKind.MOBI
        return FormatKind.UNKNOWN
    }
}
