package io.legado.app.core.lang

/**
 * 繁简 / 异体字形归一纯 JVM 内核（纯规则、零平台依赖、确定性；不读配置 / 时钟 / 网络 /
 * 资源文件；同输入两次调用逐字段一致，记录与事件按原文扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕按调用方注入的一张单字符映射表逐字符扫描：命中表的字替换为归一字并计入
 * 替换数；未命中字原样保留并计入保留数；同键多值歧义整表拒绝、不猜选；键 / 值非单
 * 字符、表空、表条目超上限、输入空 / 超上限一律显式落 [VariantGlyphState.Rejected]，
 * 禁 `null`、禁默认值兜底、禁静默降级。
 *
 * 〔规格锚点〕输入长度上限沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
 * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符）；
 * 映射表条目上限无规格条文，属兜底口径，取值理由见 [VariantGlyphLimits.MAX_TABLE_ENTRIES]。
 *
 * 〔分工口径〕词级整段替换、保护区间跳过、方向字表与内置繁简 / 异体表归
 * `core/src/main/java/io/legado/app/core/lang/ScriptVariantMapper.kt`；空白 / 空行 /
 * 叠字标点折叠归 [TextNormalizer]；标点全半宽归 [PunctWidthNormalizer]；中文数字进位
 * 归 [NumeralNormalizer]。本件不改空白、不改标点宽度、不挂内置字表。
 *
 * 〔幂等口径〕单遍替换、不做闭包回代：对已归一成品再跑一次结果不变，前提是映射表的
 * 归一字不被再当作键（常规字形表口径：异体 / 繁体 → 正体，正体不入键）；成品不会被
 * 二次回扫。
 */
object VariantGlyphNormalizer {

    /**
     * 归一主入口：纯函数；先校验输入与映射表，再按原文左到右逐字符扫描替换。
     *
     * 校验顺序固定（前一档已定即返回拒绝，不继续洗）：① 输入空；② 输入超上限；
     * ③ 表空；④ 表条目超上限；⑤ 键非单字符；⑥ 值非单字符；⑦ 同键多值歧义。
     *
     * @param raw 待归一原文；空串落 [GlyphRejectReason.EMPTY_INPUT]，超上限落
     *   [GlyphRejectReason.OVERLONG_INPUT]。
     * @param entries 映射条目清单（键 = 原字，值 = 归一字）；按条目序校验，重复同键同值
     *   去重收录，同键不同值落 [GlyphRejectReason.AMBIGUOUS_KEY]；空表落
     *   [GlyphRejectReason.EMPTY_TABLE]，条目超 [VariantGlyphLimits.MAX_TABLE_ENTRIES]
     *   落 [GlyphRejectReason.TABLE_TOO_LARGE]。
     */
    fun normalize(raw: String, entries: List<Pair<String, String>>): VariantGlyphState {
        val events = mutableListOf<GlyphEvent>()

        if (raw.isEmpty()) {
            val detail = "输入为空串，无可归一对象，拒绝归一"
            return reject(raw, GlyphRejectReason.EMPTY_INPUT, detail, events)
        }
        if (raw.length > VariantGlyphLimits.MAX_INPUT_LENGTH) {
            val detail = "输入 ${raw.length} 字符 > 上限 ${VariantGlyphLimits.MAX_INPUT_LENGTH}，拒绝归一"
            return reject(raw, GlyphRejectReason.OVERLONG_INPUT, detail, events)
        }
        if (entries.isEmpty()) {
            val detail = "映射表为空，无可命中规则，拒绝归一"
            return reject(raw, GlyphRejectReason.EMPTY_TABLE, detail, events)
        }
        if (entries.size > VariantGlyphLimits.MAX_TABLE_ENTRIES) {
            val detail = "映射表 ${entries.size} 条 > 上限 ${VariantGlyphLimits.MAX_TABLE_ENTRIES}，拒绝归一"
            return reject(raw, GlyphRejectReason.TABLE_TOO_LARGE, detail, events)
        }

        entries.forEachIndexed { index, (key, _) ->
            if (key.length != 1) {
                val detail = "第 $index 条映射键「$key」长度 ${key.length}，非单字符，拒绝归一"
                return reject(raw, GlyphRejectReason.KEY_NOT_SINGLE_CHAR, detail, events)
            }
        }
        entries.forEachIndexed { index, (_, value) ->
            if (value.length != 1) {
                val detail = "第 $index 条映射值「$value」长度 ${value.length}，非单字符，拒绝归一"
                return reject(raw, GlyphRejectReason.VALUE_NOT_SINGLE_CHAR, detail, events)
            }
        }

        val resolved = LinkedHashMap<String, String>()
        for ((key, value) in entries) {
            val previous = resolved[key]
            if (previous != null && previous != value) {
                val detail = "同键「$key」映射到多个值：「$previous」与「$value」，歧义不猜，拒绝归一"
                return reject(raw, GlyphRejectReason.AMBIGUOUS_KEY, detail, events)
            }
            resolved.putIfAbsent(key, value)
        }

        val records = mutableListOf<GlyphRecord>()
        val out = StringBuilder(raw.length)
        var mappedCount = 0
        var retainedCount = 0

        raw.forEachIndexed { index, ch ->
            val key = ch.toString()
            val target = resolved[key]
            if (target != null) {
                val record = GlyphRecord(startIndex = index, original = key, normalized = target, mapped = true)
                records.add(record)
                events.add(GlyphEvent.Mapped(record))
                out.append(target)
                mappedCount++
            } else {
                val record = GlyphRecord(startIndex = index, original = key, normalized = key, mapped = false)
                records.add(record)
                events.add(GlyphEvent.Retained(record))
                out.append(ch)
                retainedCount++
            }
        }

        if (mappedCount == 0) {
            return VariantGlyphState.Unchanged(
                text = out.toString(),
                records = records.toList(),
                events = events.toList(),
            )
        }
        return VariantGlyphState.Normalized(
            text = out.toString(),
            records = records.toList(),
            mappedCount = mappedCount,
            retainedCount = retainedCount,
            events = events.toList(),
        )
    }

    /** 拒绝收口：末位追加拒绝事件，原始输入原样带回，不裁剪清洗。 */
    private fun reject(
        raw: String,
        reason: GlyphRejectReason,
        detail: String,
        events: MutableList<GlyphEvent>,
    ): VariantGlyphState.Rejected {
        events.add(GlyphEvent.Rejected(reason, detail))
        return VariantGlyphState.Rejected(raw, reason, detail, events.toList())
    }
}
