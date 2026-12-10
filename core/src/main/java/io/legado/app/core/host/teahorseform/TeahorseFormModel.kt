package io.legado.app.core.host.teahorseform

// 茶砖形制（form）：茶马互市注记口径，只做总量、驮载比、马匹当量三项纯算，不接 UI 与 IO。
// 适用条件：入参为单次核算的一批茶砖；多批对比不在本包展开，由上层按批调用后汇总。

/** 回执状态位：PLAIN 合法；EMPTY 空量兜底；ASSUMED 缺参推定；INVALID 非法入参。 */
enum class FormMark { PLAIN, EMPTY, ASSUMED, INVALID }

/** 驮载轻重档：按单马驮载比落档，供注记区分轻驮、平驮、重驮与超载批次。 */
enum class LoadBand { LIGHT, BALANCED, HEAVY, OVER }

/** 错误码：与状态位正交，便于上层按码分流而不靠字符串比对；码值一经公布不得重排。 */
object FormCode {
    const val OK: Int = 0
    const val EMPTY_BRICK: Int = 1
    const val ZERO_COUNT: Int = 2
    const val ZERO_HORSE: Int = 3
    const val NEGATIVE_BRICK: Int = 4
    const val NEGATIVE_COUNT: Int = 5
    const val NEGATIVE_HORSE: Int = 6
    const val NOT_FINITE: Int = 7
    const val OVER_LIMIT: Int = 8
}

/** 入参：单砖重（斤）、砖数（块）、驮马数（匹）；全部不可变，便于同序列复算。 */
data class FormInput(
    val brickWeight: Double,
    val brickCount: Int,
    val horseCount: Int,
)

/** 回执：总茶量、单马驮载比、马匹当量与状态留痕；非法分支数值回 0，不抛异常。 */
data class FormResult(
    val totalTea: Double,
    val loadPerHorse: Double,
    val horseEquivalent: Double,
    val horseCount: Int,
    val band: LoadBand,
    val mark: FormMark,
    val code: Int,
    val note: String,
)

/** 驮队注记：由驮马数与轻重档派生，说明是否需要增派马匹分载，不改变原始核算值。 */
data class ConvoyNote(
    val horseCount: Int,
    val spareHorses: Int,
    val overLaden: Boolean,
    val band: LoadBand,
)

/** 形制规格说明：把本包采用的常量口径落进数据对象，供注记与测试逐字对账。 */
data class FormSpec(
    val teaPerHorse: Double,
    val maxBrickWeight: Double,
    val maxBrickCount: Int,
    val maxHorseCount: Int,
)

/** 批均台账：一批茶砖的块数、总量与块均重；块均重只作注记参照，不回写单砖重。 */
data class BatchTally(
    val brickCount: Int,
    val totalTea: Double,
    val averagePerBrick: Double,
)

/** 对比结论：两批核算结果按总茶量排序后的方向，供上层并列陈列时固定次序。 */
enum class CompareDir { LEFT_HEAVIER, RIGHT_HEAVIER, TIED }
