package io.legado.app.core.chronicle

/**
 * 七十二候对外门面（纯 JVM，core 侧；不依赖 Android / Compose / Room / IO / 时钟）。
 *
 * ## 背景与缺口
 * 月相 / 节气宿主此前只能各自拼候名：仓内既有七十二候数据收在
 * [SolarTermPhenologyContract.Contract.PHENOLOGY]（core 常量表，依据《月令七十二候集解》体系；
 * 仓内回源文献 `app/src/main/assets/books/月令七十二候集解.txt`，616 行，二十四节气每节三候），
 * 既有对外口径只有单候求解 [SolarTermPhenologyContract.Contract.resolve] 与候名反查
 * [SolarTermPhenologyContract.Contract.reverseLookup]，没有「按节气名 / 节气序位一次取回该节气
 * 三候名称与所属节气」的批量入口。本件补齐这一层；候名本体不另建副本，全部回读 PHENOLOGY 表。
 *
 * ## 口径与边界
 * - 输入两种：节气名（[byName]）或节气序位（[byIndex]，0 = 立春，按黄经顺行 0..23，
 *   与 [JieqiSolverContract] 的 termIndex、布局层 `Terms` 同一套位次）。
 * - 候名不随年份变：本门面不接年份、不做交节时刻定位（交节时刻归 JieqiSolver 天文内核）；
 *   缺年份不影响候名归属。缺节气、缺序位、表内不成三候，一律落 [Outcome.InsufficientData]，
 *   禁 `null` 兜底、禁静默择一、禁猜近义节气、禁抛运行时异常。
 * - 本件纯函数：不联网、不读外部文件、不读系统时钟、不持有可变状态。
 */
object Hou72Facade {

    /** 节气总数：二十四节气。 */
    // TERM_ORDER 是运行期 List，取 size 不是编译期常量，故不能写 const val（写 const 会编译失败）。
    val TERM_COUNT: Int = SolarTermPhenologyContract.Contract.TERM_ORDER.size

    /** 每节气候数：三候（初候 / 二候 / 三候）。 */
    const val HOU_PER_TERM: Int = SolarTermPhenologyContract.Contract.HOU_PER_TERM

    /**
     * 单节气三候条目（不可变）。
     *
     * @param termIndex 节气序位 0..23；0 = 立春，按黄经顺行。
     * @param term 节气名（如「春分」）；查询与回源以此为键。
     * @param houNames 三候名称，按初候 → 二候 → 三候位次排列；常态命中长度恒为 [HOU_PER_TERM]。
     */
    data class TermHou(
        val termIndex: Int,
        val term: String,
        val houNames: List<String>,
    )

    /**
     * 两态封闭结论：常态命中 / 数据不足或非法入参，互斥，禁 `null` 兜底。
     */
    sealed interface Outcome {

        /** 常态命中：节气与其三候名称均已确定。 */
        data class Resolved(val termHou: TermHou) : Outcome

        /**
         * 数据不足 / 不可受理：节气名空白或未登记、序位越界、表内不成三候；
         * [reason] 带回中文理由，不就近截断、不落默认候名。
         */
        data class InsufficientData(val reason: String) : Outcome
    }

    /**
     * 全表二十四节气三候（位次固定，与 PHENOLOGY 同序）；供宿主一次性列出候条。
     * 表内若有节气不成三候，该节气按原样保留已登记候名，不补空名、不猜候名。
     */
    fun allTerms(): List<TermHou> = grouped().mapIndexed { index, (term, names) ->
        TermHou(termIndex = index, term = term, houNames = names)
    }

    /**
     * 按节气名查询三候；空白 / 未登记落 [Outcome.InsufficientData]。
     * 名称按全等匹配，不做首尾空白裁剪与近义猜测。
     */
    fun byName(name: String): Outcome {
        if (name.isBlank()) {
            return Outcome.InsufficientData("节气名空白：无可定位的节气，不臆断归属")
        }
        val index = SolarTermPhenologyContract.Contract.TERM_ORDER.indexOf(name)
        if (index < 0) {
            return Outcome.InsufficientData("节气未知：「$name」未登记于二十四节气表，不臆断归属")
        }
        return byIndex(index)
    }

    /**
     * 按节气序位 0..23 查询三候；越界落 [Outcome.InsufficientData]，不夹取到首末节气。
     * 表内该节气不成三候同样落兜底，不补空名。
     */
    fun byIndex(index: Int): Outcome {
        if (index < 0 || index >= TERM_COUNT) {
            return Outcome.InsufficientData(
                "节气序位越界：须落 0..${TERM_COUNT - 1}，实得 $index",
            )
        }
        val (term, names) = grouped()[index]
        if (names.size != HOU_PER_TERM) {
            return Outcome.InsufficientData(
                "候名不成三候：${term} 表内仅登记 ${names.size} 候，缺 " +
                    "${HOU_PER_TERM - names.size}，不补空名、不臆断",
            )
        }
        return Outcome.Resolved(TermHou(termIndex = index, term = term, houNames = names))
    }

    /**
     * 按 [SolarTermPhenologyContract.Contract.TERM_ORDER] 位次分组候名；候名本体回读
     * PHENOLOGY，本件不另抄表。候位按 houIndex 1..3 排序，保证初候 / 二候 / 三候顺序稳定。
     */
    private fun grouped(): List<Pair<String, List<String>>> {
        val order = SolarTermPhenologyContract.Contract.TERM_ORDER
        val byTerm = SolarTermPhenologyContract.Contract.PHENOLOGY.groupBy { it.term }
        return order.map { term ->
            val names = byTerm[term].orEmpty()
                .sortedBy { it.houIndex }
                .map { it.houName }
            term to names
        }
    }
}
