package io.legado.app.core.bootstrap

/**
 * 装配顺序与依赖常量表。
 *
 * 为什么顺序收口在本件：启动链按表序逐域接线，先后次序一旦散落进各 builder，后续插域 /
 * 调序无人能一眼看清前置关系；本表是顺序与依赖的唯一来源，自检件 [CoreBootstrapCheck]
 * 与单测都回源这里断言。
 *
 * 顺序理由逐条写在 [ORDER] 注释里：调序前必须先读懂该域为什么排在这个位置。
 */
object CoreWiringTable {

    const val DICT_CHAR = "dictChar"
    const val DICT_CI = "dictCi"
    const val NORMALIZE = "normalize"
    const val SORTKEY = "sortkey"
    const val SENTENCE = "sentence"
    const val GLOSSARY = "glossary"
    const val SKELETON = "skeleton"
    const val ALLUSION = "allusion"
    const val REF = "ref"
    const val NOTES = "notes"
    const val POSITION = "position"
    const val SESSION_SNAPSHOT = "sessionSnapshot"
    const val EVENTS = "events"
    const val DISAMBIGUATE = "disambiguate"
    const val BOOK_CATALOG = "bookCatalog"
    const val TOPICS = "topics"
    const val DEITY = "deity"
    const val SUGGEST = "suggest"
    const val PACK_RESOLVER = "packResolver"
    const val GANZHI = "ganzhi"

    /**
     * 装配顺序（先后即接线次序）。
     *
     * 1. [DICT_CHAR] 字书底表先行：[SORTKEY] 的主音回调挂它，后装就没有可挂的表。
     * 2. [DICT_CI] 词条库与字书平行，互不持表，紧随字书之后便于启动早期词典可用。
     * 3. [NORMALIZE] 字面归一先于排序 / 匹配：下游取键、命中匹配都应吃统一后的正字，
     *    若归一后装，前序域会按异体 / 繁简字面各算一遍口径。
     * 4. [SORTKEY] 排序键依赖 [DICT_CHAR] 给主音；排在归一之后，键面口径与归一一致。
     * 5. [SENTENCE] 句读切分不依赖字典资产，放文本基础层末尾，供上层分段引用。
     * 6. [GLOSSARY] 跨类词条扫描器，独立读资产，排在纯文本基础层之后。
     * 7. [SKELETON] 卷篇骨架，供书目 / 阅读层按书定位卷次。
     * 8. [ALLUSION] 典故索引在骨架之后；典故回链需落回书目卷次口径。
     * 9. [REF] 典章 / 类书引用索引，独立读资产，紧随典故层。
     * 10. [NOTES] 注疏锚索引；依赖书目书名列口径，故排在书目骨架之后。
     * 11. [POSITION] 阅读位置恢复为纯算术对象，不读资产，放在阅读层入口前。
     * 12. [SESSION_SNAPSHOT] 会话快照持久化消费者；持久化端口由接线层注入，缺端口则槽位
     *     置 null 走降级，不放假实现。紧随位置恢复，同属阅读层落记忆链路。
     * 13. [EVENTS] 人物出场分片索引；查询期再按需加载单片，装配期只读索引文本。
     * 13. [DISAMBIGUATE] 同名消歧打分器为纯函数对象，排在人物事件层之后，供其调裁决。
     * 14. [BOOK_CATALOG] 书目元数据目录，供书架 / 阅读层取书元信息。
     * 15. [TOPICS] 专题目录；需目录列举接缝，当前未接，占位保留顺序位。
     * 16. [DEITY] 神祇层；对应 core 包尚未落盘，占位保留顺序位。
     * 17. [SUGGEST] 搜索建议合并器为纯函数对象，排在各候选域之后，供其编排召回。
     * 18. [PACK_RESOLVER] 数据包解析器接内置源与磁盘口；放在最后，避免包层索引先于内置资产就位。
     * 19. [GANZHI] 干支换算为纯算术对象，无资产依赖，收尾装配。
     */
    val ORDER: List<String> = listOf(
        DICT_CHAR,
        DICT_CI,
        NORMALIZE,
        SORTKEY,
        SENTENCE,
        GLOSSARY,
        SKELETON,
        ALLUSION,
        REF,
        NOTES,
        POSITION,
        SESSION_SNAPSHOT,
        EVENTS,
        DISAMBIGUATE,
        BOOK_CATALOG,
        TOPICS,
        DEITY,
        SUGGEST,
        PACK_RESOLVER,
        GANZHI,
    )

    /**
     * 域 → 前置域清单。只登记真实的内部持表 / 回调依赖；纯资产读取、纯函数对象不挂依赖。
     *
     * [SORTKEY] 依赖 [DICT_CHAR]：排序键的音序段逐字取字书主音，字书未接上时排序键
     * 失去音序来源，应跳过而不是拿空回调硬造键。
     */
    val DEPENDENCIES: Map<String, List<String>> = mapOf(
        SORTKEY to listOf(DICT_CHAR),
    )

    /**
     * 最低保障域：同一 [io.legado.app.core.data.source.AssetSource] 下必须接上的核心能力；
     * 缺一个即自检 [CoreBootstrapCheck.CheckResult.ok] = false 并点名。
     *
     * 选口口径：字书（字面查询底线）、句读（分段底线）、骨架（卷次定位底线）、
     * 人物事件（出场定位底线）；其余域缺失可降级，这四件缺了阅读主链不成立。
     */
    val MINIMAL_GUARD: List<String> = listOf(DICT_CHAR, SENTENCE, SKELETON, EVENTS)

    /**
     * 校验 [DEPENDENCIES] 声明的前置域在 [ORDER] 中确实排在本域之前。
     *
     * @return 违规域名清单；空表表示顺序满足全部声明依赖
     */
    fun violations(): List<String> {
        val index = ORDER.withIndex().associate { it.value to it.index }
        val out = LinkedHashSet<String>()
        DEPENDENCIES.forEach { (domain, deps) ->
            val domainIdx = index[domain] ?: return@forEach
            deps.forEach { dep ->
                val depIdx = index[dep] ?: return@forEach
                if (depIdx >= domainIdx) out += domain
            }
        }
        return out.toList()
    }
}
