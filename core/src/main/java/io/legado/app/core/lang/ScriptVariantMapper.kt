package io.legado.app.core.lang

import io.legado.app.core.lang.ScriptVariantMapper.Resolver
/**
 * 文本「简繁转换与异体字映射裁决」纯 JVM 内核（纯规则、零平台依赖、确定性）。
 *
 * 归 core/lang：竖排古籍与台版书正文常混繁简、俗体与异体字，排版前与摘录高亮回算前
 * 都需要可回溯的字形裁决。本件只做**字形映射**：不判读音（归 [PolyphoneResolver]），
 * 不做全半角 / 引号 / 空白归一（归 [TextNormalizer]）。
 *
 * 〔输入〕源文本 + 方向（简→繁 / 繁→简）+ 可选词级覆盖表（优先级高于字级）+
 * 可选保护区间（人名 / 书名 / 引文，原样保留）+ 是否允许多候选。
 * 〔输出〕成品文本、逐字记录（原字 / 结果字 / 依据 / 置信档）、一对多歧义清单、
 * 原文↔成品偏移段映射、sealed 封闭结论。不读文件 / 网络 / 时钟，不返 null，不抛异常，
 * 不引入界面类型，不改原文对象。
 *
 * 〔裁决顺序，前一档已定即不再下调〕① 保护跳过；② 词表最长前缀整段；③ 异体归正；
 * ④ 方向字表一对一；⑤ 一对多表（固定默认，不靠随机）；⑥ 未收录原样保留。
 * 内置表为常用子集，未全量对齐 OpenCC / 异体字字典；同输入两次调用逐字段一致。
 */
object ScriptVariantMapper {

    // ---- 集中阈值：魔法数只在此处出现一次，调用方与测试都回源这里 ----

    const val MAX_INPUT_LENGTH: Int = 200_000

    enum class Direction(val wire: String) {
        SIMPLIFIED_TO_TRADITIONAL("简→繁"),
        TRADITIONAL_TO_SIMPLIFIED("繁→简"),
    }

    enum class Basis {
        WORD_OVERRIDE,       // 词级覆盖表整段命中，优先级高于字级规则
        CHAR_ONE_TO_ONE,     // 字表一对一，单字映射唯一确定
        CHAR_ONE_TO_MANY,    // 一对多表，固定默认候选并并列候选集
        VARIANT_FOLD,        // 异体 / 俗体归正到正体
        PROTECTED_SKIP,      // 保护区间内原样保留，不查任何表
        UNMAPPED,            // 未收录，原样保留，不猜字形
    }

    enum class Confidence {
        HIGH,    // 词表命中、一对一确定、保护跳过，结果可直接采用
        MEDIUM,  // 异体归正，字形等价但来源为俗体整理口径
        LOW,     // 一对多默认候选 / 未收录，需上层按语境复核
    }

    /**
     * 逐字裁决记录（不可变；下标对齐原文，按 UTF-16 code unit 计，不拆代理对）。
     * [sourceOffset] 原文下标；[sourceChar] 原字切片；[resultChar] 结果字（词级整段
     * 替换时非首源字记空串）；[basis] 命中依据；[confidence] 置信档；[detail] 命中细节。
     */
    data class CharRecord(
        val sourceOffset: Int,
        val sourceChar: String,
        val resultChar: String,
        val basis: Basis,
        val confidence: Confidence,
        val detail: String,
    )

    /**
     * 一对多歧义条目：[sourceOffset] 下标；[sourceChar] 原字；[candidates] 候选去重排序；
     * [defaultChoice] 无语境固定默认；[confidence] 恒 LOW；[reason] 消歧依据。
     */
    data class Ambiguity(
        val sourceOffset: Int,
        val sourceChar: String,
        val candidates: List<String>,
        val defaultChoice: String,
        val confidence: Confidence,
        val reason: String,
    )

