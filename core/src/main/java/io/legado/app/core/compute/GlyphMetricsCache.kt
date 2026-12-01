package io.legado.app.core.compute

/**
 * 字形宽度度量与缓存契约（纯 JVM 内核，零 Android 依赖，不读字体文件）。
 *
 * 为什么归 core：某字在某字体 / 某字号下占多宽，是「字体标识 + 字号 + 半角 + 字符」
 * 确定后的取值与缓存规则；本件不持有平台 `Paint`、不打开字体文件、不查全局皮肤谱系，
 * 只出宽度 / 字高度量值与缓存命中、淘汰、估计标记等决策数据。真实字体度量接入（平台
 * `Paint.measureText` 回填测定值）与 LRU 实测命中率另单，本件预留登记接缝。
 *
 * 〔与 W29 / W55 的分工〕W29 [LineBreakPolicy] 拿到宽度值后决定断在哪、避头尾如何拉回；
 * W55 [HorizontalPaginationBudget] 拿到宽度 / 高度值后决定每页几行、切点落在哪。两件都
 * 只消费宽度值，不负责量字；本件正好供这个宽度值并做缓存：上层先问本件取值，再把值交给
 * 断行 / 分页决策。本件不出断点、不出页序，断行禁则与版心预算仍归 W29 / W55。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [LineBreakPolicy.CJK_CHAR_CELLS] 同口径，不做 px / dp / sp 换算；
 * 字号仅作缓存键分组，本内核不持 sp→px 换算。
 *
 * 〔取值优先级〕登记测定值 > 宽度表查表 > 类目估宽。测定值与查表值记为非估计；类目估宽一律带
 * [GlyphMetrics.estimated] 标记并在结果态写明类目与原因。
 *
 * 〔边界口径〕字号 ≤ 0、字体标识空白、宽度表为空、容量 ≤ 0、重复登记冲突，均落
 * [GlyphMetricsResult.InsufficientData] 并带非空原因；禁 `null`、禁静默猜默认宽度。超容量按 LRU
 * 出局，淘汰后当场重算，不报错、不抛异常。
 */
