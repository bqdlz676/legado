package io.legado.app.core.lang

/**
 * 中文「多音字读音裁决与置信分档」纯 JVM 内核（core 侧只出读音决策，不接 TTS、不查外部词典、不引平台类型）。
 *
 * 〔分工划界〕给定一段中文文本与一个可选字下标，裁决该字（或全文每个汉字）在上下文里读哪个音：
 * 输出字 / 选中拼音 / 命中依据 / 置信档 / 是否允许自动朗读。词条与规则全部落 Kotlin 常量，
 * 不建 assets、不读文件、不联网、不读时钟；同输入两次调用结果逐字段一致。
 *
 * 〔四级优先规则〕命中顺序固定，前一档已定音即不再下调：
 *   ① [Evidence.WORD_MATCH] 词内定音：命中常量词表，最长匹配优先；
 *   ② [Evidence.NEIGHBOR] 邻近字定音：前后 1–2 字规则；
 *   ③ [Evidence.CLASSICAL] 文言 / 成语 / 地名特例；
 *   ④ [Evidence.DEFAULT] 单字默认音：前三档都没命中，落默认音 + 低置信，标出但不静默猜。
 *
 * 〔边界口径〕空串 / 全空白 / 全非汉字 / 下标越界 / 超长五类残缺输入一律落 sealed 互斥分支，
 * 禁 `null`、禁静默降级；未收录于多音字表的汉字不猜拼音，拼音留空串并交上层词典补全。
 * 本件不判非多音字字音：词典层（char_pinyin 链路）补音，本件只负责「同一个字在上下文里读哪个音」。
 */
object PolyphoneResolver {

    /** 超长拒绝阈值：输入字符数超过此值不静默照算。规格切片未给字数上限，兜底口径（1 万字余量 10 倍）。 */
    const val MAX_INPUT_LENGTH: Int = 100_000

    /** 邻近字规则窗口：向前 / 向后最多数到这一字距；条目距离越界不参与裁决。 */
    const val NEIGHBOR_WINDOW: Int = 2

    /** 定音依据：四级优先，枚举名即留痕回源键，别处不许另造依据别名。 */
    enum class Evidence {
        /** ① 词内定音：命中常量词表，最长匹配优先。 */
        WORD_MATCH,
        /** ② 邻近字定音：前后 1–2 字命中规则。 */
        NEIGHBOR,
        /** ③ 文言 / 成语 / 地名特例：固定片段特例定音。 */
        CLASSICAL,
        /** ④ 单字默认音：前三档未命中，落默认音并标低置信。 */
        DEFAULT,
    }

    /** 置信档：高 / 中 / 低三档；低置信不进自动朗读，仅可注音。 */
    enum class Confidence {
        /** 高：词内定音，可直接自动朗读。 */
        HIGH,
        /** 中：邻近字或特例定音，可朗读但留依据可回溯。 */
        MEDIUM,
        /** 低：默认音 / 未收录，仅可注音，不允许自动朗读。 */
        LOW,
    }

    /**
     * 单字读音结论（不可变；下标对齐原文）。
     *
     * @param offset 字在原文中的字符下标（0 起，按 code unit 计，不拆代理对）。
     * @param char 原字逐字切片；非汉字时为原字符。
     * @param pinyin 带调号拼音；未收录 / 非汉字留空串，交上层词典补全，不猜音。
     * @param evidence 命中依据（四级之一）。
     * @param confidence 置信档（高 / 中 / 低）。
     * @param speakable 是否允许自动朗读：低置信为 false，仅可注音。
     * @param note 依据说明（词内定音 / 邻近字定音 / 文言特例 / 单字默认音）。
     * @param detail 命中细节：命中词、邻近字与距离、特例片段或兜底说明。
     */
    data class CharReading(
        val offset: Int,
        val char: String,
        val pinyin: String,
        val evidence: Evidence,
        val confidence: Confidence,
        val speakable: Boolean,
        val note: String,
        val detail: String,
    )

