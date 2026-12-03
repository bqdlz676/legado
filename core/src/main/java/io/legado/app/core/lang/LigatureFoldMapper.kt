package io.legado.app.core.lang

/**
 * 连字展开与大小写折叠映射纯 JVM 内核（纯规则、零平台依赖、确定性；不读配置 / 时钟 /
 * 网络 / 资源文件；同输入两次调用逐字段一致，记录与事件按原文扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕按内置注册表（拉丁连字 + 特殊大小写折叠字形）逐字符扫描：命中字折叠为基本
 * 字母串并计入命中数；未命中字原样保留并计入保留数；不可逆折叠逐条标注依据。调用方可
 * 注入自定义条目扩展注册表；同键多值歧义整表拒绝、不猜选。
 *
 * 〔六类边界，全部落 sealed 分支，禁 `null` / 默认值兜底 / 静默降级〕
 * 1. 输入为空 → [FoldRejectReason.EMPTY_INPUT]；
 * 2. 输入长度超 [LigatureFoldLimits.MAX_INPUT_LENGTH] → [FoldRejectReason.OVERLONG_INPUT]；
 * 3. 含非映射字符 → 原样透传并计入保留数，不剥离、不猜近形；
 * 4. 映射不可逆（如 ß→ss）→ 记录标 `irreversible = true` 并带依据说明；
 * 5. 连续连字 → 逐位独立展开，记录按原文扫描序排列；
 * 6. 映射表容量超限 → [FoldRejectReason.TABLE_TOO_LARGE]，不静默裁条。
 *
 * 〔分工口径〕本件只做连字展开与大小写折叠；标点全半宽归 [PunctWidthNormalizer]，
 * 空白 / 空行 / 叠字标点折叠归 [TextNormalizer]，括号嵌套归 [BracketNestChecker]，
 * 繁简 / 异体表形归 [VariantGlyphNormalizer]，文本方向归 [TextDirectionResolver]，
 * 检索词切分与引号语法归 `core/src/main/java/io/legado/app/core/search/QueryNormalizer.kt`。
 * 本件不改标点、不改方向、不做词项切分、不挂繁简字表。
 *
 * 〔幂等口径〕单遍折叠、不做闭包回代：对已折叠成品再跑一次结果不变，前提是注册表的
 * 折叠结果不被再当作键（本件注册表只收连字 / 特殊字形 / 大写字母，基本字母小写不入键）；
 * 成品不会被二次回扫。
 */
object LigatureFoldMapper {

    /** 注册表条目内部形态：单字键 [source] → 折叠结果 [target]，带不可逆标注与依据。 */
    private data class RegistryEntry(
        val source: Char,
        val target: String,
        val irreversible: Boolean,
        val reason: String,
    )

    /** 内置拉丁连字（Unicode FB00–FB06）：展开为对应基本字母串，展开后无法还原原连字字形。 */
    private val LIGATURE_ENTRIES: List<RegistryEntry> = listOf(
        RegistryEntry('ﬀ', "ff", true, "连字 ﬀ 展开为 ff；基本字母串无法唯一还原原连字字形"),
        RegistryEntry('ﬁ', "fi", true, "连字 ﬁ 展开为 fi；基本字母串无法唯一还原原连字字形"),
        RegistryEntry('ﬂ', "fl", true, "连字 ﬂ 展开为 fl；基本字母串无法唯一还原原连字字形"),
        RegistryEntry('ﬃ', "ffi", true, "连字 ﬃ 展开为 ffi；基本字母串无法唯一还原原连字字形"),
        RegistryEntry('ﬄ', "ffl", true, "连字 ﬄ 展开为 ffl；基本字母串无法唯一还原原连字字形"),
        RegistryEntry('ﬅ', "ft", true, "连字 ﬅ 展开为 ft；基本字母串无法唯一还原原连字字形"),
        RegistryEntry('ﬆ', "st", true, "连字 ﬆ 展开为 st；基本字母串无法唯一还原原连字字形"),
    )

