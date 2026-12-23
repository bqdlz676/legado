package io.legado.app.core.host.battlescan

/**
 * 战场态势扫描模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：给定两方单位的平面坐标与各自射程，跨方两两配对；距离在任一单位射程内即构成交战，
 * 交战对按距离升序排出接敌顺序；非法入参由宿主判 Failed，不做静默兜底。
 */

/** 阵营：左翼 / 右翼；交战只在异侧之间成立。 */
enum class UnitSide {
    Left,
    Right,
}

/**
 * 一个战场单位。
 *
 * @property id 单位标识，同批次内唯一且非空。
 * @property side 所属阵营。
 * @property x 平面横坐标。
 * @property y 平面纵坐标。
 * @property range 射程（欧氏距离口径），不得为负。
 */
data class ScanUnit(
    val id: String,
    val side: UnitSide,
    val x: Double,
    val y: Double,
    val range: Double,
)

/**
 * 一条交战记录：左翼单位与右翼单位的一对接敌关系。
 *
 * @property leftId 左翼单位标识。
 * @property rightId 右翼单位标识。
 * @property distance 两单位间欧氏距离。
 * @property reach 覆盖该距离的较大一方射程。
 */
data class Engagement(
    val leftId: String,
    val rightId: String,
    val distance: Double,
    val reach: Double,
)

/**
 * 扫描事件回执集合。
 */
sealed interface ScanEvent {

    /** 输入一次态势扫描：单位只读表 [units]，调用时刻 [nowMs] 由外部传入。 */
    data class Probe(
        val units: List<ScanUnit>,
        val nowMs: Long,
    ) : ScanEvent

    /** 扫描结果回执：交战只读表 [engagements] 与交战对数 [pairCount]。 */
    data class Result(
        val engagements: List<Engagement>,
        val pairCount: Int,
    ) : ScanEvent
}
