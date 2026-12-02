package io.legado.app.core.settings

import java.text.Normalizer

/**
 * 设置项搜索与结果排序索引（纯 JVM 内核，零平台依赖）。
 *
 * 为什么存在：设置页需要在一批设置项里按关键词「查得到、排得准、空查询有兜底」。
 * 匹配、打分、名次、高亮区间全部是不依赖存储与 UI 的纯状态演算；沉到 core 可被纯 JVM
 * 单测，接线层只下发一次清单与查询、拿回 sealed 结论，不自己推断命中与排序。本件不读写
 * 存储、不读时钟、不碰网络、不持有全局状态，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 与同目录 [SettingDependencyResolver] 的分工（W22 冲突矩阵见交付报告）：后者做四层依赖
 * 联动（互斥 / 置灰 / 联动回落），本件只做文本检索与排序，不消费也不修改依赖状态。
 *
 * 匹配口径（写死，保证同输入两次走同一分支、结果一致）：
 * 1. 归一：NFKC 折叠全角 / 半角与兼容字符 → 小写 → 去首尾空白；查询内部空白在匹配前剔除。
 * 2. 命中域优先级：标题 > 别名 > 说明（副标题）；同域内：全等 > 连续子串 > 拼音首字母 > 词内跳字。
 * 3. 拼音首字母：内置常用小表，未收录字按原名原样保留进首字母串；查询含汉字时不走拼音通路。
 * 4. 排序：先按命中档次，再按命中起始下标，最后按输入序号稳定序；同分并列不替选。
 * 5. 被依赖项隐藏的项仍参与匹配，但在命中结果里显式标记 [SearchHit.hidden]，不静默剔除。
 * 6. 查询按字面处理：全程只用 `contains` / `indexOf` / 字符相等比较，绝不把查询编译成正则。
 */
object SettingsSearchIndex {

    /**
     * 查询串长度上限（字符数，按归一前原文计）。
     *
     * 兜底 + 理由：任务书点名「超长查询（200 字）」为必覆盖边界；设置页查询框不存在长文输入
     * 场景，200 字已远超正常关键词长度。超限走 [SearchVerdict.QueryTooLong] 封闭结论，不截断、
     * 不抛异常。规格切片未给设置搜索的字数上限（切片-13 仅描述书架搜索），故为兜底取值。
     */
    const val MAX_QUERY_LENGTH: Int = 200

    /**
     * 单次返回命中上限（条）。
     *
     * 兜底 + 理由：设置页首屏候选列表需可滚动，超量候选由接线层分页；全量打分后只截顶返回，
     * 10 万级清单也只遍历一次。规格切片未给设置搜索的候选条数，故为兜底取值。
     */
    const val MAX_RESULTS: Int = 50

    /** 一条设置项声明（搜索清单的一行）；字段均可空语义由调用侧保证，本件不做存储侧校验。 */
    data class SettingItem(
        /** 稳定键；同键重复走 [SearchVerdict.DuplicateKey] 封闭结论，不静默去重。 */
        val key: String,
        /** 设置项标题；第一命中域。 */
        val title: String,
        /** 副标题 / 说明文字；第三命中域。 */
        val subtitle: String,
        /** 分组名；命中结果原样回带为分组标签。 */
        val group: String,
        /** 别名表；第二命中域，可空表。 */
        val aliases: List<String> = emptyList(),
        /** 是否被依赖项隐藏；true 时仍参与匹配，命中结果里显式标记。 */
        val hiddenByDependency: Boolean = false,
    )

    /** 高亮区间：半开区间 [start, endExclusive)，下标基于归一后用于比较的文本。 */
    data class HighlightSpan(
        /** 命中起始下标（含）。 */
        val start: Int,
        /** 命中结束下标（不含）。 */
        val endExclusive: Int,
    )