    /** 特殊大小写折叠字形：折叠为同音 / 近形基本字母串，替代方向不唯一，不可逆。 */
    private val SPECIAL_FOLD_ENTRIES: List<RegistryEntry> = listOf(
        RegistryEntry('ß', "ss", true, "德语 ß 折叠为 ss；ss 与 ß 方向不唯一，不可逆"),
        RegistryEntry('ẞ', "ss", true, "大写尖 S ẞ 折叠为 ss；ss 与 ẞ 方向不唯一，不可逆"),
        RegistryEntry('Æ', "ae", true, "连字大写 Æ 折叠为 ae；ae 与 Æ 方向不唯一，不可逆"),
        RegistryEntry('æ', "ae", true, "连字小写 æ 折叠为 ae；ae 与 æ 方向不唯一，不可逆"),
        RegistryEntry('Œ', "oe", true, "连字大写 Œ 折叠为 oe；oe 与 Œ 方向不唯一，不可逆"),
        RegistryEntry('œ', "oe", true, "连字小写 œ 折叠为 oe；oe 与 œ 方向不唯一，不可逆"),
        RegistryEntry('Å', "a", true, "带环大写 Å 折叠为 a；a 与 Å 方向不唯一，不可逆"),
        RegistryEntry('å', "a", true, "带环小写 å 折叠为 a；a 与 å 方向不唯一，不可逆"),
        RegistryEntry('Ø', "o", true, "斜杠大写 Ø 折叠为 o；o 与 Ø 方向不唯一，不可逆"),
        RegistryEntry('ø', "o", true, "斜杠小写 ø 折叠为 o；o 与 ø 方向不唯一，不可逆"),
        RegistryEntry('Þ', "th", true, "大写 Thorn Þ 折叠为 th；th 与 Þ 方向不唯一，不可逆"),
        RegistryEntry('þ', "th", true, "小写 Thorn þ 折叠为 th；th 与 þ 方向不唯一，不可逆"),
        RegistryEntry('Ð', "d", true, "大写 Eth Ð 折叠为 d；d 与 Ð 方向不唯一，不可逆"),
        RegistryEntry('ð', "d", true, "小写 Eth ð 折叠为 d；d 与 ð 方向不唯一，不可逆"),
        RegistryEntry('ı', "i", true, "无点小写 ı 折叠为 i；i 与 ı 方向不唯一，不可逆"),
        RegistryEntry('İ', "i", true, "带点大写 İ 折叠为 i；i 与 İ 方向不唯一，不可逆"),
    )

    /** ASCII 大写 A–Z 简单大小写折叠：不按区域性大小写规则，结果确定；原大小写信息不保留。 */
    private val ASCII_CASE_ENTRIES: List<RegistryEntry> =
        ('A'..'Z').map { upper ->
            RegistryEntry(
                source = upper,
                target = upper.lowercaseChar().toString(),
                irreversible = true,
                reason = "ASCII 大写按简单大小写映射折叠为小写；原大小写信息不保留，不可逆",
            )
        }

    /** 内置注册表：键为单字符，值为折叠结果；查表只认这一张表，别处不许另造别名。 */
    private val BUILTIN: Map<Char, RegistryEntry> =
        (LIGATURE_ENTRIES + SPECIAL_FOLD_ENTRIES + ASCII_CASE_ENTRIES)
            .associateBy { it.source }