    /**
     * 偏移映射段：原文区间 [sourceStart, sourceEndExclusive) 对应成品区间
     * [resultStart, resultEndExclusive)。逐字等长段两端长度一致；词级替换长度变化时
     * 单段覆盖整段，段内源偏移统一回算到段首结果偏移。
     */
    data class OffsetSegment(
        val sourceStart: Int,
        val sourceEndExclusive: Int,
        val resultStart: Int,
        val resultEndExclusive: Int,
    )

    class OffsetMap internal constructor(private val segments: List<OffsetSegment>) {

        fun mapResult(resultOffset: Int): Int? = segments.firstOrNull {
            resultOffset >= it.resultStart && resultOffset < it.resultEndExclusive
        }?.sourceStart

        fun mapSource(sourceOffset: Int): Int? = segments.firstOrNull {
            sourceOffset >= it.sourceStart && sourceOffset < it.sourceEndExclusive
        }?.resultStart

        fun asSegments(): List<OffsetSegment> = segments.toList()
    }

    /**
     * 封闭结论四态互斥，禁 null、禁默认值兜底、禁静默降级。
     */
    sealed interface MapResult {

        data class Converted(
            val text: String,
            val records: List<CharRecord>,
            val ambiguities: List<Ambiguity>,
            val offsets: OffsetMap,
        ) : MapResult

        data class PartialUnmapped(
            val text: String,
            val records: List<CharRecord>,
            val ambiguities: List<Ambiguity>,
            val offsets: OffsetMap,
            val unmapped: List<CharRecord>,
        ) : MapResult

        data class AllUnmapped(val text: String, val reason: String, val offsets: OffsetMap) : MapResult

        data class Unacceptable(val reason: String) : MapResult
    }

    // ---- 内置字形表（常用子集；改口径只改这里并回读本 KDoc 依据） ----

    private const val SIMPLE_CHARS = "爱罢宝贝笔边参仓层尘称迟虫处达担灯邓敌递电动独尔飞费风凤巩沟构国过汉号轰护怀坏欢环秽获击积机际价坚艰歼见荐讲阶节杰结进举剧据开凯壳课垦块亏来赖蓝栏劳乐类离礼丽联脸恋粮两灵刘龙楼芦庐卢鲁陆录虑论罗络买卖麦脉蛮满猫们弥拟腻酿鸟聂柠农疟盘庞赔鹏骗苹评凭谱栖齐气启牵签钱强墙侨桥窃亲轻倾区趋权劝认绒软锐伞丧扫涩杀晒伤赏烧摄绅胜师湿诗时识势视饰释寿书树双谁顺说丝饲诉虽孙缩锁态摊谈叹汤涛讨体条贴铁听厅铜统头图团脱驼湾网韦维卫温闻问乌无吴务雾牺习戏细虾辖峡侠显鲜乡详响萧胁写谢兴虚许续轩悬选学训讯压亚严颜厌阳养尧爷业页医义艺议亿忆应营拥优忧邮渔与屿语远愿运酝杂赞赃枣灶泽斋毡张赵这证郑织职执纸质滞众猪烛庄装壮状坠浊总纵钻词译谊谣诣诊侦"
    private const val TRAD_CHARS = "愛罷寶貝筆邊參倉層塵稱遲蟲處達擔燈鄧敵遞電動獨爾飛費風鳳鞏溝構國過漢號轟護懷壞歡環穢獲擊積機際價堅艱殲見薦講階節傑結進舉劇據開凱殼課墾塊虧來賴藍欄勞樂類離禮麗聯臉戀糧兩靈劉龍樓蘆廬盧魯陸錄慮論羅絡買賣麥脈蠻滿貓們彌擬膩釀鳥聶檸農瘧盤龐賠鵬騙蘋評憑譜棲齊氣啟牽簽錢強牆僑橋竊親輕傾區趨權勸認絨軟銳傘喪掃澀殺曬傷賞燒攝紳勝師濕詩時識勢視飾釋壽書樹雙誰順說絲飼訴雖孫縮鎖態攤談嘆湯濤討體條貼鐵聽廳銅統頭圖團脫駝灣網韋維衛溫聞問烏無吳務霧犧習戲細蝦轄峽俠顯鮮鄉詳響蕭脅寫謝興虛許續軒懸選學訓訊壓亞嚴顏厭陽養堯爺業頁醫義藝議億憶應營擁優憂郵漁與嶼語遠願運醞雜贊贓棗竈澤齋氈張趙這證鄭織職執紙質滯眾豬燭莊裝壯狀墜濁總縱鑽詞譯誼謠詣診偵"
    private val ONE_TO_ONE: List<Pair<Char, Char>> =
        SIMPLE_CHARS.zip(TRAD_CHARS) { simpleChar, traditionalChar -> simpleChar to traditionalChar }

