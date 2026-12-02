package io.legado.app.core.tag

/**
 * 书籍标签的同义归并与二级层级构建（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：把一本书挂的一串用户标签折叠成「父标签 → 子标签列表」的封闭结构，
 * 是零平台依赖的文本规整与分组规则，可在纯 JVM 下单测；本件不持有 `Paint`、不读时钟、
 * 不读写存储，不 import `android.*`、`androidx.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。标签落库、书架展示、搜索过滤归接线层，
 * 本件只对已经摘出来的标签串集合出归并结论，只算归并、不落库。
 *
 * 〔口径冻结〕
 * - 归并流水线：全角转半角 → 去首尾空白 → 拉丁字母小写化 → 繁转简（内置常用字表，
 *   不追求全覆盖）→ 别名表映射到正式名；五道归一顺序固定，同输入两次结果逐字段一致。
 * - 层级以 `/` 分隔两级：一段为未挂父的子标签，两段为「父 / 子」，三段及以上只取前两级
 *   并记入层级过深留痕；父标签与子标签同名记同名父子留痕，该条改挂未分类，避免自指循环。
 * - 输出父标签按首次出现序，子标签列表去重保序；未挂父的标签统一归入 [UNCLASSIFIED]。
 * - 任何残缺 / 非法输入（空集、去空白后为空、超量、别名成环）一律落封闭
 *   [TagTaxonomyResult] 分支；禁 `null` 兜底、禁静默降级、禁空白态。
 */
object TagTaxonomyBuilder {

    /**
     * 参与归并的标签条数上限（含本值为可算）。
     *
     * 依据：超长标签集逐条分组会放大扫描成本；超过上限整版拒绝交接线层分批 / 建索引，
     * 本件不在内部做近似抽样降级。阈值集中此处定义，分支内不散落魔法数。
     */
    const val MAX_TAG_COUNT: Int = 500

    /**
     * 层级保留的级数上限：只认两级「父 / 子」。
     *
     * 依据：书籍标签场景两级足以表达大类与细类；第三级及以上语义在本内核不展开，
     * 只截断取前两级并留痕。上限集中此处，调口径只改这一处。
     */
    const val HIERARCHY_LEVELS: Int = 2

    /**
     * 未挂父标签的归集桶名。
     *
     * 依据：没有 `/` 的独立标签必须有确定落点，不能散落成无父键的悬空子项；统一归入
     * 本键，便于接线层按固定桶名渲染「未分类」分组。
     */
    const val UNCLASSIFIED: String = "未分类"

    /**
     * 繁转简常用字对照表（繁体字符 → 简体字符）。
     *
     * 为什么内置小表：纯 JVM 内核不引平台繁简库，先覆盖标签语料里最高频的一批字形；
     * 未收录的字形原样保留，不做猜测性替换。扩字只改这一处表。
     */
    private val TRADITIONAL_TO_SIMPLIFIED: Map<Char, Char> = mapOf(
        '書' to '书',
        '說' to '说',
        '閱' to '阅',
        '讀' to '读',
        '國' to '国',
        '學' to '学',
        '歷' to '历',
        '網' to '网',
        '劇' to '剧',
        '詩' to '诗',
        '詞' to '词',
        '夢' to '梦',
        '傳' to '传',
        '記' to '记',
        '戰' to '战',
        '雲' to '云',
        '龍' to '龙',
        '歸' to '归',
        '標' to '标',
    )

    /**
     * 默认别名表：别名字形 / 叫法 → 正式标签名。
     *
     * 为什么集中定义：别名归并口径必须一处可查可改，避免散落各调用方各写一份；键与值
     * 在进入归并前同样过一遍归一化。测试可在 [build] 入参注入自定义别名表替换本默认值。
     */
    val DEFAULT_ALIASES: Map<String, String> = mapOf(
        "网文" to "小说",
        "玄幻小说" to "玄幻",
        "sf" to "科幻",
        "romance" to "言情",
    )

