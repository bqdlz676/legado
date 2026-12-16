package io.legado.app.core.text.normalize

/**
 * 字面归一器：注入映射表 + 档位，输出归一后文本、改动标记与命中留痕。
 *
 * 为什么归 core：匹配层拿字面直配会被繁简 / 异体 / 避讳缺笔漏命中；本件在进匹配之前
 * 把字形统一成「正字 id」入口，不改匹配层源码，纯 JVM 无平台依赖。
 *
 * 〔匹配口径〕长键优先：同一位置先试最长源键，二字词「於戲」整体并为「呜呼」，
 * 不被单字键「於 / 戲」拆成两段；未命中的字符原样保留。
 *
 * 〔留痕口径〕[NormalizedText.hits] 逐条记规则 id、源形、目标形与原文本起止位置，
 * 供排查「这个字是被哪条口径改掉的」；归一后文本本身不带下标对齐承诺，变长映射的
 * 下标对齐归上层比对层处理。
 */
class TextNormalizer(
    tables: List<NormalizeTable>,
    private val profile: NormalizeProfile = NormalizeProfile.Default,
) {

    /** 当前档位启用的表；档位外的分组整表跳过，不参与匹配。 */
    private val activeTables: List<NormalizeTable> = tables.filter { profile.accepts(it.group) }

    /** 启用表内源键按长度降序：长键先试，保证二字词不被单字拆坏。 */
    private val keysByLengthDesc: List<CharSequence> = activeTables
        .flatMap { it.keysByLengthDesc }
        .sortedByDescending { it.length }

    /** 键 → 目标与归属组；重复键先注册的表优先，不静默覆盖后注册条目。 */
    private val resolved: Map<CharSequence, Resolved> = buildMap {
        for (table in activeTables) {
            for (key in table.keysByLengthDesc) {
                val target = table.lookup(key) ?: continue
                putIfAbsent(key, Resolved(target = target, group = table.group))
            }
        }
    }

    /**
     * 归一入口：空串直返恒等；逐位置先剥零宽，再试长键映射，都不中则原字直出。
     *
     * @param text 待归一原文；`null` 不接受，调用方空串走恒等快路径。
     * @return [NormalizedText]：归一后文本、[NormalizedText.changed] 标记、命中留痕列表。
     */
    fun normalize(text: String): NormalizedText {
        if (text.isEmpty()) return NormalizedText(text = text, changed = false, hits = emptyList())

        val hits = mutableListOf<NormalizeHit>()
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]

            // 零宽字符任何档位先剥：它不承载字面，留着只会切断同词。
            if (isZeroWidth(ch)) {
                hits += NormalizeHit(
                    ruleId = NormalizeRule.RULE_DROP_ZERO_WIDTH,
                    source = ch.toString(),
                    target = "",
                    start = i,
                    end = i + 1,
                )
                i += 1
                continue
            }

            val key = keysByLengthDesc.firstOrNull { text.regionMatches(i, it.toString(), 0, it.length) }
            if (key != null) {
                val entry = resolved.getValue(key)
                hits += NormalizeHit(
                    ruleId = ruleIdFor(entry.group),
                    source = key,
                    target = entry.target,
                    start = i,
                    end = i + key.length,
                )
                sb.append(entry.target)
                i += key.length
                continue
            }

            sb.append(ch)
            i += 1
        }

        val out = sb.toString()
        return NormalizedText(text = out, changed = out != text, hits = hits.toList())
    }

    /** 分组 → 规则 id：标点组挂 [NormalizeRule.UnifyPunct] 的规则 id，其余组用分组名留痕。 */
    private fun ruleIdFor(group: String): String = when (group) {
        NormalizeProfile.GROUP_PUNCT -> NormalizeRule.RULE_UNIFY_PUNCT
        else -> group
    }

    /** 当场解析结果内部载体：目标正字 + 归属分组。 */
    private data class Resolved(
        val target: CharSequence,
        val group: String,
    )

    companion object {
        /** 零宽字符码位表：零宽空格 / 连接 / 断连 / BOM / 词连接器；集中此处不散落魔法数。 */
        private val ZERO_WIDTH_CODES: Set<Int> = setOf(
            0x200B, // 零宽空格
            0x200C, // 零宽非连接符
            0x200D, // 零宽连接符
            0xFEFF, // BOM / 零宽不换行空格
            0x2060, // 词连接器
        )

        /** 零宽判定：码位落在上表即剥；其余不可见控制字符不归本件管。 */
        private fun isZeroWidth(ch: Char): Boolean = ch.code in ZERO_WIDTH_CODES

        /** 可变参数工厂：调用方按分组注入多张表，档位缺省走 [NormalizeProfile.Default]。 */
        fun of(
            vararg tables: NormalizeTable,
            profile: NormalizeProfile = NormalizeProfile.Default,
        ): TextNormalizer = TextNormalizer(tables = tables.toList(), profile = profile)
    }
}

/**
 * 归一结果（不可变纯数据）：归一后文本 + 是否改动 + 命中留痕。
 *
 * @param text 归一后文本；未改动时与原文同值。
 * @param changed 是否发生过映射 / 剔零宽；`false` 时 [hits] 必为空。
 * @param hits 命中留痕：规则 id、源形、目标形、原文本起止位置，按文中出现顺序排列。
 */
data class NormalizedText(
    val text: String,
    val changed: Boolean,
    val hits: List<NormalizeHit>,
)

/**
 * 单条命中留痕（不可变）：定位是哪条规则在原文哪个位置改了哪个字。
 *
 * @param ruleId 规则 id：繁简 / 异体 / 避讳分组名，或剔零宽 / 统一标点的固定规则 id。
 * @param source 被替换的源字形；剔零宽时为该零宽字符本身。
 * @param target 归一目标正字；剔零宽时为空串。
 * @param start 源形在原文的起始下标（含）。
 * @param end 源形在原文的结束下标（不含）。
 */
data class NormalizeHit(
    val ruleId: String,
    val source: CharSequence,
    val target: CharSequence,
    val start: Int,
    val end: Int,
)
