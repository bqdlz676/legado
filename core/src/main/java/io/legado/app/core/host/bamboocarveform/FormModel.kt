package io.legado.app.core.host.bamboocarveform

// 竹段形制模型：只承载数据结构与口径常量，不写计算分支。
// 为什么模型独立成文：Host 负责校验与编排，Stats 负责派生计算，
// 三者共用同一份字段定义，改字段时不必在算法文件里来回搜索。

/** 错误码口径：0 表示通过，其余整数码对应一类越界或非法入参。
 *  用错误码而不是抛异常，是因为排料流水线需要把坏料归入复盘队列，
 *  一次坏料不能中断整批竹段的形制测算。 */
object FormCode {
    const val OK = 0
    const val ERR_DIAMETER_NON_FINITE = 1
    const val ERR_DIAMETER_NON_POSITIVE = 2
    const val ERR_WALL_NON_FINITE = 3
    const val ERR_WALL_NON_POSITIVE = 4
    const val ERR_LENGTH_NON_FINITE = 5
    const val ERR_LENGTH_NON_POSITIVE = 6
    const val ERR_WALL_TOO_THICK = 7
    const val ERR_DIA_OVER_MAX = 8
    const val ERR_DIA_UNDER_MIN = 9
    const val ERR_LEN_OVER_MAX = 10
    const val ERR_LEN_UNDER_MIN = 11
}

/** 竹料可加工区间（单位毫米）。取值依据常规把玩竹段与笔筒料的量级，
 *  超出区间即判越界，不进入周长与面积计算，避免测量误差被放大成成品尺寸。 */
object FormBound {
    const val DIA_MIN = 10.0
    const val DIA_MAX = 500.0
    const val WALL_MIN = 0.5
    const val WALL_MAX = 200.0
    const val LEN_MIN = 10.0
    const val LEN_MAX = 5000.0

    /** 标准节距：相邻竹节的平均间距，用于由总长估算节数；取常见毛竹节距量级。 */
    const val NODE_PITCH = 300.0

    /** 理想壁厚比：壁厚除以外径落在该值附近时，竹青与竹黄分层最稳，可刻面最完整。 */
    const val IDEAL_WALL_RATIO = 0.15

    /** 利用率下限：壁厚比偏离理想值过远时，可刻面打折到该比例即止，不再清零。 */
    const val YIELD_FLOOR = 0.6

    /** 利用率偏离敏感度：壁厚比每偏离理想值 0.5，利用率向下扣减 1.0。 */
    const val YIELD_SLOPE = 2.0

    /** 直径分档阈值：细段上限与粗段下限，中间归入中段。 */
    const val SLIM_MAX = 20.0
    const val FAT_MIN = 80.0

    /** 壁厚比合理区间：低于下壁偏薄易裂，高于上壁偏厚竹黄占比过大。 */
    const val RATIO_SOUND_MIN = 0.08
    const val RATIO_SOUND_MAX = 0.25

    /** 利用率分级阈值：以上为优，以上为良，其余为可用。 */
    const val YIELD_GOOD = 0.9
    const val YIELD_FAIR = 0.75
}

/** 竹段入参：外径、壁厚、竹段总长。
 *  全部使用 Double；模型自身不假定输入合法，有限值与区间校验统一由 Host 入口完成。 */
data class FormInput(
    val outerDiameter: Double,
    val wallThickness: Double,
    val segmentLength: Double
)

/** 形制派生结果：可刻面周长、有效刻面面积、估算节数，另附壁厚比与利用率供复盘。
 *  非法入参时各字段回落为 0，保证调用方拿到的永远是非空确定对象。 */
data class FormStats(
    val perimeter: Double,
    val usableArea: Double,
    val nodeCount: Int,
    val wallRatio: Double,
    val yield: Double
)

/** 形制结果信封：code 为判读口径，message 记录原因，stats 恒非空。
 *  为什么信封内不允许 stats 为 null：上层遍历批次时省去逐层判空，
 *  坏料与好料走同一条渲染路径，只靠 code 区分。 */
data class FormResult(
    val code: Int,
    val message: String,
    val stats: FormStats
)

/** 直径分档：细段、中段、粗段，供排料时按幅面选配题材。
 *  分档阈值取把玩竹段常见量级，只做粗分类，不参与合法性判定。 */
enum class FormBand(val label: String) {
    SLIM("细段"),
    MIDDLE("中段"),
    FAT("粗段");
}

/** 批次汇总口径：通过件数、退回件数、平均有效面积与最细/最粗直径。
 *  为什么单独建模：批次复盘需要一个可序列化的汇总对象，
 *  而不是把统计散落在 Host 的局部变量里。 */
data class FormBatchSummary(
    val total: Int,
    val accepted: Int,
    val rejected: Int,
    val averageArea: Double,
    val minDiameter: Double,
    val maxDiameter: Double
)
