package io.legado.app.ui.dict

/**
 * 释义分栏分配纯函数内核（无状态、无平台依赖；同输入两次调用结论逐字段一致，幂等）。
 *
 * 为什么存在：把 [SenseColumnState] 两态结论的裁决规则从展示层抽成可纯 JVM 单测的纯规则：
 * 不联网、不读系统时钟、不持有可变状态、不就地改入参；分配只认「释义条数 / 可用高度 / 单条
 * 估高 / 最大栏数 / 最小栏高」五个输入，输出栏数、每栏条数与高度、末栏余量。
 *
 * 〔分配管线，顺序固定便于回源〕
 * 1. 受理闸（六类拒绝的前五类）：条数 ≤ 0 → [SenseColumnRejectKind.EMPTY_SENSES]；
 *    可用高度 ≤ 0 → [SenseColumnRejectKind.AVAILABLE_HEIGHT_NON_POSITIVE]；
 *    单条估高 ≤ 0 → [SenseColumnRejectKind.ITEM_HEIGHT_NON_POSITIVE]；
 *    最大栏数 ≤ 0 或超 [SenseColumnLimits.MAX_COLUMN_COUNT] →
 *    [SenseColumnRejectKind.COLUMN_LIMIT_INVALID]；最小栏高为负或大于可用高度 →
 *    [SenseColumnRejectKind.MIN_HEIGHT_EXCEEDS_AVAILABLE]。任一闸命中即整案拒绝，不猜默认值。
 * 2. 单栏容量：`capacityPerColumn = 可用高度 ÷ 单条估高`（向下取整），即一栏至多容纳条数；
 *    容量 < 1 表示单条即超可用高度，收缩也无栏可落 → [SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE]。
 * 3. 所需栏数：`requiredColumns = ceil(释义条数 ÷ 单栏容量)`；所需栏数超最大栏数时，收缩到
 *    上限栏后末栏仍会超高（余量为负）→ [SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE]。
 * 4. 最小栏高收缩：栏数过多会使短栏条数少、栏高低于最小栏高；逐步合并栏数（收缩），使每栏
 *    条数抬升到 `条数 × 单条估高 ≥ 最小栏高`；收缩到单栏仍不足，或合并后任一栏高度超可用
 *    高度 / 为负 → [SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE]。
 * 5. 平衡落栏：剩余条数在各栏间均衡分配，相邻栏条数差不超过 1；先落满的栏取较多条数，条数
 *    守恒：各栏条数之和等于输入条数。
 * 6. 末栏余量：`可用高度 − 末栏高度`；成功态构造时保证非负。
 *
 * 〔分工边界〕本件只做分栏几何算术；不做义项排序裁剪、不做命中定位、不做展开可见性、不做
 * 手势判决，亦不引用上述既有件的内部符号。纯函数、确定性：阈值集中在 [SenseColumnLimits]，
 * 起栏规则只认输入数值，不依赖 hash 序或外部时钟。
 */
object SenseColumnAllocator {

