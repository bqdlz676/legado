package io.legado.app.core.a2.csv2

/**
 * 分隔文本解析内核（纯计算）。
 *
 * 职责边界：只吃 `String` / `List<String>`，不读文件、不接 IO、不持线程；
 * 覆盖引号转义、字段内换行、列数不齐补齐、首行表头判定。
 * 字符编码、BOM 剥离归上层导入件，本件假定输入已是可解码字符串。
 */
object CsvParser2 {

    /** 数值判定：可选负号 + 整数 / 小数，供表头启发式使用。 */
    internal fun isNumeric(value: String): Boolean {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return false
        var i = 0
        if (trimmed[0] == '-') i = 1
        var dotSeen = false
        var digitSeen = false
        while (i < trimmed.length) {
            val ch = trimmed[i]
            when {
                ch.isDigit() -> digitSeen = true
                ch == '.' && !dotSeen -> dotSeen = true
                else -> return false
            }
            i++
        }
        return digitSeen
    }

    /**
     * 解析整篇分隔文本。
     *
     * @param document 原文（可含 `\n` / `\r\n` 记录分隔与字段内换行）
     * @param delimiter 字段分隔符，默认逗号
     * @return 文档回执；引号未闭合的记录记 INVALID，其余字段照常保留
     */
    fun parse(document: String, delimiter: Char = ','): CsvDoc2 {
        if (document.isBlank()) {
            return CsvDoc2(emptyList(), null, false, delimiter, 0, Mark2.INVALID)
        }

        val rawRecords = mutableListOf<MutableList<Pair<String, Boolean>>>()
        var fields = mutableListOf<Pair<String, Boolean>>()
        val field = StringBuilder()
        var inQuote = false
        var fieldQuoted = false
        var unterminated = false
        var i = 0

        fun endField() {
            fields.add(field.toString() to fieldQuoted)
            field.clear()
            fieldQuoted = false
        }

        fun endRecord() {
            endField()
            rawRecords.add(fields)
            fields = mutableListOf()
        }

        while (i < document.length) {
            val ch = document[i]
            if (inQuote) {
                if (ch == '"') {
                    if (i + 1 < document.length && document[i + 1] == '"') {
                        field.append('"')
                        i += 2
                    } else {
                        inQuote = false
                        i++
                    }
                } else {
                    field.append(ch)
                    i++
                }
            } else {
                when {
                    ch == '"' -> {
                        fieldQuoted = true
                        inQuote = true
                        i++
                    }
                    ch == delimiter -> {
                        endField()
                        i++
                    }
                    ch == '\n' -> {
                        endRecord()
                        i++
                    }
                    ch == '\r' -> {
                        if (i + 1 < document.length && document[i + 1] == '\n') i++
                        endRecord()
                        i++
                    }
                    else -> {
                        field.append(ch)
                        i++
                    }
                }
            }
        }
        endRecord()
        if (inQuote) unterminated = true

        // 末尾换行产生的空记录剔除；其余空字段保留。
        if (rawRecords.size > 1 && rawRecords.last().size == 1 && rawRecords.last()[0].first.isEmpty()) {
            rawRecords.removeAt(rawRecords.size - 1)
        }

        val maxWidth = rawRecords.maxOf { it.size }
        var multiline = 0
        var anyInvalid = false
        var anyPadded = false

        val records = rawRecords.mapIndexed { index, rawFields ->
            val decoded = rawFields.map { (raw, quoted) ->
                val (text, decodedQuoted) = Quote2.decodeToken(raw)
                if (text.contains('\n')) multiline++
                CsvField2(text, quoted || decodedQuoted, Mark2.PLAIN)
            }
            val padded = decoded.size < maxWidth
            val finalFields = if (padded) {
                anyPadded = true
                decoded + List(maxWidth - decoded.size) {
                    CsvField2("", quoted = false, mark = Mark2.ASSUMED)
                }
            } else {
                decoded
            }
            val recordMark = if (index == rawRecords.lastIndex && unterminated) Mark2.INVALID else Mark2.PLAIN
            if (recordMark == Mark2.INVALID) anyInvalid = true
            CsvRecord2(index, finalFields, finalFields.size, padded, recordMark)
        }

        val (header, headerDetected, headerMark) = detectHeader(records)

        val docMark = when {
            anyInvalid -> Mark2.INVALID
            anyPadded || headerMark == Mark2.ASSUMED -> Mark2.ASSUMED
            else -> Mark2.PLAIN
        }
        return CsvDoc2(
            records = records,
            header = header,
            headerDetected = headerDetected,
            delimiter = delimiter,
            multilineFields = multiline,
            mark = docMark,
        )
    }

    /** 便捷入口：按行列表接入，行间以 `\n` 拼接后走同一状态机。 */
    fun parseLines(lines: List<String>, delimiter: Char = ','): CsvDoc2 {
        return parse(lines.joinToString("\n"), delimiter)
    }

    /**
     * 表头判定启发式：首行字段全非空、首行无数值字段、且其余记录至少含一个数值字段，
     * 才认定首行为表头；证据不足不强行立表头。
     */
    private fun detectHeader(records: List<CsvRecord2>): Triple<List<String>?, Boolean, Mark2> {
        if (records.isEmpty()) return Triple(null, false, Mark2.INVALID)
        val first = records.first().fields.map { it.text }
        val rest = records.drop(1).map { it.fields.map { f -> f.text } }
        val firstAllNonBlank = first.all { it.isNotBlank() }
        val firstHasNumeric = first.any { isNumeric(it) }
        val restHasNumeric = rest.any { row -> row.any { isNumeric(it) } }
        val detected = firstAllNonBlank && !firstHasNumeric && restHasNumeric
        return if (detected) {
            Triple(first, true, Mark2.PLAIN)
        } else {
            Triple(null, false, Mark2.PLAIN)
        }
    }
}
