package io.legado.app.core.a2.tagcloud2

/**
 * 待排布标签：名称与权重（热度计数）；权重为负由规划层钳零并留痕，不在此抛错。
 *
 * 为什么名称与权重同一份入参：装箱、分档、排序三条支路都要读这两项；拆成两次
 * 传参容易在支路间用错口径，冻结入参也保证规划是纯函数、同入参两次一致。
 *
 * @param name 标签名；去空白后为空的条目跳过并留痕
 * @param weight 权重热度；负值按 0 记账，不参与负数排序
 */
data class CloudTag(
    val name: String,
    val weight: Int,
)

/**
 * 装箱后的槽位：行列坐标、字号档、标签名与权重；溢出条目坐标记 -1 留痕。
 *
 * 为什么溢出条目仍保留在清单里而不是剔除：标签云要留审计痕迹，上层事后能回查
 * 哪些标签被降档挤出；清单丢了就无法复核挤掉了谁。
 *
 * @param row 行序号（0 起）；溢出条目为 -1
 * @param col 列序号（0 起）；溢出条目为 -1
 * @param tier 字号档序号（0 起，越小越重）
 * @param name 标签名
 * @param weight 记账后的权重（负值已钳零）
 */
data class CloudSlot(
    val row: Int,
    val col: Int,
    val tier: Int,
    val name: String,
    val weight: Int,
)

/**
 * 云布局封闭三态：assumed（无脏值无溢出）/ clamped（脏权重钳零或溢出降档）/
 * invalid（空集合、行列参数非法；带回退空槽位表）。
 *
 * 为什么三态穷尽：非法输入必须显式落 Invalid 并给兜底表，禁止 null 兜底、禁止
 * 抛异常穿出去；上层 when 穷尽分支，漏分支编译期可见。
 */
sealed interface CloudOutcome {

    /** 排布完成：槽位清单与实际用到的档数；无钳零、无溢出。 */
    data class Assumed(
        val slots: List<CloudSlot>,
        val tierCount: Int,
    ) : CloudOutcome

    /** 钳零或溢出降档：槽位清单仍给出，降级事实与原因外露。 */
    data class Clamped(
        val slots: List<CloudSlot>,
        val downgraded: Boolean,
        val reason: String,
    ) : CloudOutcome

    /** 非法输入：原因加回退槽位表（空表），调用方走空版布局路径。 */
    data class Invalid(
        val reason: String,
        val fallbackSlots: List<CloudSlot>,
    ) : CloudOutcome
}

/**
 * 标签云核心件：按权重定字号档、行列装箱、溢出降档；纯函数，时钟与 IO 全部外置。
 *
 * 为什么分档与装箱收口在一处：档位依赖权重排序，装箱依赖档位与容量，三条规则
 * 共享同一份排序口径；散到外层会出现「档分好了但箱子装错列」的错位。
 */
object CloudPlanner {

    /** 字号档总数：高 / 中 / 低三档，与辅助件档带表对齐。 */
    const val TIER_COUNT: Int = 3

    /**
     * 对一批标签出布局结论。
     *
     * 分支顺序：空集合 → Invalid 空槽位表；行列参数非正 → Invalid；脏权重钳零；
     * 按权重降序稳定排序；行优先装箱；超出容量的条目降一档并以 -1 坐标留痕。
     */
    fun plan(tags: List<CloudTag>, columns: Int, maxRows: Int): CloudOutcome {
        if (tags.isEmpty()) {
            return CloudOutcome.Invalid(
                reason = "标签集合为空：共 0 条，不进入云布局。",
                fallbackSlots = emptyList(),
            )
        }
        if (columns <= 0) {
            return CloudOutcome.Invalid(
                reason = "列数必须为正：$columns。",
                fallbackSlots = emptyList(),
            )
        }
        if (maxRows <= 0) {
            return CloudOutcome.Invalid(
                reason = "行数上限必须为正：$maxRows。",
                fallbackSlots = emptyList(),
            )
        }

        val clampedReasons = mutableListOf<String>()
        val cleaned = tags.mapIndexed { index, tag ->
            val safeWeight = if (tag.weight < 0) {
                clampedReasons += "第 ${index + 1} 条权重 ${tag.weight} 为负，按 0 记账。"
                0
            } else {
                tag.weight
            }
            tag.copy(weight = safeWeight)
        }.filter { it.name.isNotBlank() }

        if (cleaned.isEmpty()) {
            return CloudOutcome.Invalid(
                reason = "去空白后一条有效标签都不剩。",
                fallbackSlots = emptyList(),
            )
        }

        val sorted = cleaned.sortedByDescending { it.weight }
        val maxWeight = sorted.first().weight
        val bands = CloudPacker.bands(maxWeight)
        val capacity = columns * maxRows

        val slots = mutableListOf<CloudSlot>()
        var downgraded = false

        sorted.forEachIndexed { index, tag ->
            val baseTier = CloudPacker.tierOf(tag.weight, bands)
            if (index < capacity) {
                val row = index / columns
                val col = index % columns
                slots += CloudSlot(row, col, baseTier, tag.name, tag.weight)
            } else {
                downgraded = true
                val lowered = CloudPacker.downgrade(baseTier)
                slots += CloudSlot(row = -1, col = -1, tier = lowered, tag.name, tag.weight)
            }
        }

        if (downgraded) {
            clampedReasons += "超出容量 $capacity 条，溢出标签降一档留痕。"
        }

        return when {
            clampedReasons.isEmpty() -> CloudOutcome.Assumed(
                slots = slots,
                tierCount = slots.maxOf { it.tier } + 1,
            )
            else -> CloudOutcome.Clamped(
                slots = slots,
                downgraded = downgraded,
                reason = clampedReasons.joinToString("；"),
            )
        }
    }
}