    /**
     * 分配入口：把五个输入裁决成 [SenseColumnResult] 两态之一；不修改入参。
     *
     * @param senseCount 释义条数；≤ 0 落 [SenseColumnRejectKind.EMPTY_SENSES]
     * @param availableHeight 可用高度（与单条估高同单位）；≤ 0 落
     *        [SenseColumnRejectKind.AVAILABLE_HEIGHT_NON_POSITIVE]
     * @param perItemHeight 单条估高（与可用高度同单位）；≤ 0 落
     *        [SenseColumnRejectKind.ITEM_HEIGHT_NON_POSITIVE]
     * @param maxColumns 允许产出的最大栏数；≤ 0 或超 [SenseColumnLimits.MAX_COLUMN_COUNT]
     *        落 [SenseColumnRejectKind.COLUMN_LIMIT_INVALID]
     * @param minColumnHeight 单栏最低陈列高度；为负或大于可用高度落
     *        [SenseColumnRejectKind.MIN_HEIGHT_EXCEEDS_AVAILABLE]
     * @return [SenseColumnResult.Allocated] 或 [SenseColumnResult.Rejected]
     */
    fun allocate(
        senseCount: Int,
        availableHeight: Int,
        perItemHeight: Int,
        maxColumns: Int,
        minColumnHeight: Int,
    ): SenseColumnResult {
        // 闸一：释义条数为 0（含负数）。无释义可分栏，不猜默认栏。
        if (senseCount <= 0) {
            return reject(
                kind = SenseColumnRejectKind.EMPTY_SENSES,
                reason = "释义条数为 $senseCount：无释义可分栏",
                supplied = senseCount,
            )
        }

        // 闸二：可用高度非正。无合法陈列高度口径，整案拒绝。
        if (availableHeight <= 0) {
            return reject(
                kind = SenseColumnRejectKind.AVAILABLE_HEIGHT_NON_POSITIVE,
                reason = "可用高度为 $availableHeight：非正，无合法陈列高度口径",
                supplied = availableHeight,
            )
        }

        // 闸三：单条估高非正。无合法单条高度口径，不猜默认行高。
        if (perItemHeight <= 0) {
            return reject(
                kind = SenseColumnRejectKind.ITEM_HEIGHT_NON_POSITIVE,
                reason = "单条估高为 $perItemHeight：非正，无合法单条高度口径",
                supplied = perItemHeight,
            )
        }

        // 闸四：最大栏数为 0 或超上限。挡住非法栏数，不静默钳到上限。
        if (maxColumns <= 0 || maxColumns > SenseColumnLimits.MAX_COLUMN_COUNT) {
            return reject(
                kind = SenseColumnRejectKind.COLUMN_LIMIT_INVALID,
                reason = "最大栏数为 $maxColumns：须在 1..${SenseColumnLimits.MAX_COLUMN_COUNT} 闭区间内",
                supplied = maxColumns,
            )
        }

        // 单栏容量：一栏至多容纳的条数（向下取整）；容量 < 1 即单条就超高。
        // 先于最小栏高闸：单条估高本身超可用高度时，主缺陷是单条超高，落 COLUMN_HEIGHT_NEGATIVE。
        val capacityPerColumn = availableHeight / perItemHeight
        if (capacityPerColumn < 1) {
            return reject(
                kind = SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE,
                reason = "单条估高 $perItemHeight 超可用高度 $availableHeight：单条即超高，收缩无栏可落",
                supplied = perItemHeight,
            )
        }

        // 闸五：最小栏高为负或大于可用高度。单栏最低高度放不进可用空间。
        if (minColumnHeight < 0 || minColumnHeight > availableHeight) {
            return reject(
                kind = SenseColumnRejectKind.MIN_HEIGHT_EXCEEDS_AVAILABLE,
                reason = "最小栏高 $minColumnHeight 超出可用高度 $availableHeight",
                supplied = minColumnHeight,
            )
        }

        // 所需栏数：按单栏容量向上取整；超最大栏数时收缩到上限仍会超高。
        val requiredColumns = ceilDiv(senseCount, capacityPerColumn)
        if (requiredColumns > maxColumns) {
            return reject(
                kind = SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE,
                reason = "所需 $requiredColumns 栏超上限 $maxColumns 栏：收缩后末栏高度将超可用高度",
                supplied = requiredColumns,
            )
        }

        // 最小栏高收缩：栏过多使短栏低于最小栏高时，逐步合并栏数抬升每栏条数；到单栏为止。
        var columns = requiredColumns
        while (columns > 1) {
            val base = senseCount / columns
            if (base * perItemHeight >= minColumnHeight) break
            columns--
        }

        val slots = distribute(senseCount, columns, perItemHeight)

        // 收缩后校验：任一栏高度为负或超可用高度（余量为负）即拒绝，不在内核硬塞释义。
        val overflow = slots.firstOrNull { it.height < 0 || it.height > availableHeight }
        if (overflow != null) {
            return reject(
                kind = SenseColumnRejectKind.COLUMN_HEIGHT_NEGATIVE,
                reason = "收缩后第 ${overflow.index} 栏高度 ${overflow.height} 越界（可用高度 $availableHeight）",
                supplied = overflow.height,
            )
        }

        val last = slots.last()
        return SenseColumnResult.Allocated(
            columnCount = slots.size,
            slots = slots,
            lastColumnRemainder = availableHeight - last.height,
            totalHeight = slots.sumOf { it.height },
            senseCount = senseCount,
        )
    }

    /** 平衡落栏：条数在 k 栏间均分，先落的 `extra` 栏取 `base + 1`，其余取 `base`；条数守恒。 */
    private fun distribute(
        senseCount: Int,
        columns: Int,
        perItemHeight: Int,
    ): List<SenseColumnSlot> {
        val base = senseCount / columns
        val extra = senseCount % columns
        return (1..columns).map { index ->
            val count = if (index <= extra) base + 1 else base
            SenseColumnSlot(
                index = index,
                senseCount = count,
                height = count * perItemHeight,
            )
        }
    }

    /** 向上取整除法：n、d 均为正整数；返回 `ceil(n / d)`。 */
    private fun ceilDiv(n: Int, d: Int): Int = (n + d - 1) / d

    /** 组装拒绝态：统一原因概述与逐条 offense，禁 `null` 兜底。 */
    private fun reject(
        kind: SenseColumnRejectKind,
        reason: String,
        supplied: Int?,
    ): SenseColumnResult.Rejected = SenseColumnResult.Rejected(
        reason = reason,
        offenses = listOf(
            SenseColumnOffense(kind = kind, reason = reason, supplied = supplied),
        ),
    )
}