    /**
     * 命中位置封闭族：标题命中、别名命中、说明命中三选一；每族带高亮区间。
     * 别名命中额外回带被命中的原别名，供接线层区分多个别名中的哪一个。
     */
    sealed interface MatchZone {
        /** 标题命中；[spans] 为标题上的高亮区间。 */
        data class Title(val spans: List<HighlightSpan>) : MatchZone

        /** 别名命中；[alias] 为被命中的原别名，[spans] 为该别名上的高亮区间。 */
        data class Alias(val alias: String, val spans: List<HighlightSpan>) : MatchZone

        /** 说明命中；[spans] 为副标题上的高亮区间。 */
        data class Subtitle(val spans: List<HighlightSpan>) : MatchZone
    }

    /**
     * 命中档次封闭枚举；序数即排序优先级（小者靠前）。新增档次必须插在既有档次之间并复核
     * 既有单测的名次断言。
     */
    enum class MatchTier {
        /** 标题全等。 */
        TITLE_EXACT,

        /** 标题连续子串。 */
        TITLE_SUBSTRING,

        /** 标题拼音首字母连续命中。 */
        TITLE_PINYIN,

        /** 标题词内跳字（子序列）命中。 */
        TITLE_SKIP,

        /** 别名全等。 */
        ALIAS_EXACT,

        /** 别名连续子串。 */
        ALIAS_SUBSTRING,

        /** 别名拼音首字母连续命中。 */
        ALIAS_PINYIN,

        /** 别名词内跳字命中。 */
        ALIAS_SKIP,

        /** 说明连续子串。 */
        SUBTITLE_SUBSTRING,

        /** 说明词内跳字命中。 */
        SUBTITLE_SKIP,
    }

    /** 单条命中结果；不可变，[rank] 为 1 起步的名次。 */
    data class SearchHit(
        /** 被命中的设置项。 */
        val item: SettingItem,
        /** 名次（1 起步）；排序并列时按输入序号稳定收口。 */
        val rank: Int,
        /** 命中档次。 */
        val tier: MatchTier,
        /** 命中位置与高亮区间。 */
        val zone: MatchZone,
        /** 分组标签，原样取自 [SettingItem.group]。 */
        val groupLabel: String,
        /** 是否被依赖项隐藏；与 [SettingItem.hiddenByDependency] 对齐。 */
        val hidden: Boolean,
    )

    /**
     * 搜索结果封闭族：有命中、空清单、空 / 纯空白查询、无命中、超长查询、同键重复各带上下文；
     * 禁 null、禁静默降级、禁空白态。
     */
    sealed interface SearchVerdict {
        /** 有命中：[hits] 已按档次 / 起始下标 / 输入序排序并截顶到 [MAX_RESULTS]。 */
        data class Matched(val hits: List<SearchHit>) : SearchVerdict

        /** 空清单：清单本身为空；查询态一并回带，供接线层区分空搜索框与空目录。 */
        data class EmptyCatalog(val query: String) : SearchVerdict

        /** 空 / 纯空白查询：按「分组名升序 → 输入序号」兜底返回全部项，不做关键词过滤。 */
        data class BlankQuery(val items: List<SettingItem>) : SearchVerdict

        /** 无命中：清单非空、查询非空，但没有任何项被命中。 */
        data class NoMatch(val query: String) : SearchVerdict

        /** 超长查询：[actualLength] 为归一前原文长度，[limit] 为 [MAX_QUERY_LENGTH]。 */
        data class QueryTooLong(val actualLength: Int, val limit: Int) : SearchVerdict

        /** 同键重复：[key] 为重复稳定键，[firstIndex] / [secondIndex] 为首次与再次出现的下标。 */
        data class DuplicateKey(
            val key: String,
            val firstIndex: Int,
            val secondIndex: Int,
        ) : SearchVerdict
    }