    /** 裁决封闭结果：就绪 / 空文本 / 全空白 / 全非汉字 / 下标越界 / 超长拒绝，六态互斥，禁 `null`。 */
    sealed interface ResolveResult {
        /** 就绪：[readings] 为逐字结论；[requestedOffset] 非空表示只裁决该下标。 */
        data class Resolved(val text: String, val readings: List<CharReading>, val requestedOffset: Int?) : ResolveResult
        /** 空文本态：输入为空串；不出结论、不补默认音。 */
        data class EmptyInput(val reason: String) : ResolveResult
        /** 全空白态：输入仅含空白字符；无正文可裁决。 */
        data class BlankInput(val reason: String) : ResolveResult
        /** 全非汉字态：正文有字符但没有一个汉字；字音交上层链路，本件不猜。 */
        data class NoChineseChar(val reason: String) : ResolveResult
        /** 下标越界：[requestedOffset] 越界，[clampedOffset] 为钳位后下标留痕；本态不出结论。 */
        data class OffsetOutOfRange(val reason: String, val requestedOffset: Int, val clampedOffset: Int) : ResolveResult
        /** 超长拒绝：字符数超过 [MAX_INPUT_LENGTH]；不硬算、不截断正文。 */
        data class OversizedInput(val length: Int, val reason: String) : ResolveResult
    }

    /** 邻近字规则：距目标字 [distance] 处（前或后）出现 [char] 时，目标字读 [pinyin]。 */
    private data class Neighbor(val distance: Int, val char: Char, val pinyin: String)

    /** 单字条目：默认音 + 词表 + 邻近规则 + 特例片段；词表值为该词内目标字的拼音。 */
    private data class Entry(
        val default: String,
        val words: Map<String, String> = emptyMap(),
        val neighbors: List<Neighbor> = emptyList(),
        val classics: Map<String, String> = emptyMap(),
    )

    /**
     * 裁决入口：判全文（[targetOffset] 为 null）或只判某个下标。
     *
     * 校验顺序：空串闸 → 全空白闸 → 超长闸 → 越界闸 → 四级裁决。任一非法维度落 sealed 分支。
     *
     * @param text 正文；可含标点、英文、数字、换行；空串 / 全空白落对应残缺态。
     * @param targetOffset 待判字下标（0 起，含）；null = 一次判全文每个汉字。
     */
    fun resolve(text: String, targetOffset: Int? = null): ResolveResult {
        if (text.isEmpty()) return ResolveResult.EmptyInput("输入为空串，无可裁决文本")
        if (text.isBlank()) return ResolveResult.BlankInput("输入仅含空白字符，无正文可裁决")
        if (text.length > MAX_INPUT_LENGTH) return ResolveResult.OversizedInput(
            length = text.length, reason = "输入 ${text.length} 字符 > 阈值 $MAX_INPUT_LENGTH，拒绝照算",
        )
        if (targetOffset != null && (targetOffset < 0 || targetOffset >= text.length)) {
            val clamped = targetOffset.coerceIn(0, text.length - 1)
            return ResolveResult.OffsetOutOfRange(
                reason = "下标 $targetOffset 越界（正文长度 ${text.length}），已钳位到 $clampedOffset 留痕",
                requestedOffset = targetOffset, clampedOffset = clamped,
            )
        }
        if (!text.any { isCjk(it) }) return ResolveResult.NoChineseChar("正文无汉字：字音交上层词典 / TTS 链路，本件不猜音")

        val slots = arrayOfNulls<CharReading>(text.length)
        applyWordTier(text, slots)
        applyNeighborTier(text, slots)
        applyClassicalTier(text, slots)
        fillDefault(text, slots)

        if (targetOffset != null) {
            val single = slots[targetOffset] ?: unknownReading(targetOffset, text[targetOffset])
            return ResolveResult.Resolved(text = text, readings = listOf(single), requestedOffset = targetOffset)
        }
        return ResolveResult.Resolved(text = text, readings = slots.filterNotNull(), requestedOffset = null)
    }

