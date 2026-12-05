package io.legado.app.core.a2.dupx2

/**
 * 重名消歧内核：同名不同源判定、`(1)`/`(2)` 后缀递增、大小写不敏感撞名、稳定顺序输出。
 *
 * 纯算口径：可变状态全部封闭在单次调用栈内，不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局；同一入参两次调用结果逐字段一致。全程字符迭代实现，不用正则，不引用
 * java.io.File，不碰 app/ui 与 core/text、core/render。
 *
 * 边界口径：
 * - 撞名键归一：去首尾空白、内部连续空白压成单空格、转小写；比对全程大小写不敏感。
 * - 稳定顺序：分组按键在输入中首次出现的次序排列，组内条目保留输入次序；方案清单同序。
 * - 容量钳制：单组条目超过 [MAX_GROUP_SIZE] 时，超出部分单列 clamped，不参与分组。
 */
object Dupx2Kernel {

    /** 单组容量上限：超出条目钳制到 clamped 清单，不参与分组。 */
    const val MAX_GROUP_SIZE = 64

    /**
     * 归一撞名键：去首尾空白、内部连续空白压成单空格、转小写；不用正则。
     * 空串表示名归一后为空，调用方据此判 invalid。
     */
    fun foldKey(raw: String): String {
        val trimmed = raw.trim().lowercase()
        val sb = StringBuilder(trimmed.length)
        var prevSpace = false
        for (ch in trimmed) {
            if (ch == ' ') {
                if (!prevSpace) sb.append(' ')
                prevSpace = true
            } else {
                sb.append(ch)
                prevSpace = false
            }
        }
        return sb.toString().trim()
    }

    /**
     * 分组：归一撞名键建组，组内来源去重判跨源；空名条目出局为 invalid。
     *
     * @param entries 待分组条目，保留输入顺序
     */
    fun group(entries: List<DupEntry>): DupxOutcome {
        val buckets = LinkedHashMap<String, MutableList<DupEntry>>()
        val invalid = mutableListOf<DupEntry>()
        entries.forEach { e ->
            val key = foldKey(e.name)
            if (key.isEmpty()) {
                invalid.add(e)
                return@forEach
            }
            buckets.getOrPut(key) { mutableListOf() }.add(e)
        }

        val groups = mutableListOf<DupGroup>()
        val singletons = mutableListOf<DupEntry>()
        val clamped = mutableListOf<DupEntry>()
        buckets.forEach { (key, list) ->
            val crossSource = list
                .map { it.source.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .size > 1
            if (list.size == 1) {
                singletons.add(list.first())
            } else {
                val kept = if (list.size > MAX_GROUP_SIZE) {
                    clamped.addAll(list.subList(MAX_GROUP_SIZE, list.size))
                    list.subList(0, MAX_GROUP_SIZE)
                } else {
                    list
                }
                groups.add(DupGroup(key, kept, crossSource))
            }
        }
        return DupxOutcome(groups, singletons, invalid, clamped, emptyList())
    }

    /**
     * 大小写不敏感避让：主名撞占用集时追加 ` (1)`、` (2)` …直到空闲。
     *
     * @param base 原始主名
     * @param occupied 已占用名集合（大小写不敏感比对）
     */
    fun resolve(base: String, occupied: Set<String>): String {
        if (occupied.none { foldKey(it) == foldKey(base) }) return base
        var n = 1
        while (true) {
            val candidate = "$base ($n)"
            if (occupied.none { foldKey(it) == foldKey(candidate) }) return candidate
            n++
        }
    }

    /**
     * 按输入稳定顺序排出消歧方案；外部占用集先并入，已分配名逐趟回写 taken。
     *
     * @param entries 待消歧条目
     * @param occupied 外部已占用名集合
     */
    fun plan(entries: List<DupEntry>, occupied: Set<String> = emptySet()): List<RenamePlan> {
        val taken = mutableSetOf<String>()
        taken.addAll(occupied)
        val plans = mutableListOf<RenamePlan>()
        entries.forEach { e ->
            if (foldKey(e.name).isEmpty()) return@forEach
            val final = resolve(e.name, taken)
            taken.add(final)
            plans.add(RenamePlan(e.id, e.name, final, suffixOf(e.name, final)))
        }
        return plans
    }

    /** 统计口径：来源归一后为空的条目数（ASSUMED 态）。 */
    fun countAssumed(entries: List<DupEntry>): Int =
        entries.count { it.source.trim().isEmpty() }

    /** 从最终名反解追加序号；未追加返回 0。 */
    private fun suffixOf(base: String, final: String): Int {
        val marker = "$base ("
        if (!final.startsWith(marker)) return 0
        val tail = final.removePrefix(marker).removeSuffix(")")
        return tail.toIntOrNull() ?: 0
    }
}
