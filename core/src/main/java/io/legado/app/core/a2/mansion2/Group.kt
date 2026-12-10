package io.legado.app.core.a2.mansion2

/**
 * 四象归类结果：宿名归属 + 未知 / 重复标记。
 *
 * @param name 原始宿名（未规范化）
 * @param symbol 归入的四象；识别不出为 [Symbol.UNKNOWN]
 * @param dup 该宿名第二次及以后出现（首条保留，后续标 dup 不去重）
 */
data class GroupEntry(
    val name: String,
    val symbol: Symbol,
    val dup: Boolean,
)

/**
 * 归类回执（不可变纯数据）。
 *
 * @param entries 逐条归类结果，保留输入顺序
 * @param unknownCount 未识别宿名条数
 * @param dupCount 重复宿名条数（不含首条）
 * @param bySymbol 各象名下的宿名清单；UNKNOWN 单列未归类
 */
data class GroupResult(
    val entries: List<GroupEntry>,
    val unknownCount: Int,
    val dupCount: Int,
    val bySymbol: Map<Symbol, List<String>>,
)

/** 四象 + 未归类；label 为展示用名，避免上层各自拼「东方苍龙」这类称谓。 */
enum class Symbol(val label: String) {
    AZURE_DRAGON("东方苍龙"),
    BLACK_WARRIOR("北方玄武"),
    WHITE_TIGER("西方白虎"),
    VERMILION_BIRD("南方朱雀"),
    UNKNOWN("未归类"),
}

/** 二十八宿四象归类：只做名称映射与去重留痕，不接星表。 */
object Group {

    /** 宿名常带「宿」后缀（角宿、亢宿…），归类前先剥掉。 */
    private const val SUFFIX = "宿"

    private val DRAGON = listOf("角", "亢", "氐", "房", "心", "尾", "箕")
    private val WARRIOR = listOf("斗", "牛", "女", "虚", "危", "室", "壁")
    private val TIGER = listOf("奎", "娄", "胃", "昴", "毕", "觜", "参")
    private val BIRD = listOf("井", "鬼", "柳", "星", "张", "翼", "轸")

    private val BY_NAME: Map<String, Symbol> = buildMap {
        DRAGON.forEach { put(it, Symbol.AZURE_DRAGON) }
        WARRIOR.forEach { put(it, Symbol.BLACK_WARRIOR) }
        TIGER.forEach { put(it, Symbol.WHITE_TIGER) }
        BIRD.forEach { put(it, Symbol.VERMILION_BIRD) }
    }

    /**
     * 批量归类宿名。
     *
     * 口径：
     * 1. 名称先去空白、剥「宿」后缀再查映射；查不到标 unknown 计入未归类；
     * 2. 重复宿名保留首条，后续条目标 dup，不删除任何一条；
     * 3. bySymbol 按象归集宿名清单，UNKNOWN 单独成桶。
     */
    fun classify(names: List<String>): GroupResult {
        val seen = HashSet<String>()
        val entries = mutableListOf<GroupEntry>()
        var unknownCount = 0
        var dupCount = 0

        for (raw in names) {
            val key = raw.trim().removeSuffix(SUFFIX)
            val symbol = BY_NAME[key]
            if (symbol == null) unknownCount++
            val firstSeen = seen.add(key)
            if (!firstSeen) dupCount++
            entries += GroupEntry(raw, symbol ?: Symbol.UNKNOWN, dup = !firstSeen)
        }

        val bySymbol = Symbol.values().associateWith { sym ->
            entries.filter { it.symbol == sym && !it.dup }.map { it.name }
        }
        return GroupResult(entries, unknownCount, dupCount, bySymbol)
    }
}