    private val SIMPLIFIED_TO_TRAD: Map<Char, Char> = ONE_TO_ONE.toMap()

    private val TRADITIONAL_TO_SIMP: Map<Char, Char> = ONE_TO_ONE.associate { (s, t) -> t to s }

    /**
     * 一对多简→繁条目：候选集 + 固定默认 + 消歧依据。默认候选取最常用义项对应繁体，
     * 无语境时固定采纳，绝不随机；完整候选集进歧义清单交上层按语境复核。
     */
    private data class AmbiguousEntry(val candidates: List<Char>, val default: Char, val reason: String)

    private val SIMPLIFIED_AMBIGUOUS: Map<Char, AmbiguousEntry> = mapOf(
        '发' to AmbiguousEntry(listOf('髮', '發'), '發', "出发/发生等常用义作「發」；「髮」仅用于头发/毛发类义项，无语境取常用「發」"),
        '干' to AmbiguousEntry(listOf('乾', '幹', '干'), '幹', "干净作「乾」、干活/干部作「幹」、干戈/干支作「干」；无语境取常用「幹」"),
        '后' to AmbiguousEntry(listOf('後', '后'), '後', "先后/之后作「後」；皇后/后羿等专名仍作「后」；无语境取「後」"),
        '里' to AmbiguousEntry(listOf('裡', '里'), '裡', "里面/屋里作「裡」；里程/乡里/里弄作「里」；无语境取「裡」"),
        '云' to AmbiguousEntry(listOf('雲', '云'), '雲', "云彩/白云作「雲」；文言「子曰诗云」与说义作「云」；无语境取「雲」"),
        '台' to AmbiguousEntry(listOf('臺', '台'), '臺', "楼台/台榭作「臺」；台甫/兄台等敬辞作「台」；无语境取「臺」"),
        '面' to AmbiguousEntry(listOf('麵', '面'), '面', "脸面/表面作「面」；面粉/面条作「麵」；无语境取「面」"),
        '复' to AmbiguousEntry(listOf('復', '複'), '復', "重复/恢复作「復」；复杂/复写作「複」；无语境取「復」"),
        '钟' to AmbiguousEntry(listOf('鐘', '鍾'), '鐘', "钟表/时钟作「鐘」；钟意/钟灵毓秀作「鍾」；无语境取「鐘」"),
        '板' to AmbiguousEntry(listOf('闆', '板'), '板', "木板/黑板作「板」；老板作「闆」；无语境取「板」"),
        '郁' to AmbiguousEntry(listOf('鬱', '郁'), '鬱', "浓郁/郁塞古作「鬱」；馥郁/郁勃作「郁」；无语境取「鬱」"),
        '余' to AmbiguousEntry(listOf('餘', '余'), '餘', "剩余/余下作「餘」；代词「我」与余姓作「余」；无语境取「餘」"),
        '征' to AmbiguousEntry(listOf('徵', '征'), '征', "征伐/长征作「征」；征聘/征候作「徵」；无语境取「征」"),
        '准' to AmbiguousEntry(listOf('準', '准'), '準', "准许/标准作「準」；准头/准折作「准」；无语境取「準」"),
        '只' to AmbiguousEntry(listOf('祇', '隻'), '隻', "一只/只身作「隻」；只有/只化作「祇」；无语境取「隻」"),
        '系' to AmbiguousEntry(listOf('係', '繫'), '係', "关系/系统作「係」；系结/维系作「繫」；无语境取「係」"),
    )

