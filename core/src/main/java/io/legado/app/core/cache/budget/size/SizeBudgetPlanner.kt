package io.legado.app.core.cache.budget.size

/**
 * 多类缓存字节份额预算分配器（纯函数内核，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：「总字节上限怎么在章节 / 封面 / 检索等多类缓存之间切份额」是由权重与
 * 下限推出的规则判定；本件只出分配表，不持有缓存实例、不读时钟、不读文件。接线层把各类
 * 配置快照归一为 [SizeCategory] 后注入；件内不 import `android.*`、`androidx.*`、
 * `java.io.*`、`java.time.*`、`kotlinx.coroutines.*`，不记日志、不取随机数。
 *
 * 〔分配口径〕
 * - 保底先行：每类先扣 [SizeCategory.floorBytes] 下限，剩余字节再按权重比例分配。
 * - 最大余数取整补偿：比例份额向下取整后，除不尽的剩余字节按小数部分从大到小逐字节
 * 补给；小数部分相同时按 key 字典序升序兜底，保证同输入两次分配逐序一致（确定性，
 * 不依赖哈希表迭代序）。
 * - 总和恒等：分配结果各行字节之和严格等于上限字节；取整补偿就是为消除向下取整的
 * 累计误差而设，不允许总和与上限差 1 字节。
 * - 上限 ≤ 0：全部类别份额记 0，不做除法（不除零）；此分支是规格明确的空预算口径，
 * 不是降级。
 */
object SizeBudgetPlanner {

    /**
     * 按上限与类别规格分配份额；入参列表在件内复制后操作，调用方原集合不被改写。
     *
     * 校验顺序：空类别 → 类别键空白 → 权重非正 → 下限为负 → 下限总和超上限；前一条命中
     * 即返回 [SizeVerdict.Rejected]，不再往下推演。上限 ≤ 0 走全零分支而非拒绝。
     */
    fun allocate(limitBytes: Long, categories: List<SizeCategory>): SizeVerdict {
        // ① 空类别：没有可分配对象，分配表无从定义。
        if (categories.isEmpty()) {
            return SizeVerdict.Rejected("类别清单为空，无对象可分配份额")
        }
        // ② 类别键空白：字典序兜底与回源展示都失去锚点。
        val blankKey = categories.firstOrNull { it.key.isBlank() }
        if (blankKey != null) {
            return SizeVerdict.Rejected("存在空白类别键：${blankKey.weight} 权重")
        }
        // ③ 权重必须为正：0 权重意味着该类永不分到剩余字节，属配置非法而非合法档位。
        val badWeight = categories.firstOrNull { it.weight <= 0 }
        if (badWeight != null) {
            return SizeVerdict.Rejected("类别 ${badWeight.key} 权重非正：${badWeight.weight}")
        }
        // ④ 下限不可为负：保底字节为负会让占用口径失真。
        val badFloor = categories.firstOrNull { it.floorBytes < 0L }
        if (badFloor != null) {
            return SizeVerdict.Rejected("类别 ${badFloor.key} 下限为负：${badFloor.floorBytes}")
        }

        // ⑤ 上限 ≤ 0：规格口径全零，不做权重除法，避免除零与负份额。
        if (limitBytes <= 0L) {
            val zeroRows = categories.map {
                SizeRow(
                    key = it.key,
                    allocatedBytes = 0L,
                    weight = it.weight,
                    floorBytes = it.floorBytes,
                    remainderGranted = false,
                )
            }
            return SizeVerdict.Allocated(rows = zeroRows, totalBytes = 0L)
        }

        val floorsSum = categories.sumOf { it.floorBytes }
        // ⑥ 下限总和已超上限：保底无法同时满足，拒绝受理而非压低某类下限。
        if (floorsSum > limitBytes) {
            return SizeVerdict.Rejected(
                "下限总和 $floorsSum 超上限 $limitBytes，保底无法同时满足",
            )
        }

        val totalWeight = categories.sumOf { it.weight }
        val residual = limitBytes - floorsSum

        // 比例份额向下取整；小数部分用整数分子表达（residual*weight - base*totalWeight），
        // 避免浮点比较带来的不确定性。
        data class Draft(
            val key: String,
            val weight: Int,
            val floor: Long,
            val base: Long,
            val fracNumerator: Long,
        )
        val drafts = categories.map { cat ->
            val base = residual * cat.weight / totalWeight
            val frac = residual * cat.weight - base * totalWeight
            Draft(cat.key, cat.weight, cat.floorBytes, base, frac)
        }
        val consumedBase = drafts.sumOf { it.base }
        // 待补偿的剩余字节：取整误差累计，必须逐字节发完，保证总和恒等。
        var remainder = residual - consumedBase

        // 补偿序：小数部分大者先得；相同小数部分按 key 字典序升序兜底（确定性）。
        val grantOrder = drafts.sortedWith(
            compareByDescending<Draft> { it.fracNumerator }.thenBy { it.key },
        )
        val granted = HashSet<String>()
        for (draft in grantOrder) {
            if (remainder <= 0L) break
            granted += draft.key
            remainder -= 1L
        }

        val rows = drafts.map { d ->
            val bonus = if (d.key in granted) 1L else 0L
            SizeRow(
                key = d.key,
                allocatedBytes = d.floor + d.base + bonus,
                weight = d.weight,
                floorBytes = d.floor,
                remainderGranted = bonus == 1L,
            )
        }
        return SizeVerdict.Allocated(rows = rows, totalBytes = rows.sumOf { it.allocatedBytes })
    }
}