    /**
     * 对一份设置项清单执行一次搜索。纯函数：同输入两次结果一致；不读时钟、不读写存储、
     * 不碰全局状态；查询一律按字面处理，不编译正则。
     *
     * @param items 设置项清单；顺序即输入序号，并列名次的稳定兜底依据
     * @param query 用户查询串；空串与纯空白走 [SearchVerdict.BlankQuery] 兜底
     */
    fun search(items: List<SettingItem>, query: String): SearchVerdict {
        if (items.isEmpty()) return SearchVerdict.EmptyCatalog(query)

        findDuplicateKey(items)?.let { return it }

        if (query.length > MAX_QUERY_LENGTH) {
            return SearchVerdict.QueryTooLong(query.length, MAX_QUERY_LENGTH)
        }

        val normalizedQuery = normalizeQuery(query)
        if (normalizedQuery.isEmpty()) {
            val fallback = items.mapIndexed { index, item -> index to item }
                .sortedWith(compareBy({ it.second.group }, { it.first }))
                .map { it.second }
            return SearchVerdict.BlankQuery(fallback)
        }

        val matched = mutableListOf<ScoredHit>()
        items.forEachIndexed { index, item ->
            evaluate(item, normalizedQuery, index)?.let { matched.add(it) }
        }

        if (matched.isEmpty()) return SearchVerdict.NoMatch(query)

        matched.sortWith(
            compareBy(
                { it.tier.ordinal },
                { it.start },
                { it.inputIndex },
            ),
        )

        val hits = matched.take(MAX_RESULTS).mapIndexed { position, scored ->
            SearchHit(
                item = scored.item,
                rank = position + 1,
                tier = scored.tier,
                zone = scored.zone,
                groupLabel = scored.item.group,
                hidden = scored.item.hiddenByDependency,
            )
        }
        return SearchVerdict.Matched(hits)
    }

    /** 同键重复检测：返回首处重复的封闭结论；无重复返回 null。 */
    private fun findDuplicateKey(items: List<SettingItem>): SearchVerdict.DuplicateKey? {
        val seen = mutableMapOf<String, Int>()
        items.forEachIndexed { index, item ->
            val first = seen.putIfAbsent(item.key, index)
            if (first != null) return SearchVerdict.DuplicateKey(item.key, first, index)
        }
        return null
    }

    /** 单项最佳命中：逐域逐档评估后取档次最靠前的一条；无命中返回 null。 */
    private fun evaluate(item: SettingItem, query: String, inputIndex: Int): ScoredHit? {
        val candidates = mutableListOf<ScoredHit>()

        matchText(item.title, query, allowPinyin = true)?.let { outcome ->
            candidates.add(
                ScoredHit(
                    item = item,
                    tier = titleTier(outcome.mode),
                    zone = MatchZone.Title(outcome.spans),
                    start = outcome.start,
                    inputIndex = inputIndex,
                ),
            )
        }
        item.aliases.forEach { alias ->
            matchText(alias, query, allowPinyin = true)?.let { outcome ->
                candidates.add(
                    ScoredHit(
                        item = item,
                        tier = aliasTier(outcome.mode),
                        zone = MatchZone.Alias(alias, outcome.spans),
                        start = outcome.start,
                        inputIndex = inputIndex,
                    ),
                )
            }
        }
        matchText(item.subtitle, query, allowPinyin = false)?.let { outcome ->
            candidates.add(
                ScoredHit(
                    item = item,
                    tier = subtitleTier(outcome.mode),
                    zone = MatchZone.Subtitle(outcome.spans),
                    start = outcome.start,
                    inputIndex = inputIndex,
                ),
            )
        }

        if (candidates.isEmpty()) return null
        return candidates.minWith(
            compareBy({ it.tier.ordinal }, { it.start }, { it.inputIndex }),
        )
    }

    /** 标题域档次映射；说明域无全等与拼音通路，映射时回落子串 / 跳字档。 */
    private fun titleTier(mode: Mode): MatchTier = when (mode) {
        Mode.EXACT -> MatchTier.TITLE_EXACT
        Mode.SUBSTRING -> MatchTier.TITLE_SUBSTRING
        Mode.PINYIN -> MatchTier.TITLE_PINYIN
        Mode.SKIP -> MatchTier.TITLE_SKIP
    }