    // ---- 四级裁决 ----

    /** ① 词内定音：词长按降序处理，长词先占位，短词不再覆盖，落实最长匹配优先。 */
    private fun applyWordTier(text: String, out: Array<CharReading?>) {
        for ((key, entry) in TABLE) {
            val ordered = entry.words.entries.sortedByDescending { it.key.length }
            for ((word, pinyin) in ordered) {
                var start = text.indexOf(word)
                while (start >= 0) {
                    val end = start + word.length
                    for (i in start until end) {
                        if (out[i] == null && text[i] == key) {
                            out[i] = CharReading(i, key.toString(), pinyin, Evidence.WORD_MATCH,
                                Confidence.HIGH, true, "词内定音", "命中词「$word」")
                        }
                    }
                    start = text.indexOf(word, start + 1)
                }
            }
        }
    }

    /** ② 邻近字定音：目标字前后 [NEIGHBOR_WINDOW] 字距内命中规则即定音；不覆盖已定音位。 */
    private fun applyNeighborTier(text: String, out: Array<CharReading?>) {
        for ((key, entry) in TABLE) {
            for (rule in entry.neighbors) {
                if (rule.distance !in 1..NEIGHBOR_WINDOW) continue
                for (i in text.indices) {
                    if (out[i] != null || text[i] != key) continue
                    val pre = i - rule.distance
                    val post = i + rule.distance
                    if ((pre >= 0 && text[pre] == rule.char) || (post < text.length && text[post] == rule.char)) {
                        out[i] = CharReading(i, key.toString(), rule.pinyin, Evidence.NEIGHBOR,
                            Confidence.MEDIUM, true, "邻近字定音", "邻近「${rule.char}」（距离 ${rule.distance}）")
                    }
                }
            }
        }
    }

    /** ③ 文言 / 成语 / 地名特例：固定片段命中即定音；不覆盖词内与邻近已定音位。 */
    private fun applyClassicalTier(text: String, out: Array<CharReading?>) {
        for ((key, entry) in TABLE) {
            for ((fragment, pinyin) in entry.classics) {
                var start = text.indexOf(fragment)
                while (start >= 0) {
                    val end = start + fragment.length
                    for (i in start until end) {
                        if (out[i] == null && text[i] == key) {
                            out[i] = CharReading(i, key.toString(), pinyin, Evidence.CLASSICAL,
                                Confidence.MEDIUM, true, "文言 / 成语 / 地名特例", "特例片段「$fragment」")
                        }
                    }
                    start = text.indexOf(fragment, start + 1)
                }
            }
        }
    }

    /** ④ 单字默认音：表内字落默认音 + 低置信；表外汉字不猜音，留空串交上层词典。 */
    private fun fillDefault(text: String, out: Array<CharReading?>) {
        for (i in text.indices) {
            if (out[i] != null || !isCjk(text[i])) continue
            val entry = TABLE[text[i]]
            out[i] = if (entry != null) {
                CharReading(i, text[i].toString(), entry.default, Evidence.DEFAULT,
                    Confidence.LOW, false, "单字默认音", "未命中词内 / 邻近 / 特例规则，按单字默认音标出")
            } else {
                unknownReading(i, text[i])
            }
        }
    }

    /** 未收录 / 非汉字结论：拼音留空，低置信不可朗读，依据写明交补音链路。 */
    private fun unknownReading(offset: Int, ch: Char): CharReading = CharReading(
        offset = offset, char = ch.toString(), pinyin = "", evidence = Evidence.DEFAULT,
        confidence = Confidence.LOW, speakable = false, note = "单字默认音",
        detail = "未收录于多音字表，字音交上层词典补全",
    )