    /**
     * 折叠主入口：纯函数；先校验输入与注册表，再按原文左到右逐字符扫描折叠。
     *
     * 校验顺序固定（前一档已定即返回拒绝，不继续洗）：① 输入空；② 输入超上限；
     * ③ 条目合计超上限；④ 注入键非单字符；⑤ 注入值为空；⑥ 同键多值歧义。
     *
     * @param raw 待折叠原文；空串落 [FoldRejectReason.EMPTY_INPUT]，超上限落
     *   [FoldRejectReason.OVERLONG_INPUT]。
     * @param customEntries 自定义折叠条目清单（键 = 原字，值 = 折叠结果）；按条目序校验，
     *   与内置表同键同值去重收录，同键不同值落 [FoldRejectReason.AMBIGUOUS_KEY]。
     */
    fun fold(raw: String, customEntries: List<Pair<String, String>> = emptyList()): LigatureFoldState {
        val events = mutableListOf<FoldEvent>()

        if (raw.isEmpty()) {
            val detail = "输入为空串，无可折叠对象，拒绝折叠"
            return reject(raw, FoldRejectReason.EMPTY_INPUT, detail, events)
        }
        if (raw.length > LigatureFoldLimits.MAX_INPUT_LENGTH) {
            val detail = "输入 ${raw.length} 字符 > 上限 ${LigatureFoldLimits.MAX_INPUT_LENGTH}，拒绝折叠"
            return reject(raw, FoldRejectReason.OVERLONG_INPUT, detail, events)
        }
        if (BUILTIN.size + customEntries.size > LigatureFoldLimits.MAX_TABLE_ENTRIES) {
            val detail = "映射表 ${BUILTIN.size + customEntries.size} 条 > 上限 " +
                "${LigatureFoldLimits.MAX_TABLE_ENTRIES}，拒绝折叠"
            return reject(raw, FoldRejectReason.TABLE_TOO_LARGE, detail, events)
        }

        customEntries.forEachIndexed { index, (key, _) ->
            if (key.length != 1) {
                val detail = "第 $index 条映射键「$key」长度 ${key.length}，非单字符，拒绝折叠"
                return reject(raw, FoldRejectReason.KEY_NOT_SINGLE_CHAR, detail, events)
            }
        }
        customEntries.forEachIndexed { index, (_, value) ->
            if (value.isEmpty()) {
                val detail = "第 $index 条映射值为空串，不产出空替代，拒绝折叠"
                return reject(raw, FoldRejectReason.VALUE_EMPTY, detail, events)
            }
        }

        val resolved = LinkedHashMap<Char, RegistryEntry>()
        BUILTIN.forEach { (key, entry) -> resolved[key] = entry }
        customEntries.forEachIndexed { index, (key, value) ->
            val ch = key[0]
            val previous = resolved[ch]
            if (previous != null && previous.target != value) {
                val detail = "同键「$key」映射到多个值：「${previous.target}」与「$value」，歧义不猜，拒绝折叠"
                return reject(raw, FoldRejectReason.AMBIGUOUS_KEY, detail, events)
            }
            resolved.putIfAbsent(
                ch,
                RegistryEntry(ch, value, true, "自定义条目折叠为 $value；调用方需自行确认是否可逆"),
            )
        }

        val records = mutableListOf<FoldRecord>()
        val out = StringBuilder(raw.length)
        var mappedCount = 0
        var retainedCount = 0
        var irreversibleCount = 0

        raw.forEachIndexed { index, ch ->
            val entry = resolved[ch]
            if (entry != null) {
                val record = FoldRecord(
                    startIndex = index,
                    original = ch.toString(),
                    folded = entry.target,
                    irreversible = entry.irreversible,
                    reason = entry.reason,
                )
                records.add(record)
                events.add(FoldEvent.Mapped(record))
                out.append(entry.target)
                mappedCount++
                if (entry.irreversible) irreversibleCount++
            } else {
                val record = FoldRecord(
                    startIndex = index,
                    original = ch.toString(),
                    folded = ch.toString(),
                    irreversible = false,
                    reason = "非映射字符，原样透传并计入保留数",
                )
                records.add(record)
                events.add(FoldEvent.Retained(record))
                out.append(ch)
                retainedCount++
            }
        }

        if (mappedCount == 0) {
            return LigatureFoldState.Unchanged(
                text = out.toString(),
                records = records.toList(),
                events = events.toList(),
            )
        }
        return LigatureFoldState.Normalized(
            text = out.toString(),
            records = records.toList(),
            mappedCount = mappedCount,
            retainedCount = retainedCount,
            irreversibleCount = irreversibleCount,
            events = events.toList(),
        )
    }

    /** 拒绝收口：末位追加拒绝事件，原始输入原样带回，不裁剪清洗。 */
    private fun reject(
        raw: String,
        reason: FoldRejectReason,
        detail: String,
        events: MutableList<FoldEvent>,
    ): LigatureFoldState.Rejected {
        events.add(FoldEvent.Rejected(reason, detail))
        return LigatureFoldState.Rejected(raw, reason, detail, events.toList())
    }
}
