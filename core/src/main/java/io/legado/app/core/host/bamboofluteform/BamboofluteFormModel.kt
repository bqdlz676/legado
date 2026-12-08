package io.legado.app.core.host.bamboofluteform

/**
 * 笛管形制输入：管长 / 内径 / 壁厚 / 参考温度，单位毫米与摄氏度。
 * 为什么把四个量收进一个不可变数据类：形制计算是纯函数，
 * 入参固定后整套派生量（容积、基频、孔位基准、质量参考）才能复算一致，
 * 避免宿主侧散传多个 double 造成口径漂移。
 * 适用条件：仅用于笛箫制作工艺注记，不替代声学实测。
 */
data class BamboofluteFormInput(
    val lengthMm: Double,
    val innerDiameterMm: Double,
    val wallThicknessMm: Double,
    val temperatureC: Double = 20.0
)

/**
 * 形制计算结果：ok 为 false 时派生量保留安全零值，errorCode 标明越界类别。
 * 为什么越界不抛异常：工艺注记链路要能批量跑完整批竹料，
 * 单根越界只记错误码，不能中断整批汇总。
 */
data class BamboofluteFormResult(
    val ok: Boolean,
    val errorCode: Int,
    val errorMessage: String,
    val cavityVolumeMm3: Double,
    val theoreticalLengthMm: Double,
    val fundamentalFrequencyHz: Double,
    val firstHoleReferenceMm: Double,
    val outerDiameterMm: Double,
    val wallRatio: Double,
    val fingerHoleMm: Double,
    val embouchureMm: Double,
    val tubeMassG: Double,
    val tempCorrectedHz: Double
) {

    companion object {
        // 错误码：0 成功；1 管长越界；2 内径越界；3 壁厚越界；4 非有限值；5 温度越界
        const val ERR_OK = 0
        const val ERR_LENGTH = 1
        const val ERR_BORE = 2
        const val ERR_WALL = 3
        const val ERR_NOT_FINITE = 4
        const val ERR_TEMP = 5

        // 形制允许区间：竹笛工艺注记口径，超出即判越界而不抛异常。
        // 管长覆盖短笛到洞箫的常见跨度；内径按指孔可按、气流可激发的范围取。
        const val LENGTH_MIN = 200.0
        const val LENGTH_MAX = 1200.0
        const val BORE_MIN = 6.0
        const val BORE_MAX = 30.0
        const val WALL_MIN = 1.0
        const val WALL_MAX = 8.0

        // 绝对零度（℃）：物理硬边界，不是工艺温区。低于它在物理上不存在，
        // 且会让开尔文比值落入平方根负域产出 NaN；工艺允许的常温区间待产品给正式口径后再收窄。
        const val ABSOLUTE_ZERO_C = -273.15

        // 20℃ 干空气声速，单位 m/s；基频反算时再换算到毫米口径。
        const val SOUND_SPEED_M_S = 343.5
        // 开管端修正系数：吹孔端与指孔端各约加 0.61 倍内径，两端合计取 1.22。
        // 为什么加端修正：真实笛管空气柱在管口外略有外伸，不修正会把基频算偏高。
        const val END_CORRECTION = 1.22
        // 第一按孔基准比例：吹孔中心到第一按孔占有效空气柱长度的比例，工艺注记值。
        const val FIRST_HOLE_RATIO = 0.42

        // 竹材参考密度 g/cm³：仅作管身配重粗估，不同竹种与干湿会有浮动。
        const val BAMBOO_DENSITY_G_CM3 = 0.78
        // 指孔直径建议比例：按孔直径约为内径的 0.28，保证指腹可按且不漏气。
        const val FINGER_HOLE_RATIO = 0.28
        // 薄壁件壁厚径比上限：壁厚/内径低于此值记为薄壁，Host 判定与 Stats 计数共用。
        const val THIN_WALL_RATIO = 0.18
        // 吹口孔径建议比例：吹孔直径约为内径的 0.55，供挖吹口划线参考。
        const val EMBOUCHURE_RATIO = 0.55
        // 五枚按孔相对吹孔中心的位置比例：从近吹孔端到远吹孔端依次排开，
        // 比例为工艺排样注记值，实际开孔仍以校音为准。
        val FINGER_HOLE_POSITIONS: List<Double> = listOf(0.42, 0.52, 0.61, 0.69, 0.76)
        // 参考温度：声速与温度挂钩，20℃ 为干空气参考口径。
        const val REF_TEMP_C = 20.0

        // 频段分界：基频低于低音上限判低音区，低于中音上限判中音区，其余高音区。
        const val LOW_BAND_HZ = 260.0
        const val MID_BAND_HZ = 520.0

        /** 构造一条失败结果：派生量全部置零，便于下游做安全累加而不必判空。 */
        fun invalid(code: Int, message: String): BamboofluteFormResult = BamboofluteFormResult(
            ok = false,
            errorCode = code,
            errorMessage = message,
            cavityVolumeMm3 = 0.0,
            theoreticalLengthMm = 0.0,
            fundamentalFrequencyHz = 0.0,
            firstHoleReferenceMm = 0.0,
            outerDiameterMm = 0.0,
            wallRatio = 0.0,
            fingerHoleMm = 0.0,
            embouchureMm = 0.0,
            tubeMassG = 0.0,
            tempCorrectedHz = 0.0
        )
    }
}