    /** 汉字判定：只认 BMP 常用区与扩展 A 区；代理对表情 / 符号不计汉字，不拆半个代理对。 */
    private fun isCjk(ch: Char): Boolean = ch in '\u4E00'..'\u9FFF' || ch in '\u3400'..'\u4DBF'

    // ---- 多音字常量表 ----

    /** 高频多音字表：每字至少两读音 + 至少一条定音规则；默认音为最常用单字音。 */
    private val TABLE: Map<Char, Entry> = mapOf(
        '行' to Entry("xíng",
            words = mapOf("银行" to "háng", "行列" to "háng", "行业" to "háng", "行人" to "xíng",
                "行动" to "xíng", "行走" to "xíng", "行李" to "xíng", "行为" to "xíng"),
            neighbors = listOf(Neighbor(1, '银', "háng"))),
        '长' to Entry("cháng",
            words = mapOf("长短" to "cháng", "长城" to "cháng", "长久" to "cháng", "生长" to "zhǎng",
                "长大" to "zhǎng", "长辈" to "zhǎng", "家长" to "zhǎng", "成长" to "zhǎng"),
            neighbors = listOf(Neighbor(1, '家', "zhǎng"), Neighbor(1, '师', "zhǎng"))),
        '重' to Entry("zhòng",
            words = mapOf("重量" to "zhòng", "重要" to "zhòng", "沉重" to "zhòng", "重复" to "chóng",
                "重新" to "chóng", "重叠" to "chóng")),
        '还' to Entry("hái",
            words = mapOf("还有" to "hái", "还是" to "hái", "归还" to "huán", "返还" to "huán",
                "还击" to "huán", "还乡" to "huán"),
            neighbors = listOf(Neighbor(1, '书', "huán"))),
        '朝' to Entry("cháo",
            words = mapOf("朝气" to "zhāo", "朝夕" to "zhāo", "朝廷" to "cháo", "朝向" to "cháo",
                "王朝" to "cháo", "朝代" to "cháo")),
        '都' to Entry("dōu",
            words = mapOf("都是" to "dōu", "都有" to "dōu", "首都" to "dū", "都城" to "dū", "都市" to "dū")),
        '着' to Entry("zhe",
            words = mapOf("看着" to "zhe", "走着" to "zhe", "着急" to "zháo", "着火" to "zháo",
                "睡着" to "zháo", "着陆" to "zhuó", "着想" to "zhuó", "执着" to "zhuó")),
        '得' to Entry("de",
            words = mapOf("得到" to "dé", "获得" to "dé", "可得" to "děi", "得走" to "děi", "跑得快" to "de")),
        '了' to Entry("le", words = mapOf("了解" to "liǎo", "了结" to "liǎo", "了事" to "liǎo")),
        '发' to Entry("fā",
            words = mapOf("出发" to "fā", "发现" to "fā", "发生" to "fā", "头发" to "fà",
                "白发" to "fà", "发型" to "fà")),
        '为' to Entry("wéi",
            words = mapOf("作为" to "wéi", "成为" to "wéi", "行为" to "wéi", "因为" to "wèi",
                "为什么" to "wèi", "为了" to "wèi")),
        '相' to Entry("xiāng",
            words = mapOf("互相" to "xiāng", "相信" to "xiāng", "相当" to "xiāng", "相貌" to "xiàng",
                "照相" to "xiàng", "真相" to "xiàng", "照相机" to "xiàng")),
        '数' to Entry("shù",
            words = mapOf("数字" to "shù", "数目" to "shù", "数学" to "shù", "数落" to "shǔ", "数说" to "shǔ"),
            classics = mapOf("数见不鲜" to "shuò")),
        '降' to Entry("jiàng",
            words = mapOf("降落" to "jiàng", "下降" to "jiàng", "降雨" to "jiàng", "投降" to "xiáng",
                "降服" to "xiáng", "归降" to "xiáng")),
        '藏' to Entry("cáng",
            words = mapOf("躲藏" to "cáng", "隐藏" to "cáng", "藏书" to "cáng", "西藏" to "zàng",
                "宝藏" to "zàng", "藏族" to "zàng")),
        '乐' to Entry("lè",
            words = mapOf("快乐" to "lè", "欢乐" to "lè", "乐观" to "lè", "音乐" to "yuè",
                "乐曲" to "yuè", "乐队" to "yuè")),
        '恶' to Entry("è",
            words = mapOf("凶恶" to "è", "罪恶" to "è", "恶劣" to "è", "厌恶" to "wù", "可恶" to "wù"),
            classics = mapOf("恶心" to "ě")),
        '差' to Entry("chā",
            words = mapOf("差别" to "chā", "差异" to "chā", "差不多" to "chà", "差劲" to "chà",
                "出差" to "chāi", "差使" to "chāi"),
            classics = mapOf("参差" to "cī")),
        '薄' to Entry("bó",
            words = mapOf("薄弱" to "bó", "刻薄" to "bó", "单薄" to "bó", "薄纸" to "báo", "薄饼" to "báo"),
            classics = mapOf("薄荷" to "bò")),
        '参' to Entry("cān",
            words = mapOf("参加" to "cān", "参考" to "cān", "参与" to "cān", "人参" to "shēn", "海参" to "shēn"),
            classics = mapOf("参差" to "cēn")),
        '曾' to Entry("céng",
            words = mapOf("曾经" to "céng", "不曾" to "céng", "曾祖" to "zēng", "曾孙" to "zēng")),
        '乘' to Entry("chéng",
            words = mapOf("乘车" to "chéng", "乘法" to "chéng", "乘坐" to "chéng", "千乘" to "shèng", "史乘" to "shèng")),
        '传' to Entry("chuán",
            words = mapOf("传递" to "chuán", "传说" to "chuán", "传播" to "chuán", "流传" to "chuán",
                "传记" to "zhuàn", "列传" to "zhuàn", "外传" to "zhuàn")),
        '率' to Entry("lǜ",
            words = mapOf("效率" to "lǜ", "概率" to "lǜ", "频率" to "lǜ", "率领" to "shuài",
                "直率" to "shuài", "轻率" to "shuài")),
        '系' to Entry("xì",
            words = mapOf("关系" to "xì", "系统" to "xì", "联系" to "xì", "系鞋带" to "jì", "系上" to "jì")),
        '省' to Entry("shěng",
            words = mapOf("节省" to "shěng", "省份" to "shěng", "省心" to "shěng", "反省" to "xǐng",
                "省悟" to "xǐng", "归省" to "xǐng")),
        '宿' to Entry("sù",
            words = mapOf("住宿" to "sù", "宿舍" to "sù", "寄宿" to "sù", "一宿" to "xiǔ", "两宿" to "xiǔ"),
            classics = mapOf("星宿" to "xiù")),
        '骑' to Entry("qí",
            words = mapOf("骑马" to "qí", "骑车" to "qí", "车骑" to "jì", "铁骑" to "jì")),
        '说' to Entry("shuō",
            words = mapOf("说话" to "shuō", "说明" to "shuō", "游说" to "shuì", "说客" to "shuì")),
        '胜' to Entry("shèng",
            words = mapOf("胜利" to "shèng", "战胜" to "shèng", "名胜" to "shèng"),
            classics = mapOf("不胜" to "shēng")),
        '食' to Entry("shí",
            words = mapOf("饮食" to "shí", "食物" to "shí"),
            classics = mapOf("食其" to "yì", "食之" to "sì")),
        '中' to Entry("zhōng",
            words = mapOf("中间" to "zhōng", "中心" to "zhōng", "命中" to "zhòng", "中举" to "zhòng",
                "中奖" to "zhòng", "击中" to "zhòng")),
    )
}