    /** 别名域档次映射。 */
    private fun aliasTier(mode: Mode): MatchTier = when (mode) {
        Mode.EXACT -> MatchTier.ALIAS_EXACT
        Mode.SUBSTRING -> MatchTier.ALIAS_SUBSTRING
        Mode.PINYIN -> MatchTier.ALIAS_PINYIN
        Mode.SKIP -> MatchTier.ALIAS_SKIP
    }

    /** 说明域档次映射：全等按连续子串收口，拼音不参与说明域。 */
    private fun subtitleTier(mode: Mode): MatchTier = when (mode) {
        Mode.EXACT, Mode.SUBSTRING -> MatchTier.SUBTITLE_SUBSTRING
        Mode.PINYIN -> MatchTier.SUBTITLE_SUBSTRING
        Mode.SKIP -> MatchTier.SUBTITLE_SKIP
    }

    /** 单文本命中模式；同域内按枚举序排优先级。 */
    private enum class Mode { EXACT, SUBSTRING, PINYIN, SKIP }

    /** 单文本评估结果：模式、高亮区间、起始下标。 */
    private data class Outcome(
        val mode: Mode,
        val spans: List<HighlightSpan>,
        val start: Int,
    )

    /**
     * 逐模式评估一段文本：全等 → 连续子串 → 拼音首字母 → 词内跳字；返回最先命中的模式。
     * [allowPinyin] 为 false 时跳过拼音通路（说明域防长文本噪声首字母误命中）。
     */
    private fun matchText(text: String, query: String, allowPinyin: Boolean): Outcome? {
        val norm = normalizeField(text)
        if (norm.isEmpty()) return null

        if (norm == query) {
            return Outcome(Mode.EXACT, fullSpan(norm), start = 0)
        }
        contiguousSpan(norm, query)?.let { (start, end) ->
            return Outcome(Mode.SUBSTRING, listOf(HighlightSpan(start, end)), start)
        }
        if (allowPinyin && isLatinLetters(query)) {
            pinyinOutcome(norm, query)?.let { return it }
        }
        skipSpans(norm, query)?.let { spans ->
            return Outcome(Mode.SKIP, spans, spans.first().start)
        }
        return null
    }

    /** 连续子串命中：返回归一文本上的 [start, end)；未命中返回 null。纯 `indexOf`，不编译正则。 */
    private fun contiguousSpan(normText: String, query: String): Pair<Int, Int>? {
        val start = normText.indexOf(query)
        if (start < 0) return null
        return start to start + query.length
    }

    /** 词内跳字（子序列）命中：查询字符按序出现在文本中；返回逐字高亮区间；未命中返回 null。 */
    private fun skipSpans(normText: String, query: String): List<HighlightSpan>? {
        if (query.isEmpty()) return null
        var qi = 0
        val spans = mutableListOf<HighlightSpan>()
        normText.forEachIndexed { i, c ->
            if (qi < query.length && c == query[qi]) {
                spans.add(HighlightSpan(i, i + 1))
                qi++
            }
        }
        return if (qi == query.length) spans else null
    }

    /**
     * 拼音首字母连续命中：首字母串上连续命中后，把覆盖范围映射回原文字符的逐字区间；
     * 未收录字按原名原样保留进首字母串，不丢弃。
     */
    private fun pinyinOutcome(normText: String, query: String): Outcome? {
        val pairs = initialPairs(normText)
        val initials = pairs.map { it.first }.joinToString("")
        val start = initials.indexOf(query)
        if (start < 0) return null
        val covered = pairs.subList(start, start + query.length)
        val spans = covered.map { (_, originalIndex) ->
            HighlightSpan(originalIndex, originalIndex + 1)
        }
        return Outcome(Mode.PINYIN, spans, spans.first().start)
    }

