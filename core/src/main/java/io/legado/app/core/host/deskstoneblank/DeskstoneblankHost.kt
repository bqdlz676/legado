// 文件：DeskstoneblankHost.kt
// 职责：六种异常场景的兜底执行层；NaN、负数、极巨、极微、空态全部归一成确定安全对象。
package io.legado.app.core.host.deskstoneblank

/**
 * 空态兜底宿主。
 * 为什么每个场景独立工厂方法：上层按史料情形直接取对应兜底对象，不必先拼原始模型；
 * 适用条件：所有方法不抛异常、不回 null，字段均为有限非负安全值。
 */
class DeskstoneblankHost {

    /**
     * 场景一：空讲堂。
     * 为什么尺寸也给默认值而非零值：零尺寸会让下游面积口径除零，默认小讲堂尺寸可安全渲染空态。
     */
    fun emptyHall(): DeskstoneblankStats = DeskstoneblankStats.safe(
        width = DeskstoneblankModel.DEFAULT_DIMENSION,
        depth = DeskstoneblankModel.DEFAULT_DIMENSION,
        seats = DeskstoneblankModel.DEFAULT_SEATS,
        books = DeskstoneblankModel.DEFAULT_BOOKS,
        scenario = DeskstoneblankScenario.EMPTY_HALL,
        fallback = true,
        trigger = "尺寸席藏全零",
        note = "空讲堂：无尺寸与席藏记录，取默认安全值待补录"
    )

    /**
     * 场景二：零座席。
     * 为什么席数记零而不兜底成一席：空席是真实史料状态，应保留空态；只对尺寸与藏书做归一化。
     */
    fun zeroSeats(width: Double, depth: Double, books: Int): DeskstoneblankStats {
        val safeWidth = clampDimension(width)
        val safeDepth = clampDimension(depth)
        val safeBooks = clampCount(books, DeskstoneblankModel.MIN_BOOKS, DeskstoneblankModel.MAX_BOOKS)
        return DeskstoneblankStats.safe(
            width = safeWidth,
            depth = safeDepth,
            seats = DeskstoneblankModel.MIN_SEATS,
            books = safeBooks,
            scenario = DeskstoneblankScenario.ZERO_SEATS,
            fallback = true,
            trigger = "座席为零",
            note = "零座席：空席讲堂不推算单席面积，席位口径记零"
        )
    }

    /**
     * 场景三：负面影响。
     * 为什么负值截零而不是取绝对值：负席负藏属讹录，不允许按正规模拟；截零后按空值待补。
     */
    fun negativeImpact(
        width: Double,
        depth: Double,
        seats: Int,
        books: Int
    ): DeskstoneblankStats {
        // 非正尺寸归默认小讲堂；负数席藏归下限零值
        val safeWidth = if (width.isFinite() && width > 0.0) clampDimension(width) else DeskstoneblankModel.DEFAULT_DIMENSION
        val safeDepth = if (depth.isFinite() && depth > 0.0) clampDimension(depth) else DeskstoneblankModel.DEFAULT_DIMENSION
        val safeSeats = if (seats < 0) DeskstoneblankModel.MIN_SEATS else clampCount(seats, DeskstoneblankModel.MIN_SEATS, DeskstoneblankModel.MAX_SEATS)
        val safeBooks = if (books < 0) DeskstoneblankModel.MIN_BOOKS else clampCount(books, DeskstoneblankModel.MIN_BOOKS, DeskstoneblankModel.MAX_BOOKS)
        return DeskstoneblankStats.safe(
            width = safeWidth,
            depth = safeDepth,
            seats = safeSeats,
            books = safeBooks,
            scenario = DeskstoneblankScenario.NEGATIVE,
            fallback = true,
            trigger = "存在负向讹录值",
            note = "负面影响：讹录负值已截零归正，原值待史料复核"
        )
    }

    /**
     * 场景四：参数全 NaN。
     * 为什么 NaN 一律归默认值：NaN 参与任何比较与乘法都会扩散成无效结果，必须在入口就地替换。
     */
    fun allNaN(): DeskstoneblankStats = DeskstoneblankStats.safe(
        width = DeskstoneblankModel.DEFAULT_DIMENSION,
        depth = DeskstoneblankModel.DEFAULT_DIMENSION,
        seats = DeskstoneblankModel.DEFAULT_SEATS,
        books = DeskstoneblankModel.DEFAULT_BOOKS,
        scenario = DeskstoneblankScenario.ALL_NAN,
        fallback = true,
        trigger = "尺寸参数非有限数",
        note = "参数全NaN：无数值可采，取默认安全值，待补录后重算"
    )

    /**
     * 场景五：极巨超限。
     * 为什么截到上限而不是丢弃条目：超限多为录入口径错误，保留条目位置，数值压到上限待核。
     */
    fun huge(
        width: Double,
        depth: Double,
        seats: Int,
        books: Int
    ): DeskstoneblankStats {
        val safeWidth = clampUpper(width, DeskstoneblankModel.MAX_DIMENSION)
        val safeDepth = clampUpper(depth, DeskstoneblankModel.MAX_DIMENSION)
        val safeSeats = clampCount(seats, DeskstoneblankModel.MIN_SEATS, DeskstoneblankModel.MAX_SEATS)
        val safeBooks = clampCount(books, DeskstoneblankModel.MIN_BOOKS, DeskstoneblankModel.MAX_BOOKS)
        return DeskstoneblankStats.safe(
            width = safeWidth,
            depth = safeDepth,
            seats = safeSeats,
            books = safeBooks,
            scenario = DeskstoneblankScenario.HUGE,
            fallback = true,
            trigger = "存在超上限值",
            note = "极巨超限：超上限部分已截断到录入口径上限"
        )
    }

