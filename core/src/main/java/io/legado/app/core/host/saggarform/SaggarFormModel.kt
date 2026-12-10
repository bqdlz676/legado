package io.legado.app.core.host.saggarform

/**
 * 匣钵形制测算的数据模型（窑具注记，不接 UI、不接持久化）。
 * 适用条件：直筒形耐火匣钵；椭圆钵、子母口钵、带盖钵不在本模型覆盖内。
 * 单位约定：直径、高、壁厚均为毫米；容积为立方毫米；热容为折算后的相对热容量。
 */

/**
 * 错误码常量：集中定义，Host 与统计层按码分拣，避免散落魔法数字。
 * 口径：0 有效；1 尺寸非正或高度不抵壁厚；2 壁厚厚于外半径；3 非有限值；4 超安全上限。
 */
object SaggarFormCode {
    /** 测算有效。 */
    const val OK: Int = 0

    /** 直径/高度非正，或高度不抵壁厚。 */
    const val NON_POSITIVE: Int = 1

    /** 壁厚不小于外半径，内腔无法成形。 */
    const val WALL_TOO_THICK: Int = 2

    /** 含 NaN 或无穷大。 */
    const val NON_FINITE: Int = 3

    /** 任一尺寸超出安全上限。 */
    const val OUT_OF_RANGE: Int = 4
}

/**
 * 测算入参：三件尺寸缺一不可，非法值由 Host 层兜底为错误码，不在模型内抛异常。
 * @param diameterMm 钵口外径，毫米；必须为正有限值。
 * @param heightMm 钵体外高，毫米；必须大于壁厚，否则内腔高度非正。
 * @param wallMm 侧壁与底共用的壁厚，毫米；必须非负且小于外半径。
 */
data class SaggarFormInput(
    val diameterMm: Double,
    val heightMm: Double,
    val wallMm: Double
)

/**
 * 测算结果：code=0 表示有效；非零为错误码，字段保留入参与兜底默认值。
 * 任何分支都返回本对象，禁止 null 与异常；几何与材料字段在非法时兜底为零。
 */
data class SaggarFormResult(
    val code: Int,
    val message: String,
    val diameterMm: Double,
    val heightMm: Double,
    val wallMm: Double,
    val innerRadiusMm: Double,
    val innerHeightMm: Double,
    val outerVolumeMm3: Double,
    val materialVolumeMm3: Double,
    val volumeMm3: Double,
    val wallRatio: Double,
    val tierByHeight: Int,
    val tierByLoad: Int,
    val tierCap: Int,
    val heatCapacity: Double
)

/**
 * 测算常量集中存放，便于对照窑业经验值复核。
 * 为什么单独成对象：口径调整（如换窑型、换钵料）只改这一处，不散落在公式里。
 */
internal object SaggarFormConst {
    /** 窑内允许的最大堆高，毫米；超过此高度先按高度截断堆叠层数。 */
    const val MAX_STACK_HEIGHT_MM: Double = 1200.0

    /** 结构层数折算系数：壁厚每 1 毫米可承叠的层数基数；壁厚越薄可叠层数越少。 */
    const val LOAD_FACTOR: Double = 2.0

    /** 直径安全上限，毫米；超过判 4 号错误码，防止极端值撑爆后续统计。 */
    const val MAX_DIAMETER_MM: Double = 2000.0

    /** 高度安全上限，毫米；超过判 4 号错误码。 */
    const val MAX_HEIGHT_MM: Double = 1000.0

    /** 壁厚安全上限，毫米；超过判 4 号错误码。 */
    const val MAX_WALL_MM: Double = 200.0

    /** 匣钵土体积密度，克每立方厘米；用于把材料体积折成质量再算热容。 */
    const val BODY_DENSITY: Double = 2.2

    /** 匣钵土比热，焦每克每开；与密度相乘得到单位体积热容。 */
    const val SPECIFIC_HEAT: Double = 0.9

    /** 毫米立方折立方厘米的换算除数；1 立方厘米 = 1000 立方毫米。 */
    const val MM3_PER_CM3: Double = 1000.0

    /** 单件坯件假定体积，立方毫米；用于按内腔容积粗估单钵可装件数，仅作注记口径。 */
    const val PIECE_VOLUME_MM3: Double = 5000.0
}