    /** 查询是否为纯拉丁字母；含汉字 / 数字 / 符号时不走拼音通路。 */
    private fun isLatinLetters(query: String): Boolean =
        query.isNotEmpty() && query.all { it in 'a'..'z' }

    /** 查询归一：NFKC 折全半角 → 小写 → 去首尾与内部空白；空白按字符逐条过滤，不编译正则。 */
    private fun normalizeQuery(raw: String): String =
        normalizeField(raw).filterNot { it.isWhitespace() }

    /** 文本归一：NFKC 折全半角与兼容字符 → 小写 → 去首尾空白。NFKC 同时把全角空格折为普通空格。 */
    private fun normalizeField(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC).lowercase().trim()

    /** 整串高亮区间（全等命中时回带整段）。 */
    private fun fullSpan(normText: String): List<HighlightSpan> =
        if (normText.isEmpty()) emptyList() else listOf(HighlightSpan(0, normText.length))

    /** 拼音首字母小表：仅收设置页高频字；未收录字由 [initialPairs] 按原名原样保留。 */
    private val PINYIN_INITIALS: Map<Char, Char> = mapOf(
        '字' to 'z', '号' to 'h', '大' to 'd', '小' to 'x', '体' to 't', '主' to 'z',
        '题' to 't', '颜' to 'y', '色' to 's', '亮' to 'l', '度' to 'd', '音' to 'y',
        '量' to 'l', '缓' to 'h', '存' to 'c', '下' to 'x', '载' to 'z', '同' to 't',
        '步' to 'b', '书' to 's', '架' to 'j', '发' to 'f', '现' to 'x', '阅' to 'y',
        '读' to 'd', '翻' to 'f', '页' to 'y', '横' to 'h', '竖' to 's', '行' to 'x',
        '距' to 'j', '缩' to 's', '进' to 'j', '背' to 'b', '景' to 'j', '纸' to 'z',
        '张' to 'z', '护' to 'h', '眼' to 'y', '夜' to 'y', '间' to 'j', '系' to 'x',
        '统' to 't', '通' to 't', '知' to 'z', '提' to 't', '醒' to 'x', '关' to 'g',
        '于' to 'y', '版' to 'b', '本' to 'b', '隐' to 'y', '私' to 's', '协' to 'x',
        '议' to 'y', '账' to 'z', '登' to 'd', '录' to 'l', '语' to 'y', '言' to 'y',
        '时' to 's', '日' to 'r', '期' to 'q', '备' to 'b', '份' to 'f', '恢' to 'h',
        '复' to 'f', '重' to 'c', '置' to 'z', '默' to 'm', '认' to 'r', '高' to 'g',
        '级' to 'j', '显' to 'x', '示' to 's', '声' to 's', '振' to 'z', '网' to 'w',
        '络' to 'l', '清' to 'q', '除' to 'c', '搜' to 's', '排' to 'p', '序' to 'x',
        '标' to 'b', '签' to 'q', '分' to 'f', '类' to 'l', '管' to 'g', '理' to 'l',
        '删' to 's', '添' to 't', '加' to 'j', '编' to 'b', '辑' to 'j', '自' to 'z',
        '动' to 'd', '手' to 's', '开' to 'k', '启' to 'q', '闭' to 'b', '明' to 'm',
        '暗' to 'a', '深' to 's', '浅' to 'q', '前' to 'q', '后' to 'h', '左' to 'z',
        '右' to 'y', '上' to 's', '新' to 'x', '旧' to 'j', '平' to 'p', '滑' to 'h',
        '滚' to 'g', '画' to 'h', '效' to 'x', '果' to 'g', '模' to 'm', '式' to 's',
        '态' to 't', '允' to 'y', '许' to 'x', '禁' to 'j', '止' to 'z', '权' to 'q',
        '限' to 'x', '位' to 'w', '相' to 'x', '机' to 'j', '麦' to 'm', '联' to 'l',
        '历' to 'l', '电' to 'd', '话' to 'h', '设' to 's', '信' to 'x',
        '息' to 'x', '充' to 'c', '蓝' to 'l', '牙' to 'y', '热' to 'r', '点' to 'd',
        '据' to 'j', '漫' to 'm', '游' to 'y', '定' to 'd', '址' to 'z', '城' to 'c',
        '市' to 's', '省' to 'f', '国' to 'g', '家' to 'j', '姓' to 'x', '名' to 'm',
        '年' to 'n', '龄' to 'l', '性' to 'x', '别' to 'b', '职' to 'z', '业' to 'y',
        '校' to 'x', '源' to 'y', '史' to 's', '笔' to 'b', '记' to 'j', '摘' to 'z',
        '批' to 'p', '注' to 'z', '划' to 'h', '顶' to 'd', '藏' to 'c', '最' to 'z',
        '近' to 'j', '导' to 'd', '入' to 'r', '享' to 'x', '制' to 'z', '查' to 'c',
        '找' to 'z', '替' to 't', '换' to 'h', '写' to 'x', '符' to 'f', '拼' to 'p',
        '繁' to 'f', '简' to 'j', '适' to 's', '配' to 'p', '型' to 'x', '屏' to 'p',
        '幕' to 'm', '宽' to 'k', '圆' to 'y', '阴' to 'y', '影' to 'y', '透' to 't',
        '糊' to 'h', '光' to 'g', '线' to 'x', '温' to 'w', '暖' to 'n', '冷' to 'l',
        '月' to 'y', '辰' to 'c', '火' to 'h', '停' to 't', '续' to 'x', '道' to 'd',
        '立' to 'l', '环' to 'h', '均' to 'j', '衡' to 'h', '低' to 'd', '像' to 'x',
        '拍' to 'p', '册' to 'c', '图' to 't', '库' to 'k', '略' to 'l', '格' to 'g',
        '尺' to 'c', '寸' to 'c', '质' to 'z', '码' to 'm', '率' to 'l', '转' to 'z',
        '裁' to 'c', '剪' to 'j', '旋' to 'x', '滤' to 'l', '镜' to 'j', '水' to 's',
        '印' to 'y', '情' to 'q', '输' to 's', '法' to 'f', '键' to 'j', '盘' to 'p',
        '识' to 's', '朗' to 'l', '速' to 's', '句' to 'j', '词' to 'c',
        '典' to 'd', '释' to 's', '义' to 'y', '例' to 'l', '作' to 'z', '朝' to 'c',
        '代' to 'd', '人' to 'r', '地' to 'd', '篇' to 'p', '物' to 'w', '故' to 'g',
        '官' to 'g', '爵' to 'j', '谥' to 's', '庙' to 'm', '干' to 'g', '支' to 'z',
        '宿' to 'x', '气' to 'q', '节' to 'j', '候' to 'h', '礼' to 'l', '俗' to 's',
        '服' to 'f', '饮' to 'y', '器' to 'q', '军' to 'j', '事' to 's', '科' to 'k',
        '沿' to 'y', '革' to 'g',
    )

    /**
     * 取文本「首字母 / 原字符 → 原下标」并行表：收录字取首字母；未收录汉字与其余字符
     * 按归一后原名原样保留，保证原文字符匹配通路不受拼音表缺口影响。
     */
    private fun initialPairs(normText: String): List<Pair<Char, Int>> =
        normText.mapIndexed { i, ch ->
            val initial = PINYIN_INITIALS[ch] ?: ch
            initial to i
        }

    /** 打分内部件：档次 / 起始下标 / 输入序号用于排序；zone 承载命中位置与高亮区间。 */
    private data class ScoredHit(
        val item: SettingItem,
        val tier: MatchTier,
        val zone: MatchZone,
        val start: Int,
        val inputIndex: Int,
    )
}
