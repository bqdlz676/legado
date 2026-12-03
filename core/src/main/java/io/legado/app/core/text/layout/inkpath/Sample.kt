package io.legado.app.core.text.layout.inkpath

import kotlin.math.isFinite

/**
 * 笔迹链路原始触点：屏幕采样回传的一次压点（纯数据，不可变）。
 *
 * 〔为什么存在〕后台以 60~120Hz 上报的原始序列先过本件清洗，再进抽稀 / 拟合 / 笔宽；
 * 坐标、压感、时间戳三类脏值在入口一次性收口，下游各件只面对有限、单调、区间内的点。
 *
 * @property x 触点横坐标（坐标单位 px）。
 * @property y 触点纵坐标（坐标单位 px）。
 * @property tMs 距起笔的毫秒时间戳；乱序由 [clean] 兜底，不直接进速度计算。
 * @property pressure 压感，约定区间 [0,1]；越界由 [clean] 钳制留痕。
 */
data class RawSample(
    val x: Float,
    val y: Float,
    val tMs: Long,
    val pressure: Float,
)

/**
 * 清洗后触点：坐标 / 压感已校验，时间戳已兜底；两处改过的位置随标记留痕，供统计对账。
 *
 * @property pressureClamped 压感是否被钳到 [0,1]；false 表示原值在区间内。
 * @property timeFixed 时间戳是否被上一有效值兜底；false 表示本点时间单调递增。
 */
data class CleanSample(
    val x: Float,
    val y: Float,
    val tMs: Long,
    val pressure: Float,
    val pressureClamped: Boolean,
    val timeFixed: Boolean,
)

/**
 * 清洗结果：有效点列 + 三类留痕计数。
 *
 * @property points 清洗后按原顺序保留的触点；被丢弃的非法坐标点不在此列。
 * @property invalid 坐标 / 压感非有限（NaN、Inf）被丢弃的点数。
 * @property clamped 压感越界被钳制的点数。
 * @property timeFixed 时间戳非递增、被上一有效值兜底的点数。
 */
data class SampleCleaned(
    val points: List<CleanSample>,
    val invalid: Int,
    val clamped: Int,
    val timeFixed: Int,
)

/**
 * 采样清洗内核（纯 JVM，零平台依赖）。
 *
 * 〔干什么〕把原始触点序列逐条过三道闸：坐标非有限直接丢弃；压感越 [0,1] 钳制并留痕；
 * 时间戳非递增用上一有效值兜底并留痕。本件不读时钟、不持有视图状态、不引外部几何库。
 *
 * 〔为什么时间要兜底〕速度 = 位移 / 时间增量；时间一旦回退，增量为负，速度被算成负值，
 * 笔宽映射会把「慢写」误判成「快写」甚至反向插值。故乱序点不丢坐标，只把时间钉在上一
 * 有效值上，笔画位置不漂、速度口径不坏。
 *
 * 〔边界口径〕首点无上一有效值，时间原样保留；压感非有限与坐标非有限同判 [invalid]
 * 丢弃（NaN 无法被钳到区间内，留在列里会污染后续全部距离与速度运算）。
 */
object Sample {

    /** 压感下界：越界钳到此值并留痕。 */
    const val PRESSURE_MIN: Float = 0f

    /** 压感上界：越界钳到此值并留痕。 */
    const val PRESSURE_MAX: Float = 1f

    /**
     * 入口：逐条清洗原始点列，返回有效点列与三类留痕计数。
     *
     * @param raw 原始触点列；顺序即上报顺序。
     * @return [SampleCleaned]；空输入返回空点列、计数全 0。
     */
    fun clean(raw: List<RawSample>): SampleCleaned {
        var invalid = 0
        var clamped = 0
        var timeFixed = 0
        val out = mutableListOf<CleanSample>()
        // 上一有效时间戳与「是否已有上一点」；首点不参与兜底，避免哨兵值与合法时间撞车。
        var hasLast = false
        var lastT = 0L
        for (point in raw) {
            // 坐标 / 压感非有限：距离、中点、速度在 NaN / Inf 上无法保持确定性，整点丢弃。
            if (!point.x.isFinite() || !point.y.isFinite() || !point.pressure.isFinite()) {
                invalid += 1
                continue
            }
            var pressure = point.pressure
            var pressureClamped = false
            if (pressure < PRESSURE_MIN || pressure > PRESSURE_MAX) {
                pressure = pressure.coerceIn(PRESSURE_MIN, PRESSURE_MAX)
                clamped += 1
                pressureClamped = true
            }
            var tMs = point.tMs
            var fixedTime = false
            if (hasLast && tMs <= lastT) {
                // 非递增（含相等）：钉在上一有效值上，避免时间增量为负把速度算反。
                tMs = lastT
                fixedTime = true
                timeFixed += 1
            }
            hasLast = true
            lastT = tMs
            out += CleanSample(
                x = point.x,
                y = point.y,
                tMs = tMs,
                pressure = pressure,
                pressureClamped = pressureClamped,
                timeFixed = fixedTime,
            )
        }
        return SampleCleaned(points = out, invalid = invalid, clamped = clamped, timeFixed = timeFixed)
    }
}
