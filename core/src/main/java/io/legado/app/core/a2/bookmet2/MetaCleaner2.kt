package io.legado.app.core.a2.bookmet2

/**
 * 书目元信息规整内核：书名清洗、作者去角色后缀、系列卷序解析、字段置信标注。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 本层只做字符串口径规整，不查书目库、不做同名消歧。
 */
object MetaCleaner2 {

    /** 书名两侧可剥的括号 / 引号配对。 */
    private val wrapperPairs = listOf(
        '《' to '》', '〈' to '〉', '【' to '】', '[' to ']',
        '〔' to '〕', '「' to '」', '『' to '』', '"' to '"', '\'' to '\'',
    )

    /** 作者角色后缀（长后缀在前，避免「主编」被「编」先吃掉）。 */
    private val roleSuffixes = listOf(
        "评注", "校注", "译注", "选编", "改编", "口述", "执笔", "整理",
        "主编", "译者", "著者", "口授", "著", "编", "译", "注", "绘", "述", "撰",
    )

    /** 作者前缀标签（冒号 / 全角冒号后跟人名）。 */
    private val authorPrefixes = listOf("作者", "著者", "编者", "译者")

    /**
     * 书名清洗：去首尾空白、内部空白折叠、剥一层成对括号 / 引号。
     * 空白判 INVALID / NONE；剥过包装记 LOW，仅空白规整记 MEDIUM，逐字一致记 HIGH。
     */
    fun cleanTitle(raw: String?): CleanedTitle2 {
        if (raw == null) return CleanedTitle2("", Mark2.INVALID, Confidence2.NONE)
        var text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isEmpty()) return CleanedTitle2("", Mark2.INVALID, Confidence2.NONE)
        var wrapped = false
        repeat(2) {
            if (text.length < 2) return@repeat
            val open = text.first()
            val close = text.last()
            val paired = wrapperPairs.firstOrNull { it.first == open && it.second == close }
            if (paired != null) {
                text = text.substring(1, text.length - 1).trim()
                wrapped = true
            }
        }
        if (text.isEmpty()) return CleanedTitle2("", Mark2.INVALID, Confidence2.NONE)
        val confidence = when {
            raw.trim() == text -> Confidence2.HIGH
            wrapped -> Confidence2.LOW
            else -> Confidence2.MEDIUM
        }
        return CleanedTitle2(text, Mark2.PLAIN, confidence)
    }

    /**
     * 作者清洗：剥「作者：」类前缀；按 、，,；; 拆多作者；逐段去角色后缀后以 、 回连。
     * 剥离过前缀 / 后缀记 MEDIUM；逐字一致记 HIGH；全空判 INVALID / NONE。
     */
    fun cleanAuthor(raw: String?): CleanedAuthor2 {
        if (raw == null) return CleanedAuthor2("", null, Mark2.INVALID, Confidence2.NONE)
        var text = raw.trim()
        if (text.isEmpty()) return CleanedAuthor2("", null, Mark2.INVALID, Confidence2.NONE)

        var prefixStripped = false
        for (prefix in authorPrefixes) {
            for (sep in listOf("：", ":")) {
                val token = prefix + sep
                if (text.startsWith(token)) {
                    text = text.removePrefix(token).trim()
                    prefixStripped = true
                }
            }
        }

        val segments = text.split(Regex("[、，,；;]")).map { it.trim() }.filter { it.isNotEmpty() }
        var suffix: String? = null
        val cleaned = segments.map { seg ->
            var s = seg
            val hit = roleSuffixes.firstOrNull { s.endsWith(it) }
            if (hit != null) {
                s = s.removeSuffix(hit).trim()
                if (suffix == null) suffix = hit
            }
            s
        }.filter { it.isNotEmpty() }

        if (cleaned.isEmpty()) return CleanedAuthor2("", suffix, Mark2.INVALID, Confidence2.NONE)
        val out = cleaned.joinToString("、")
        val confidence = if (!prefixStripped && suffix == null) {
            Confidence2.HIGH
        } else {
            Confidence2.MEDIUM
        }
        return CleanedAuthor2(out, suffix, Mark2.PLAIN, confidence)
    }

    /**
     * 系列卷序解析：识别「第 X 卷/册/部/辑/集/篇」「Vol.N」「卷 N」「上/中/下」。
     * 命中卷序记 PLAIN / MEDIUM；无卷序标记按单行本推定记 ASSUMED / LOW；空白判 INVALID / NONE。
     */
    fun parseVolume(raw: String?): VolumeRef2 {
        if (raw == null) return VolumeRef2(null, null, null, Mark2.INVALID, Confidence2.NONE)
        val text = raw.trim()
        if (text.isEmpty()) return VolumeRef2(null, null, null, Mark2.INVALID, Confidence2.NONE)

        val cnRegex = Regex("""第\s*([0-9]+|[一二三四五六七八九十百零]+)\s*([卷册部辑集篇])""")
        val volEnRegex = Regex("""[Vv]ol\.?\s*([0-9]+)""")
        val juanRegex = Regex("""卷\s*([0-9]+|[一二三四五六七八九十]+)""")
        val shangXiaRegex = Regex("""(上|中|下)\s*$""")

        cnRegex.find(text)?.let { m ->
            val num = arabicOrChinese(m.groupValues[1])
            val series = stripToken(text, m.range)
            return VolumeRef2(series.ifEmpty { null }, num, m.value, Mark2.PLAIN, Confidence2.MEDIUM)
        }
        volEnRegex.find(text)?.let { m ->
            val num = m.groupValues[1].toIntOrNull()
            val series = stripToken(text, m.range)
            return VolumeRef2(series.ifEmpty { null }, num, m.value, Mark2.PLAIN, Confidence2.MEDIUM)
        }
        juanRegex.find(text)?.let { m ->
            val num = arabicOrChinese(m.groupValues[1])
            val series = stripToken(text, m.range)
            return VolumeRef2(series.ifEmpty { null }, num, m.value, Mark2.PLAIN, Confidence2.MEDIUM)
        }
        shangXiaRegex.find(text)?.let { m ->
            val num = when (m.groupValues[1]) {
                "上" -> 1
                "中" -> 2
                else -> 3
            }
            val series = stripToken(text, m.range)
            return VolumeRef2(series.ifEmpty { null }, num, m.value, Mark2.PLAIN, Confidence2.MEDIUM)
        }
        return VolumeRef2(text, null, null, Mark2.ASSUMED, Confidence2.LOW)
    }

    /**
     * 单字段置信标注：原值 == 清洗值 HIGH；清洗值非空 MEDIUM；清洗值空出 LOW；双空 NONE / INVALID。
     */
    fun assessField(raw: String, cleaned: String): MetaField2 {
        val r = raw.trim()
        val c = cleaned.trim()
        return when {
            r.isEmpty() && c.isEmpty() -> MetaField2(raw, "", Confidence2.NONE, Mark2.INVALID)
            raw == cleaned -> MetaField2(raw, cleaned, Confidence2.HIGH, Mark2.PLAIN)
            c.isNotEmpty() -> MetaField2(raw, cleaned, Confidence2.MEDIUM, Mark2.PLAIN)
            else -> MetaField2(raw, "", Confidence2.LOW, Mark2.ASSUMED)
        }
    }

    /** 数字串直转；中文数字回落 [chineseToInt]；不可解析返 null。 */
    private fun arabicOrChinese(token: String): Int? =
        token.toIntOrNull() ?: chineseToInt(token)

    /** 中文数字（百以内）：一..十、十一..十九、二十..九十九；超范围返 null。 */
    internal fun chineseToInt(s: String): Int? {
        val digits = mapOf(
            '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5,
            '六' to 6, '七' to 7, '八' to 8, '九' to 9,
        )
        if (s == "十") return 10
        if (s.contains('百')) return null
        val tensIdx = s.indexOf('十')
        if (tensIdx >= 0) {
            val left = s.substring(0, tensIdx)
            val right = s.substring(tensIdx + 1)
            val tens = if (left.isEmpty()) 1 else digits[left.first()] ?: return null
            val ones = if (right.isEmpty()) 0 else digits[right.first()] ?: return null
            return tens * 10 + ones
        }
        if (s.length == 1) return digits[s.first()]
        return null
    }

    /** 移除命中卷序片段后，剔掉残余分隔符与空白。 */
    private fun stripToken(text: String, range: IntRange): String {
        val left = text.substring(0, range.first)
        val right = text.substring(range.last + 1)
        return (left + right).trim().trim('·', '-', '—', ':', '：', '/', ' ')
    }
}