    private val TRAD_TO_SIMPLE_AMBIGUOUS: Map<Char, Char> = buildMap {
        for ((simp, entry) in SIMPLIFIED_AMBIGUOUS) {
            for (candidate in entry.candidates) put(candidate, simp)
        }
    }

    /**
     * 异体 / 俗体 → 正体等价映射（两方向通用归正）。依据《通用规范汉字表》异体整理
     * 口径与古籍常见古今字、俗体并存实例；等价只在字形层面归一，不做词义通假考订。
     */
    private val VARIANT_TO_STANDARD: Map<Char, Char> = mapOf(
        '峯' to '峰', '羣' to '群', '菴' to '庵', '谿' to '溪', '崑' to '昆',
        '蹤' to '踪', '跡' to '迹', '嘆' to '叹', '眞' to '真', '俛' to '俯',
        '淚' to '泪', '煙' to '烟', '恠' to '怪', '鴈' to '雁', '牀' to '床',
    )

    // ---- 裁决入口 ----

    /**
     * 字形裁决入口：纯函数，不读时钟 / 配置 / 外部词典；同输入两次调用逐字段一致。
     * [source] 可含标点、英文、数字、换行、emoji；[direction] 转换方向；
     * [wordOverrides] 词级覆盖表（原词→目标词，最长前缀整段命中）；[protectedSpans]
     * 保护闭区间（越界钳位、非法区间过滤）；[allowCandidates] 是否并列多候选。
     */
    fun map(
        source: String,
        direction: Direction,
        wordOverrides: Map<String, String> = emptyMap(),
        protectedSpans: List<IntRange> = emptyList(),
        allowCandidates: Boolean = true,
    ): MapResult {
        if (source.isEmpty()) return MapResult.Unacceptable("输入为空串，无可转换文本")
        if (source.isBlank()) return MapResult.Unacceptable("输入仅含空白字符，无正文可转换")
        if (source.length > MAX_INPUT_LENGTH) {
            return MapResult.Unacceptable("输入 ${source.length} 字符 > 阈值 $MAX_INPUT_LENGTH，拒绝照算")
        }

        val protectedSet = mergeProtectedSpans(protectedSpans, source.length)
        val resolver = Resolver(source, direction, wordOverrides, protectedSet, allowCandidates)
        val outcome = resolver.scan()

        val offsets = OffsetMap(outcome.segments)
        val unmapped = outcome.records.filter { it.basis == Basis.UNMAPPED }

        return when {
            outcome.hitAny || outcome.protectedAny -> when {
                unmapped.isNotEmpty() -> MapResult.PartialUnmapped(
                    text = outcome.builder.toString(),
                    records = outcome.records.toList(),
                    ambiguities = outcome.ambiguities.toList(),
                    offsets = offsets,
                    unmapped = unmappedDistinct(unmapped),
                )
                else -> MapResult.Converted(
                    text = outcome.builder.toString(),
                    records = outcome.records.toList(),
                    ambiguities = outcome.ambiguities.toList(),
                    offsets = offsets,
                )
            }
            else -> MapResult.AllUnmapped(
                text = source,
                reason = "无一字可命中字表 / 异体表 / 词表，也无保护区间；字形原样保留",
                offsets = offsets,
            )
        }
    }

    private fun mergeProtectedSpans(spans: List<IntRange>, length: Int): Set<Int> {
        if (length == 0) return emptySet()
        val covered = HashSet<Int>()
        for (span in spans) {
            // 整段落在原文区间之外（全负或首端即越右界）直接丢弃，不把两端钳回区间内误伤现存字。
            if (span.last < 0 || span.first >= length) continue
            val start = span.first.coerceIn(0, length - 1)
            val end = span.last.coerceIn(0, length - 1)
            if (start > end) continue
            for (i in start..end) covered.add(i)
        }
        return covered
    }

    private fun unmappedDistinct(unmapped: List<CharRecord>): List<CharRecord> {
        val seen = HashSet<String>()
        return unmapped.filter { seen.add(it.sourceChar) }
    }

    // ---- 内部扫描器：保护 > 词表 > 异体 > 一对一 > 一对多 > 未收录 ----