    /**
     * 同名父子留痕：父标签名与子标签名完全相同的一条违规标签。
     *
     * 为什么留痕：同名父子在层级里会构成自指环，接线层要能按父 / 子名回源核对是哪一条
     * 被改挂未分类，不能静默吞掉。
     *
     * @param parent 归一后的父标签名。
     * @param child 归一后的子标签名（与 [parent] 相同）。
     */
    data class ParentChildPair(val parent: String, val child: String)

    /**
     * 归并构建的封闭结果：正常成树与六类边界态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理，
     * 不允许把未覆盖态落到默认分支。
     */
    sealed class TagTaxonomyResult {

        /**
         * 无标签态：入参标签集本身为空（条数 0）。
         *
         * @param reason 人读原因，供回源核对为何未出树。
         */
        data class NoTags(val reason: String) : TagTaxonomyResult()

        /**
         * 超量拒绝态：标签条数 > [MAX_TAG_COUNT]；不逐条分组，防大集扫描失控。
         *
         * @param size 入参实际条数。
         * @param reason 人读原因，含上限值。
         */
        data class Overflow(val size: Int, val reason: String) : TagTaxonomyResult()

        /**
         * 别名成环态：别名表存在 A→B→A 的闭合环，正式名无法收敛，整版拒绝。
         *
         * @param cycle 成环的别名链（环上节点依次排列，首尾相接）。
         * @param reason 人读原因，说明环无法收敛。
         */
        data class AliasCycle(val cycle: List<String>, val reason: String) : TagTaxonomyResult()

        /**
         * 空标签态：至少一条标签串去空白后为空；这些条目跳过并计数，其余仍照常分组。
         *
         * @param blankCount 被跳过的空标签条数。
         * @param taxonomy 剩余有效标签归并出的层级树（可能为空表）。
         * @param reason 人读原因，说明跳过口径。
         */
        data class BlankSkipped(
            val blankCount: Int,
            val taxonomy: Map<String, List<String>>,
            val reason: String,
        ) : TagTaxonomyResult()

        /**
         * 层级过深态：至少一条标签超过 [HIERARCHY_LEVELS] 级；已按前两级截断成树，
         * 过深的原标签名记入 [deepTags] 留痕。
         *
         * @param deepTags 超过两级、被截断的归一后标签名列表（保序）。
         * @param taxonomy 截断后归并出的层级树。
         * @param blankCount 被跳过的空标签条数。
         * @param reason 人读原因，说明截断口径。
         */
        data class DeepNesting(
            val deepTags: List<String>,
            val taxonomy: Map<String, List<String>>,
            val blankCount: Int,
            val reason: String,
        ) : TagTaxonomyResult()

        /**
         * 同名父子态：至少一条标签的父名与子名相同；该条改挂 [UNCLASSIFIED]，
         * 配对记入 [pairs] 留痕，其余照常分组。
         *
         * @param pairs 同名父子配对列表（保序）。
         * @param taxonomy 归并出的层级树。
         * @param blankCount 被跳过的空标签条数。
         * @param reason 人读原因，说明同名处置口径。
         */
        data class SameNameParentChild(
            val pairs: List<ParentChildPair>,
            val taxonomy: Map<String, List<String>>,
            val blankCount: Int,
            val reason: String,
        ) : TagTaxonomyResult()

        /**
         * 成树态：无上述边界标记，标签集干净归并完成。
         *
         * @param taxonomy 父标签（首次出现序）→ 子标签列表（去重保序）。
         * @param blankCount 被跳过的空标签条数（干净态下为 0）。
         */
        data class Built(
            val taxonomy: Map<String, List<String>>,
            val blankCount: Int,
        ) : TagTaxonomyResult()
    }