    /**
     * 场景六：极微不足。
     * 为什么提到下限而非记零：尺寸低于残址下限会让面积口径失真，提到最小可成屋尺寸保底。
     */
    fun tiny(
        width: Double,
        depth: Double,
        seats: Int,
        books: Int
    ): DeskstoneblankStats {
        val safeWidth = clampLower(width, DeskstoneblankModel.MIN_DIMENSION)
        val safeDepth = clampLower(depth, DeskstoneblankModel.MIN_DIMENSION)
        val safeSeats = clampCount(seats, DeskstoneblankModel.MIN_SEATS, DeskstoneblankModel.MAX_SEATS)
        val safeBooks = clampCount(books, DeskstoneblankModel.MIN_BOOKS, DeskstoneblankModel.MAX_BOOKS)
        return DeskstoneblankStats.safe(
            width = safeWidth,
            depth = safeDepth,
            seats = safeSeats,
            books = safeBooks,
            scenario = DeskstoneblankScenario.TINY,
            fallback = true,
            trigger = "尺寸低于下限",
            note = "极微不足：低于下限部分已提到最小口径保底"
        )
    }

    /**
     * 统一入口：巡检原始模型并归入对应场景。
     * 为什么判定顺序固定：NaN 最先拦下（比较会失效），再查空态、负值、超限、不足；
     * 合法值才落 NORMAL，保证任何输入都有确定归属。
     */
    fun resolve(raw: DeskstoneblankModel): DeskstoneblankStats {
        // NaN 巡检：任一字段非有限数即归全 NaN 场景
        if (raw.hasNaN) {
            return allNaN()
        }

        // 空讲堂：尺寸席藏全为零，无任何有效口径
        if (raw.allZero) {
            return emptyHall()
        }

        // 负面影响：任一口径为负
        if (raw.hasNegative) {
            return negativeImpact(raw.width, raw.depth, raw.seats, raw.books)
        }

        // 极巨：任一口径超上限
        if (raw.hasOverflow) {
            return huge(raw.width, raw.depth, raw.seats, raw.books)
        }

        // 极微：尺寸低于可成屋下限
        if (raw.hasUnderflow) {
            return tiny(raw.width, raw.depth, raw.seats, raw.books)
        }

        // 零座席：尺寸有效而席数为零
        if (raw.seats == 0) {
            return zeroSeats(raw.width, raw.depth, raw.books)
        }

        // 正常口径：形状在常制区间内才落 NORMAL，fallback 为假；区间外已被前面场景截走
        if (raw.shapeInRange()) {
            return DeskstoneblankStats.safe(
                width = raw.width,
                depth = raw.depth,
                seats = raw.seats,
                books = raw.books,
                scenario = DeskstoneblankScenario.NORMAL,
                fallback = false,
                trigger = "",
                note = "口径正常，按原值采用"
            )
        }

        // 兜底防线：理论上前述分支已覆盖所有越界；落到此处仍归极微场景，不留无主对象
        val fallback = tiny(raw.width, raw.depth, raw.seats, raw.books)
        return fallback.copy(note = describe(DeskstoneblankScenario.TINY) + "：未识别口径按极微保底")
    }

    // 场景简述：供注记层按码位取统一说法，避免各分支自撰文案口径不一
    private fun describe(scenario: DeskstoneblankScenario): String = when (scenario) {
        DeskstoneblankScenario.NORMAL -> "原值可采"
        DeskstoneblankScenario.EMPTY_HALL -> "空讲堂待补录"
        DeskstoneblankScenario.ZERO_SEATS -> "空席不推面积"
        DeskstoneblankScenario.NEGATIVE -> "负值讹录已截零"
        DeskstoneblankScenario.ALL_NAN -> "无效数值已归默认"
        DeskstoneblankScenario.HUGE -> "超限数值已截断"
        DeskstoneblankScenario.TINY -> "不足数值已保底"
    }

    // 尺寸归一化：NaN 归默认，低于下限提到底，高于上限压到顶，有限值原样保留
    private fun clampDimension(value: Double): Double = when {
        value.isNaN() -> DeskstoneblankModel.DEFAULT_DIMENSION
        value < DeskstoneblankModel.MIN_DIMENSION -> DeskstoneblankModel.MIN_DIMENSION
        value > DeskstoneblankModel.MAX_DIMENSION -> DeskstoneblankModel.MAX_DIMENSION
        else -> value
    }

    // 计数归一化：席数与藏书共用，截到 [下限, 上限] 闭区间
    private fun clampCount(value: Int, min: Int, max: Int): Int = value.coerceIn(min, max)

    // 上限截断：非有限数先归上限口径，再压到给定上限
    private fun clampUpper(value: Double, max: Double): Double = when {
        !value.isFinite() -> max
        value > max -> max
        else -> value
    }

    // 下限保底：非有限数先归默认，低于下限时提到给定下限
    private fun clampLower(value: Double, min: Double): Double = when {
        !value.isFinite() -> DeskstoneblankModel.DEFAULT_DIMENSION
        value < min -> min
        else -> value
    }
}