    private class Outcome(
        val builder: StringBuilder = StringBuilder(),
        val records: MutableList<CharRecord> = mutableListOf(),
        val ambiguities: MutableList<Ambiguity> = mutableListOf(),
        val segments: MutableList<OffsetSegment> = mutableListOf(),
        var hitAny: Boolean = false,
        var protectedAny: Boolean = false,
    )

    private class Resolver(
        private val source: String,
        private val direction: Direction,
        private val wordOverrides: Map<String, String>,
        private val protectedSet: Set<Int>,
        private val allowCandidates: Boolean,
    ) {
        private val outcome = Outcome()

        fun scan(): Outcome {
            var i = 0
            while (i < source.length) {
                if (i in protectedSet) {
                    i = skipProtected(i)
                    continue
                }
                val wordLen = matchWord(i)
                if (wordLen > 0) {
                    i += wordLen
                    continue
                }
                i = matchChar(i)
            }
            return outcome
        }

        private fun skipProtected(start: Int): Int {
            var j = start
            while (j < source.length && j in protectedSet) j++
            val slice = source.substring(start, j)
            outcome.protectedAny = true
            for (k in start until j) {
                outcome.records.add(
                    CharRecord(k, source[k].toString(), source[k].toString(),
                        Basis.PROTECTED_SKIP, Confidence.HIGH, "保护区间内原样保留，不查任何表"),
                )
            }
            appendSegment(start, j, outcome.builder.length, outcome.builder.length + slice.length)
            outcome.builder.append(slice)
            return j
        }

        private fun matchWord(i: Int): Int {
            val key = longestWordPrefix(i) ?: return 0
            val target = wordOverrides.getValue(key)
            val sourceEnd = i + key.length
            val resultStart = outcome.builder.length
            outcome.hitAny = true
            key.forEachIndexed { offset, ch ->
                val resultChar = if (offset < target.length) target[offset].toString() else ""
                outcome.records.add(
                    CharRecord(i + offset, ch.toString(), resultChar,
                        Basis.WORD_OVERRIDE, Confidence.HIGH, "词级覆盖表整段命中「$key」→「$target」"),
                )
            }
            appendSegment(i, sourceEnd, resultStart, resultStart + target.length)
            outcome.builder.append(target)
            return key.length
        }

        private fun matchChar(i: Int): Int {
            val ch = source[i]
            if (isHighSurrogate(ch)) {
                val slotEnd = if (i + 1 < source.length) i + 2 else i + 1
                val slot = source.substring(i, slotEnd)
                outcome.records.add(
                    CharRecord(i, slot, slot, Basis.UNMAPPED, Confidence.LOW,
                        "代理对字符不在字形表，原样保留"),
                )
                appendSegment(i, slotEnd, outcome.builder.length, outcome.builder.length + slot.length)
                outcome.builder.append(slot)
                return slotEnd
            }

            VARIANT_TO_STANDARD[ch]?.let { fold ->
                outcome.hitAny = true
                record(i, ch, fold, Basis.VARIANT_FOLD, Confidence.MEDIUM, "异体 / 俗体归正为「$fold」")
                appendOneToOne(i, fold.toString())
                return i + 1
            }
            directedOneToOne(ch)?.let { one ->
                outcome.hitAny = true
                record(i, ch, one, Basis.CHAR_ONE_TO_ONE, Confidence.HIGH, directedOneNote())
                appendOneToOne(i, one.toString())
                return i + 1
            }
            // 已属目标侧字形（二次幂等传入 / 本就是繁体或本就是简体）：按一对一原样保留，
            // 避免二次转换被当未收录落 AllUnmapped；不改变字形。
            alreadyTargetSide(ch)?.let { keep ->
                outcome.hitAny = true
                record(i, ch, keep, Basis.CHAR_ONE_TO_ONE, Confidence.HIGH, "已是目标侧字形，原样保留")
                appendOneToOne(i, keep.toString())
                return i + 1
            }
            if (direction == Direction.SIMPLIFIED_TO_TRADITIONAL) {
                directedAmbiguous(ch)?.let { entry ->
                    outcome.hitAny = true
                    recordAmbiguous(i, ch, entry)
                    appendOneToOne(i, entry.default.toString())
                    return i + 1
                }
            } else {
                TRAD_TO_SIMPLE_AMBIGUOUS[ch]?.let { rev ->
                    outcome.hitAny = true
                    record(i, ch, rev, Basis.CHAR_ONE_TO_ONE, Confidence.HIGH, "繁→简一对多反向定字")
                    appendOneToOne(i, rev.toString())
                    return i + 1
                }
            }
            recordUnmapped(i, ch)
            return i + 1
        }

        private fun directedOneToOne(ch: Char): Char? = when (direction) {
            Direction.SIMPLIFIED_TO_TRADITIONAL -> SIMPLIFIED_TO_TRAD[ch]
            Direction.TRADITIONAL_TO_SIMPLIFIED -> TRADITIONAL_TO_SIMP[ch]
        }

        /** 已属目标侧：简→繁时该字本身是繁体，繁→简时该字本身是简体；命中则原样返回。 */
        private fun alreadyTargetSide(ch: Char): Char? = when (direction) {
            Direction.SIMPLIFIED_TO_TRADITIONAL -> if (TRADITIONAL_TO_SIMP[ch] != null) ch else null
            Direction.TRADITIONAL_TO_SIMPLIFIED -> if (SIMPLIFIED_TO_TRAD[ch] != null) ch else null
        }

        private fun directedAmbiguous(ch: Char): AmbiguousEntry? =
            if (direction == Direction.SIMPLIFIED_TO_TRADITIONAL) SIMPLIFIED_AMBIGUOUS[ch] else null

        private fun directedOneNote(): String = when (direction) {
            Direction.SIMPLIFIED_TO_TRADITIONAL -> "简→繁字表一对一"
            Direction.TRADITIONAL_TO_SIMPLIFIED -> "繁→简字表一对一"
        }

        private fun record(i: Int, ch: Char, result: Char, basis: Basis, confidence: Confidence, detail: String) {
            outcome.records.add(CharRecord(i, ch.toString(), result.toString(), basis, confidence, detail))
        }

        private fun recordAmbiguous(i: Int, ch: Char, entry: AmbiguousEntry) {
            val candidates = entry.candidates.map { it.toString() }.distinct().sorted()
            if (allowCandidates) {
                outcome.ambiguities.add(
                    Ambiguity(
                        sourceOffset = i,
                        sourceChar = ch.toString(),
                        candidates = candidates,
                        defaultChoice = entry.default.toString(),
                        confidence = Confidence.LOW,
                        reason = entry.reason,
                    ),
                )
            }
            outcome.records.add(
                CharRecord(i, ch.toString(), entry.default.toString(),
                    Basis.CHAR_ONE_TO_MANY, Confidence.LOW,
                    "一对多固定默认「${entry.default}」；候选 ${candidates.joinToString("/")}"),
            )
        }

        private fun recordUnmapped(i: Int, ch: Char) {
            outcome.records.add(
                CharRecord(i, ch.toString(), ch.toString(),
                    Basis.UNMAPPED, Confidence.LOW, "未收录于字表与异体表，原样保留"),
            )
            appendOneToOne(i, ch.toString())
        }

        private fun appendOneToOne(i: Int, result: String) {
            val resultStart = outcome.builder.length
            appendSegment(i, i + 1, resultStart, resultStart + result.length)
            outcome.builder.append(result)
        }

        private fun appendSegment(
            sourceStart: Int, sourceEnd: Int, resultStart: Int, resultEnd: Int,
        ) {
            outcome.segments.add(OffsetSegment(sourceStart, sourceEnd, resultStart, resultEnd))
        }

        private fun longestWordPrefix(i: Int): String? {
            var best: String? = null
            for (key in wordOverrides.keys) {
                if (i + key.length > source.length) continue
                if (source.regionMatches(i, key, 0, key.length)) {
                    if (best == null || key.length > best.length) best = key
                }
            }
            return best
        }

        private fun isHighSurrogate(ch: Char): Boolean = ch.code in 0xD800..0xDBFF
    }
}