    /**
     * 把一本书的标签集归并成二级层级树，出封闭结论。
     *
     * 校验顺序（前置闸在前，任一闸命中即返回，不继续往下分组）：
     * 别名成环 → 标签集为空 → 标签超量 → 逐条归一与分组。
     * 纯函数：不读网络、不读写存储、不就地修改入参集合；同一入参两次调用结论逐字段一致。
     *
     * @param tags 待归并的原始标签串集合；顺序即首次出现序。
     * @param aliases 别名表（别名 → 正式名）；不传走 [DEFAULT_ALIASES]。
     */
    fun build(tags: List<String>, aliases: Map<String, String> = DEFAULT_ALIASES): TagTaxonomyResult {
        val normalizedAliases = normalizeAliasTable(aliases)
        val cycle = detectAliasCycle(normalizedAliases)
        if (cycle != null) {
            return TagTaxonomyResult.AliasCycle(
                cycle = cycle,
                reason = "别名表存在闭合环 ${cycle.joinToString(" → ")}，正式名无法收敛，拒绝归并",
            )
        }

        if (tags.isEmpty()) {
            return TagTaxonomyResult.NoTags("标签集为空，无可归并标签")
        }

        if (tags.size > MAX_TAG_COUNT) {
            return TagTaxonomyResult.Overflow(
                size = tags.size,
                reason = "标签条数 ${tags.size} 超过上限 $MAX_TAG_COUNT，拒绝逐条分组",
            )
        }

        val taxonomy = LinkedHashMap<String, MutableList<String>>()
        val blankCountHolder = intArrayOf(0)
        val deepTags = mutableListOf<String>()
        val samePairs = mutableListOf<ParentChildPair>()

        for (raw in tags) {
            val normalized = normalize(raw)
            if (normalized.isEmpty()) {
                blankCountHolder[0] += 1
                continue
            }
            val canonical = resolveAlias(normalized, normalizedAliases)
            placeTag(canonical, taxonomy, deepTags, samePairs)
        }

        val blankCount = blankCountHolder[0]
        val frozen = taxonomy.mapValues { entry -> entry.value.toList() }

        return when {
            samePairs.isNotEmpty() -> TagTaxonomyResult.SameNameParentChild(
                pairs = samePairs.toList(),
                taxonomy = frozen,
                blankCount = blankCount,
                reason = "存在父名与子名相同的标签，已改挂「$UNCLASSIFIED」并留痕",
            )
            deepTags.isNotEmpty() -> TagTaxonomyResult.DeepNesting(
                deepTags = deepTags.toList(),
                taxonomy = frozen,
                blankCount = blankCount,
                reason = "存在超过 $HIERARCHY_LEVELS 级的标签，已截断取前两级并留痕",
            )
            blankCount > 0 -> TagTaxonomyResult.BlankSkipped(
                blankCount = blankCount,
                taxonomy = frozen,
                reason = "有 $blankCount 条标签串去空白后为空，已跳过并计数",
            )
            else -> TagTaxonomyResult.Built(frozen, blankCount)
        }
    }

    /**
     * 单条标签进树：拆层级、判过深 / 同名，按桶挂子项。
     *
     * 为什么单独抽出：分组规则是归并口径的核心，单独成函数便于单测与后续调参；树的写入
     * 集中在此处，外部不直接改 [taxonomy]。
     */
    private fun placeTag(
        canonical: String,
        taxonomy: LinkedHashMap<String, MutableList<String>>,
        deepTags: MutableList<String>,
        samePairs: MutableList<ParentChildPair>,
    ) {
        val rawParts = canonical.split("/")
        val parts = rawParts.map { it.trim() }.filter { it.isNotEmpty() }

        if (parts.size == 1) {
            addChild(taxonomy, UNCLASSIFIED, parts[0])
            return
        }

        val parent = parts[0]
        val child = parts[1]
        if (rawParts.size > HIERARCHY_LEVELS) {
            deepTags.add(canonical)
        }
        if (parent == child) {
            samePairs.add(ParentChildPair(parent, child))
            addChild(taxonomy, UNCLASSIFIED, canonical)
            return
        }
        addChild(taxonomy, parent, child)
    }

