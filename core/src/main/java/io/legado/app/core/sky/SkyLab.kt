package io.legado.app.core.sky

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import io.legado.app.core.sky.catalog.AsterismCatalogSky
import io.legado.app.core.sky.catalog.StarCatalog

/**
 * 星空实验台 · 年代 / 纬度可调的天球对照内核（纯 JVM、确定性、零平台依赖）。
 *
 * ## 职责
 *
 * - [atEpoch]：固定观测点（赤道 / 本初子午线），只调历元年看岁差推移。
 * - [visibleAsterisms]：固定历元，调纬度看哪些星官沉到地平以下、哪些仍可见。
 *
 * 与观测台 [SkyView] 共用 [SkyKernel] 同一渲染路径；同一观测者 / 时刻 / 历元下，
 * 两路读出的方位角 / 高度角必须逐位一致（单测断言容差 1e-9）。
 *
 * ## 边界口径
 *
 * - 时刻由历元年确定性推得（儒略日换算，不引日期库、不读系统时钟）；实验室口径不接传感器。
 * - 星表 / 星官缺件：快照空、可见清单空，不抛异常。
 * - 可见判定与观测台一致：`elevationDeg > 0`；星官可见 = 成员星中至少一颗在地平以上。
 */
class SkyLab private constructor(
    private val view: SkyView,
    private val stars: StarCatalog,
    private val asterisms: AsterismCatalogSky,
) {

    /** 实验台对照结论：某纬度某历元下可见 / 不可见星官分列。 */
    data class LabReport(
        /** 历元年（岁差目标历元）。 */
        val epochYear: Int,
        /** 对照纬度（度，北正南负）。 */
        val latitude: Double,
        /** 成员中至少一颗地平以上的星官清单（按代码升序）。 */
        val visible: List<AsterismCatalogSky.SkyAsterism>,
        /** 其余星官（成员全在地平以下，或无解析成功成员）。 */
        val hidden: List<AsterismCatalogSky.SkyAsterism>,
    )

    /**
     * 历元快照：固定赤道观测点，时刻由历元年推得；只调年代看岁差。
     */
    fun atEpoch(year: Int): SkyView.SkySnapshot {
        val observer = labObserver(0.0, year)
        return snapshot(observer, observer.utcMillis, year)
    }

    /**
     * 纬度对照：固定历元、本初子午线，返回可见 / 不可见星官分列清单。
     */
    fun visibleAsterisms(latitude: Double, epochYear: Int): LabReport {
        val observer = labObserver(latitude, epochYear)
        val snapshot = snapshot(observer, observer.utcMillis, epochYear)
        val visibleIds = snapshot.byAsterism
            .filter { (_, points) -> points.any { it.visible } }
            .keys
        val all = asterisms.asterismsOf(stars)
        val visible = all.filter { it.code in visibleIds }
        val hidden = all.filter { it.code !in visibleIds }
        return LabReport(
            epochYear = epochYear,
            latitude = latitude,
            visible = visible,
            hidden = hidden,
        )
    }

    /** 共享渲染路径：与 [SkyView.skyOf] 同一内核，保证两路同值。 */
    internal fun snapshot(observer: Observer, at: Long, epochYear: Int): SkyView.SkySnapshot =
        view.skyOf(observer, at, epochYear)

    /** 实验室观测者：纬度入参、经度 0、姿态归零、手工来源；时刻由历元年推得。 */
    private fun labObserver(latitude: Double, year: Int): Observer {
        val utcMillis = millisOfYear(year)
        return Observer.of(
            lat = latitude,
            lng = 0.0,
            altM = 0.0,
            utcMillis = utcMillis,
            headingDeg = 0.0,
            pitchDeg = 0.0,
            rollDeg = 0.0,
            source = ObserverSource.MANUAL,
        )
    }

    /**
     * 公历年 → UTC 毫秒戳：JD = J2000 + (year−2000)·365.25；
     * 纯算术推历，不引 `java.time`；年份越界仍出确定性数值，交求解器留痕。
     */
    private fun millisOfYear(year: Int): Long {
        val jd = JD_J2000 + (year - EPOCH_J2000_YEAR) * DAYS_PER_YEAR
        return ((jd - JD_UNIX_EPOCH) * MS_PER_DAY).toLong()
    }

    companion object {
        /** 1970-01-01 00:00:00 UTC 对应的儒略日（与求解器同口径）。 */
        private const val JD_UNIX_EPOCH: Double = 2440587.5

        /** J2000.0 历元儒略日（2000-01-01 12:00:00 UT）。 */
        private const val JD_J2000: Double = 2451545.0

        /** 年折儒略日：365.25 日 / 年（低精度历法式，实验室演示口径）。 */
        private const val DAYS_PER_YEAR: Double = 365.25

        /** 一日毫秒数。 */
        private const val MS_PER_DAY: Double = 86_400_000.0

        /** J2000 公历年；与岁差起算历元对齐。 */
        private const val EPOCH_J2000_YEAR: Int = 2000

        /** 注册表工厂：与观测台同一句柄装配；供给未注入落空表降级态。 */
        fun fromRegistry(): SkyLab {
            val view = SkyView.fromRegistry()
            val stars = StarCatalog.fromRegistry()
            val asterisms = AsterismCatalogSky.fromRegistry(stars)
            return SkyLab(view, stars, asterisms)
        }

        /** 文本装配口径：测试注入内联样本；缺件文本按空表处理。 */
        fun fromText(
            starsText: String?,
            namesText: String?,
            asterismsText: String?,
            membersText: String?,
        ): SkyLab {
            val view = SkyView.fromText(starsText, namesText, asterismsText, membersText)
            val stars = StarCatalog.fromText(starsText, namesText)
            val asterisms = AsterismCatalogSky.fromText(asterismsText, membersText, stars)
            return SkyLab(view, stars, asterisms)
        }

        /** 空供给口径：实验台结论恒为空，不崩（装配缺失占位）。 */
        fun empty(): SkyLab {
            val view = SkyView.empty()
            val stars = StarCatalog.empty()
            val asterisms = AsterismCatalogSky.empty(stars)
            return SkyLab(view, stars, asterisms)
        }
    }
}
