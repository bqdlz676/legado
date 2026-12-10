package io.legado.app.core.host.rockeryform

/**
 * 园景形态模型：叠石、水面、廊长三类原始量，以及形态测算结果。
 * 本包只做纯数据与纯函数，不引入平台类型，便于云端 CI 单测直接覆盖。
 * 口径：疏密比看石与疏朗空间的相对关系；可见界面看石面被水映、被廊掩的折算；
 * 停留容量按石间、水际、廊下三类驻足点分别累加后向下取整。
 */

/** 错误码约定：0 正常；1 叠石数非法；2 水面非法；3 廊长非法。越界一律返回错误码，不抛异常。 */
object FormCode {
    const val OK = 0
    const val BAD_STONES = 1
    const val BAD_WATER = 2
    const val BAD_CORRIDOR = 3
}

/** 原始园景输入：stones 叠石块数；water 水面度量（面积或占比，口径由调用方约定）；corridorLength 廊长（米）。 */
data class FormInput(
    val stones: Int,
    val water: Double,
    val corridorLength: Double
)

/**
 * 形态测算结果。
 * densityRatio 疏密比：石数相对疏朗空间的比值，越大越拥塞；
 * visibleFacets 可见界面数：折算后仍露出来的石面；
 * stayCapacity 停留容量：可驻足人数，向下取整；
 * errorCode 取 FormCode；message 给中文缘由，便于界面直接展示。
 */
data class FormResult(
    val densityRatio: Double,
    val visibleFacets: Double,
    val stayCapacity: Long,
    val errorCode: Int,
    val message: String
) {
    /** 是否有效：错误码为 0 才算有效。汇总层靠这个筛掉越界结果，避免把错误值混进均值。 */
    val isValid: Boolean
        get() = errorCode == FormCode.OK
}

/**
 * 疏密比档位：按密度比阈值分成拥塞、适中、疏朗三档。
 * 阈值左闭右开：[CROWD_LOWER, ∞) 拥塞；[BALANCED_LOWER, CROWD_LOWER) 适中；[0, BALANCED_LOWER) 疏朗。
 */
enum class DensityBand(val code: Int, val label: String, val lower: Double, val upper: Double) {
    CROWDED(1, "拥塞", 3.0, Double.POSITIVE_INFINITY),
    BALANCED(2, "适中", 1.0, 3.0),
    OPEN(3, "疏朗", 0.0, 1.0);

    /** 区间文案供结果与界面展示，等值归属与 Host 的档位判定保持一致。 */
    val rangeText: String
        get() = "[$lower, $upper)"
}

/** 档位判定快照：band 为 null 当结果无效；reason 写明落档依据。 */
data class FormBandSnapshot(
    val band: DensityBand?,
    val densityRatio: Double,
    val reason: String
)

/** 停留容量分解：三类驻足点各自贡献原值，total 为向下取整后的合计，便于界面拆解容量来源。 */
data class CapacityBreakdown(
    val stoneStay: Double,
    val waterStay: Double,
    val corridorStay: Double,
    val total: Long
)

/** 两景对比快照：差值以第一景减第二景；denserId 记密度更高一景的标识，未提供标识时回落 "a"。 */
data class FormCompare(
    val densityDelta: Double,
    val facetsDelta: Double,
    val capacityDelta: Long,
    val denserId: String
)

/** 形态测算常数集中在此，调参时一处改齐，避免魔法数字散落在 Host 里。 */
object FormConstants {
    /** 每块叠石默认可见界面（顶面加两立面），水面反射在此基础上加成。 */
    const val FACETS_PER_STONE = 3.0

    /** 水面反射对可见界面的加成系数：水面占疏朗总量越大，石面倒影越丰富。 */
    const val WATER_REFLECT = 0.6

    /** 每米廊架对可见界面的遮挡折减：廊檐压顶会遮住部分石面。 */
    const val CORRIDOR_SHROUD_PER_M = 0.05

    /** 每块石间可停留人数：石隙驻足，人均占地较宽。 */
    const val PER_STONE_STAY = 0.8

    /** 每单位水面可停留人数：临水凭栏，容量高于石间。 */
    const val PER_WATER_STAY = 1.5

    /** 每米廊下可停留人数：廊下坐憩，单位长度容量最低。 */
    const val PER_CORRIDOR_STAY = 0.3

    /** 疏密比分母保底值：防止水面与廊长同时为 0 时除零，也给空园一个可解释的基准密度。 */
    const val DENSITY_DENOM_FLOOR = 1.0

    /** 可见界面折减后的下限：不允许出现负界面，负口径一律截到 0。 */
    const val FACETS_FLOOR = 0.0

    /** 拥塞档下界：密度比达到或超过此值判拥塞。 */
    const val CROWD_LOWER = 3.0

    /** 适中档下界：密度比达到此值但未到拥塞下界判适中。 */
    const val BALANCED_LOWER = 1.0
}