    /**
     * 挂子项到父桶：父键按首次出现序建桶，子项去重保序；空子项不入树。
     *
     * 为什么用 LinkedHashMap：父标签顺序必须等于首次出现序，子项顺序必须等于入序且不重复，
     * 不能退化成无序哈希。
     */
    private fun addChild(
        taxonomy: LinkedHashMap<String, MutableList<String>>,
        parent: String,
        child: String,
    ) {
        if (child.isEmpty()) return
        val bucket = taxonomy.getOrPut(parent) { mutableListOf() }
        if (child !in bucket) bucket.add(child)
    }

    /**
     * 归并流水线：全角转半角 → 去首尾空白 → 拉丁小写 → 繁转简。
     *
     * 为什么固定顺序：全角先折叠成半角，后续 trim / 小写 / 简化才作用在同一字形口径上；
     * 顺序调换会让全角空白、全角大写漏归一。
     */
    private fun normalize(raw: String): String {
        val halfWidth = raw.map { fullwidthToHalfwidth(it) }.joinToString("")
        val trimmed = halfWidth.trim()
        val lower = trimmed.lowercase()
        return lower.map { simplifyTraditional(it) }.joinToString("")
    }

    /**
     * 单字符全角转半角：全角 ASCII 区段平移回半角，全角空格折成普通空格，其余原样返回。
     */
    private fun fullwidthToHalfwidth(ch: Char): Char = when {
        ch.code in 0xFF01..0xFF5E -> (ch.code - 0xFEE0).toChar()
        ch == '　' -> ' '
        else -> ch
    }

    /** 单字符繁转简：表内有收录则换简体，未收录原样保留，不做猜测替换。 */
    private fun simplifyTraditional(ch: Char): Char =
        TRADITIONAL_TO_SIMPLIFIED[ch] ?: ch

    /**
     * 别名表归一：键与值都过一遍归一流水线，保证别名查表口径与标签归一一致。
     *
     * 为什么先归一别名表：调用方注入的别名可能带全角 / 大写 / 首尾空白，不归一会查不到；
     * 归一在副本上做，不改传入的别名表。
     */
    private fun normalizeAliasTable(aliases: Map<String, String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((alias, canonical) in aliases) {
            val key = normalize(alias)
            val value = normalize(canonical)
            if (key.isNotEmpty()) out[key] = value
        }
        return out
    }

    /**
     * 沿别名链收敛到正式名：落到不在别名表中的名字即停；理论上环已被前置闸拦下，
     * 此处再用已访问集合兜底，避免异常输入下死循环。
     */
    private fun resolveAlias(name: String, aliases: Map<String, String>): String {
        var current = name
        val visited = mutableSetOf<String>()
        while (aliases.containsKey(current)) {
            if (!visited.add(current)) return current
            current = aliases.getValue(current)
        }
        return current
    }

    /**
     * 检测别名表闭合环：从每个键沿链行走，回到已在当前路径上的节点即命中环。
     *
     * 为什么单独成函数：成环是前置硬闸，必须在分组前给出确定的环链；返回环上节点列表
     * 供留痕，无环返回 `null`。
     */
    private fun detectAliasCycle(aliases: Map<String, String>): List<String>? {
        for (start in aliases.keys) {
            val path = LinkedHashMap<String, String>()
            var cursor: String? = start
            while (cursor != null) {
                if (path.containsKey(cursor)) {
                    return extractCycle(path, cursor)
                }
                val next = aliases[cursor] ?: break
                path[cursor] = next
                cursor = next
            }
        }
        return null
    }

    /** 从行走路径里截出成环节点：回到重复节点处切开，环上节点依次排列。 */
    private fun extractCycle(path: LinkedHashMap<String, String>, entry: String): List<String> {
        val cycle = mutableListOf<String>()
        var cursor: String = entry
        do {
            cycle.add(cursor)
            cursor = path.getValue(cursor)
        } while (cursor != entry)
        return cycle
    }
}