class GlyphMetricsCache(
    /**
     * 缓存容量（条目数）；小于 [MIN_CACHE_CAPACITY] 属配置非法，所有度量 / 登记请求落
     * [GlyphMetricsResult.InsufficientData]，不按 0 容量静默兜底。
     */
    val capacity: Int,
) {

    /** 访问序缓存：头 = 最久未用，尾 = 最近使用；淘汰从头取。accessOrder = true 保证读写即刷新次序。 */
    private val store = LinkedHashMap<GlyphKey, CachedEntry>(INITIAL_CAPACITY, LOAD_FACTOR, true)

    /** 命中计数：缓存键已存在并直接复用的次数。 */
    private var hitCount: Int = 0

    /** 未命中计数：键空位、当场重算并回填的次数；命中率 = 命中 / (命中 + 未命中)。 */
    private var missCount: Int = 0

    /**
     * 登记一个外部测定值（如后续单由平台 `Paint.measureText` 回填）。
     *
     * 同键已存在且宽度在容差内：保留原条目，返回原测定值，不报冲突；同键已存在且宽度
     * 差值超容差：属同一字形被两次量出互斥结果，落 [GlyphMetricsResult.InsufficientData]，
     * 不静默覆盖、不静默取后登值。
     *
     * @param char 被度量字符。@param fontId 字体标识；空白属键字段缺失。
     * @param fontSizePx 字号（px）；非正数几何非法。@param halfWidth 是否半角；入键分组。
     * @param widthCells 测定宽度（格，一字身 = 1 格）。
     * @return [GlyphMetricsResult.Measured]（登记成功 / 同宽保留）或 [GlyphMetricsResult.InsufficientData]。
     */
    fun registerMeasured(
        char: Char,
        fontId: String,
        fontSizePx: Float,
        halfWidth: Boolean,
        widthCells: Float,
    ): GlyphMetricsResult {
        val illegal = validate(fontId = fontId, fontSizePx = fontSizePx, widthTable = null)
        if (illegal != null) return GlyphMetricsResult.InsufficientData(illegal)

        val key = GlyphKey(fontId = fontId, fontSizePx = fontSizePx, halfWidth = halfWidth, char = char)
        val existing = store[key]
        if (existing != null) {
            val delta = kotlin.math.abs(existing.metrics.widthCells - widthCells)
            if (delta > MEASURED_EPSILON) {
                return GlyphMetricsResult.InsufficientData(
                    "重复登记冲突：字「$char」在字体「$fontId」字号 ${fontSizePx}px" +
                        "（半角=$halfWidth）下已登记宽度 ${existing.metrics.widthCells} 格，" +
                        "本次登记 $widthCells 格，差值 $delta 超容差 $MEASURED_EPSILON；" +
                        "须上层核对字体 / 字号来源后再登记",
                )
            }
            // 同宽重复登记：幂等保留原条目，命中计数不变。
            return GlyphMetricsResult.Measured(metrics = existing.metrics, hitRate = hitRate())
        }

        evictIfNeeded()
        val metrics = metricsOf(char, widthCells, widthCells, halfWidth, vertical = false, estimated = false)
        store[key] = CachedEntry(key = key, metrics = metrics)
        return GlyphMetricsResult.Measured(metrics = metrics, hitRate = hitRate())
    }

    /**
     * 取一个字的度量值（宽度；竖排时主维度为字高），未命中当场按取值优先级重算并回填缓存。
     *
     * 校验顺序：容量闸 → 字体标识闸 → 字号闸 → 宽度表闸；任一非法落
     * [GlyphMetricsResult.InsufficientData]。取值顺序：全角规则 1 格 → 宽度表查表 →
     * 类目估宽。命中缓存返回 [GlyphMetricsResult.Measured]；估宽返回
     * [GlyphMetricsResult.Estimated]；本次查询触发 LRU 淘汰返回 [GlyphMetricsResult.Evicted]
     * （淘汰后重算不报错）。
     *
     * @param char 待度量字符。@param fontId 字体标识；空白属键字段缺失。
     * @param fontSizePx 字号（px）；非正数几何非法。@param halfWidth 是否半角；入键分组。
     * @param vertical 是否竖排；竖排时主维度改用字高，全角字高 1 格，西文字高按整字身计。
     * @param widthTable 半角 / 西文宽度表（字符 → 格数）；空表属数据不足，不猜类目兜底。
     */
    fun measure(
        char: Char,
        fontId: String,
        fontSizePx: Float,
        halfWidth: Boolean,
        vertical: Boolean,
        widthTable: Map<Char, Float>,
    ): GlyphMetricsResult {
        val illegal = validate(fontId = fontId, fontSizePx = fontSizePx, widthTable = widthTable)
        if (illegal != null) return GlyphMetricsResult.InsufficientData(illegal)

        val key = GlyphKey(fontId = fontId, fontSizePx = fontSizePx, halfWidth = halfWidth, char = char)
        val cached = store[key]
        if (cached != null) {
            hitCount += 1
            // 命中即刷新 LRU 序（访问序 LinkedHashMap 读操作已置顶）；命中值不随本次竖排口径改写。
            return GlyphMetricsResult.Measured(metrics = cached.metrics, hitRate = hitRate())
        }
        missCount += 1

        val computed = computeMetrics(char = char, halfWidth = halfWidth, vertical = vertical, widthTable = widthTable)
        val evictedCount = evictIfNeeded()
        store[key] = CachedEntry(key = key, metrics = computed.metrics)

        return when {
            evictedCount > 0 -> GlyphMetricsResult.Evicted(
                metrics = computed.metrics,
                evicted = evictedCount,
                reason = "LRU 淘汰：缓存容量 $capacity 已满，按最久未用序淘汰 $evictedCount 条后重算「$char」；" +
                    "本次值已回填，淘汰条目下次查询会再次重算，不报错",
            )
            computed.estimated -> GlyphMetricsResult.Estimated(
                metrics = computed.metrics,
                estimated = true,
                reason = computed.reason,
            )
            else -> GlyphMetricsResult.Measured(metrics = computed.metrics, hitRate = hitRate())
        }
    }

    /** 当前命中率：无历史请求记 0；分母为命中 + 未命中总数。 */
    fun hitRate(): Float {
        val total = hitCount + missCount
        if (total == 0) return 0f
        return hitCount.toFloat() / total.toFloat()
    }

    // ---- 内部实现 ----

    /** 输入合法性校验：返回非空原因串即非法；全闸通过返回 `null`。校验顺序固定，便于回源定位。 */
    private fun validate(
        fontId: String,
        fontSizePx: Float,
        widthTable: Map<Char, Float>?,
    ): String? {
        if (capacity < MIN_CACHE_CAPACITY) {
            return "缓存容量为 $capacity（< $MIN_CACHE_CAPACITY），配置非法；须上层回传正容量"
        }
        if (fontId.isBlank()) {
            return "字体标识为空白，无法定位字形谱系；须上层回传有效字体标识"
        }
        if (fontSizePx <= 0f) {
            return "字号为 $fontSizePx（≤ 0），字身占格无定义；须上层回传有效正字号"
        }
        if (widthTable != null && widthTable.isEmpty()) {
            return "宽度表为空：无半角 / 西文宽度可取，亦不猜类目兜底；须上层回传宽度表或先登记测定值"
        }
        return null
    }

    /** 度量值构造收口：宽度 / 高度 / 半角 / 竖排 / 估计标记集中在此填，避免三处字段漂移。 */
    private fun metricsOf(
        char: Char,
        widthCells: Float,
        heightCells: Float,
        halfWidth: Boolean,
        vertical: Boolean,
        estimated: Boolean,
    ): GlyphMetrics = GlyphMetrics(
        char = char,
        widthCells = widthCells,
        heightCells = heightCells,
        halfWidth = halfWidth,
        vertical = vertical,
        estimated = estimated,
    )

    /** 当场算度量值：全角规则 1 格 → 查表 → 类目估宽；返回度量与估计原因（测定值原因为空串）。 */
    private fun computeMetrics(
        char: Char,
        halfWidth: Boolean,
        vertical: Boolean,
        widthTable: Map<Char, Float>,
    ): Computed {
        val fullWidth = !halfWidth || isCjk(char)
        if (fullWidth) {
            val metrics = metricsOf(char, FULL_WIDTH_CELLS, FULL_WIDTH_CELLS, halfWidth, vertical, false)
            return Computed(metrics = metrics, estimated = false, reason = "")
        }

        val tableValue = widthTable[char]
        if (tableValue != null && tableValue > 0f) {
            // 查表值视为外部测定数据；竖排西文字高按整字身计，宽度仍取表值。
            val height = if (vertical) VERTICAL_WESTERN_HEIGHT_CELLS else tableValue
            val metrics = metricsOf(char, tableValue, height, halfWidth, vertical, false)
            return Computed(metrics = metrics, estimated = false, reason = "")
        }

        val category = classifyWestern(char)
        val width = categoryWidth(category)
        val height = if (vertical) VERTICAL_WESTERN_HEIGHT_CELLS else width
        val metrics = metricsOf(char, width, height, halfWidth, vertical, true)
        val reason = "缺表估宽：字「$char」未在宽度表登记，按${category.label}类目估 $width 格；" +
            "该值带估计标记，真实字宽待平台度量端口回填测定值后替换"
        return Computed(metrics = metrics, estimated = true, reason = reason)
    }

    /** 超容量时按 LRU 序（访问序链表头 = 最久未用）淘汰，返回本次淘汰条数；容量未满返回 0。 */
    private fun evictIfNeeded(): Int {
        var evicted = 0
        while (store.size >= capacity && store.isNotEmpty()) {
            val eldest = store.keys.iterator().next()
            store.remove(eldest)
            evicted += 1
        }
        return evicted
    }

    /** 西文类目：数字 / 拉丁 / 标点 / 空格四类；其余非 CJK 字符归标点，避免无类目可估。 */
    private fun classifyWestern(ch: Char): GlyphCategory = when {
        ch.isWhitespace() -> GlyphCategory.Space
        ch.isDigit() -> GlyphCategory.Digit
        isLatinLetter(ch) -> GlyphCategory.Latin
        else -> GlyphCategory.Punct
    }

    /** 类目估宽（格，一字身 = 1 格）；数值为无真实字体时的保守中位估计，集中此处不散落魔法数。 */
    private fun categoryWidth(category: GlyphCategory): Float = when (category) {
        GlyphCategory.Digit -> DIGIT_CELLS
        GlyphCategory.Latin -> LATIN_CELLS
        GlyphCategory.Punct -> PUNCT_CELLS
        GlyphCategory.Space -> SPACE_CELLS
        GlyphCategory.Cjk -> FULL_WIDTH_CELLS
    }

    /** 拉丁字母判定：大小写 ASCII 范围；扩展拉丁字母在无字体口径下归标点类目保守估宽。 */
    private fun isLatinLetter(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z'

    /** CJK 判定：统一表意文字、扩展 A、CJK 符号、全角形式四个块；命中即按全角 1 格。 */
    private fun isCjk(ch: Char): Boolean =
        ch.code in 0x4E00..0x9FFF ||
            ch.code in 0x3400..0x4DBF ||
            ch.code in 0x3000..0x303F ||
            ch.code in 0xFF00..0xFFEF

    /** 当场计算结果内部载体：度量 + 是否估计 + 估计原因（测定值原因为空串）。 */
    private data class Computed(
        val metrics: GlyphMetrics,
        val estimated: Boolean,
        val reason: String,
    )

    /** 缓存条目（不可变；LRU 次序由访问序链表位置表达，条目内不存访问戳，测定 / 估计标记随 metrics 携带）。 */
    private data class CachedEntry(
        val key: GlyphKey,
        val metrics: GlyphMetrics,
    )

    public companion object {
        /**
         * 缓存容量下限（条目数，含本阈值合法）；容量 0 无法容纳条目，属配置非法。
         */
        const val MIN_CACHE_CAPACITY: Int = 1

        /** 全角字默认占格：横排 / 竖排等宽排版一字一格，与 [LineBreakPolicy.CJK_CHAR_CELLS] 同口径。 */
        const val FULL_WIDTH_CELLS: Float = 1f

        /** 数字估宽（格）：阿拉伯数字在无字体度量时按半字身保守估计。 */
        const val DIGIT_CELLS: Float = 0.5f

        /** 拉丁字母估宽（格）：小写 / 大写拉丁在无字体度量时按半字身保守估计。 */
        const val LATIN_CELLS: Float = 0.5f

        /** 标点估宽（格）：西文标点字身不满格，按窄于字母估计；挤压归 W29 断行层另决。 */
        const val PUNCT_CELLS: Float = 0.35f

        /** 空格估宽（格）：空白折叠前的占位估计；行内空白折叠归 W29 断行层处理。 */
        const val SPACE_CELLS: Float = 0.25f

        /** 竖排西文字高（格）：西文在竖列中占整字身高度，宽度仍按类目 / 表值取窄。 */
        const val VERTICAL_WESTERN_HEIGHT_CELLS: Float = 1f

        /** 测定值冲突容差（格）：两次登记宽度差值 ≤ 此值视为同值幂等登记；超出判冲突。 */
        const val MEASURED_EPSILON: Float = 1e-4f

        /** 链表初始容量：按常见单章字形数预分配，避免频繁扩容；与淘汰策略无关。 */
        private const val INITIAL_CAPACITY: Int = 32

        /** 链表负载因子：JDK 默认 0.75，访问序链表沿用，避免自造阈值。 */
        private const val LOAD_FACTOR: Float = 0.75f
    }
}

/**
 * 字形缓存键（不可变；字体标识 + 字号 + 是否半角 + 字符全等方可命中）。
 *
 * @param fontId 字体标识；空白属键字段缺失。@param fontSizePx 字号（px）；非正数几何非法。
 * @param halfWidth 是否半角；全角 / 半角宽度口径不同，不共用条目。@param char 被度量字符。
 */
data class GlyphKey(
    val fontId: String,
    val fontSizePx: Float,
    val halfWidth: Boolean,
    val char: Char,
) {

    /** 确定性指纹串：字段顺序固定、同规格同串，供表键核对与回源；不参与命中判定本身。 */
    val fingerprint: String
        get() = "font=$fontId|size=$fontSizePx|half=$halfWidth|ch=$char"
}

/**
 * 单字度量结果（不可变纯数据；宽度 / 高度均以格计，一字身 = 1 格）。
 *
 * @param char 被度量字符。@param widthCells 横向占格；横排主维度取此值。
 * @param heightCells 纵向占格；竖排主维度取此值。@param halfWidth 是否半角（随键透传）。
 * @param vertical 是否竖排；竖排时上层应取 [heightCells] 作为列内占位。
 * @param estimated 是否类目估宽；测定值 / 查表值 / 全角规则值为 `false`，缺表估宽为 `true`。
 */
data class GlyphMetrics(
    val char: Char,
    val widthCells: Float,
    val heightCells: Float,
    val halfWidth: Boolean,
    val vertical: Boolean,
    val estimated: Boolean,
)

/** 西文估宽类目：数字 / 拉丁 / 标点 / 空格 / 全角；全角不走估宽，列入枚举仅为分支穷尽。 */
enum class GlyphCategory(
    /** 中文类目名，写进估计原因供回源核对。 */
    val label: String,
) {
    /** 阿拉伯数字。 */
    Digit("数字"),

    /** 拉丁字母。 */
    Latin("拉丁字母"),

    /** 标点符号（含未识别的非 CJK 窄字符）。 */
    Punct("标点"),

    /** 空白字符。 */
    Space("空格"),

    /** CJK 全角字（规则 1 格，不参与类目估宽）。 */
    Cjk("全角"),
}

/**
 * 字形度量封闭结果：测定命中 / 类目估计 / 淘汰重算 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式、字距微调、真实字体度量回填不在本件，归接线层与后续度量端口单。
 */
sealed class GlyphMetricsResult {

    /**
     * 测定命中：值来自缓存条目、宽度表或登记测定值，非估计。
     *
     * @param metrics 度量值。
     * @param hitRate 当前缓存命中率（0~1；无历史请求记 0）。
     */
    data class Measured(
        val metrics: GlyphMetrics,
        val hitRate: Float,
    ) : GlyphMetricsResult()

    /**
     * 类目估计：宽度表缺该字，按数字 / 拉丁 / 标点 / 空格类目估宽；[estimated] 恒为 `true`，
     * 上层应记录估计档位，待真实度量回填后替换。
     *
     * @param metrics 估计度量值（带 [GlyphMetrics.estimated] 标记）。
     * @param estimated 估计标记；恒 `true`，便于上层与测定值分流。
     * @param reason 估计类目与处置方向（中文短句，含字符与类目，可直接展示核对）。
     */
    data class Estimated(
        val metrics: GlyphMetrics,
        val estimated: Boolean,
        val reason: String,
    ) : GlyphMetricsResult()

    /**
     * 淘汰重算：本次查询触发 LRU 淘汰，条目已出局后当场重算并回填；不报错、不抛异常。
     *
     * @param metrics 重算后的度量值。
     * @param evicted 本次淘汰条目数（> 0）。
     * @param reason 淘汰依据（中文短句，含容量 / 淘汰数 / 重算说明）。
     */
    data class Evicted(
        val metrics: GlyphMetrics,
        val evicted: Int,
        val reason: String,
    ) : GlyphMetricsResult()

    /**
     * 数据不足 / 规格非法：字号非正、字体标识空白、宽度表为空、容量非正、重复登记冲突；
     * 上层须先补数据或核对来源再度量，不得猜默认宽度兜底。
     */
    data class InsufficientData(
        val reason: String,
    ) : GlyphMetricsResult()
}
