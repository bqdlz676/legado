package io.legado.app.core.sky

import io.legado.app.core.observer.Observer
import io.legado.app.core.sky.catalog.AsterismCatalogSky
import io.legado.app.core.sky.catalog.Precession
import io.legado.app.core.sky.catalog.StarCatalog
import io.legado.app.core.sky.catalog.StarEntry

/**
 * 星空观测台 · 观测者天球视图内核（纯 JVM、确定性、零平台依赖）。
 *
 * ## 职责
 *
 * 给定观测者（经纬度 / 时刻，走 [Observer] 快照）与历元年，把星表每颗星：
 * ① 按 [Precession] 从 J2000 赤道坐标推算到目标历元；
 * ② 交 [CelestialCoordinateSolver] 做赤道 → 地平换算，出方位角 / 高度角；
 * ③ 按星官归属分组；地平以下同样出值（el 为负，`visible=false`），不剔除、不空白。
 *
 * 本件只出角度数值与分组快照，不投影到屏幕、不接相机、不绘制；实验台 [SkyLab] 与本件
 * 共用同一渲染内核 [SkyKernel]，同一实体两路读出同一个数（单测容差 1e-9）。
 *
 * ## 边界口径
 *
 * - 星表 / 星官表缺件：快照点数为 0，不抛异常；分组落空集合。
 * - 换算非法条目：方位角记 0.0、高度角记 -90°、不可见，点仍出现在清单内。
 * - 可见口径：`elevationDeg > 0`（严格大于 0；贴地平不算可见）。
 */
class SkyView private constructor(
    private val stars: StarCatalog,
    private val asterisms: AsterismCatalogSky,
) {

    /**
     * 单星天球落点：历元赤道坐标 + 地平坐标 + 归属星官；地平以下同样出全字段。
     */
    data class StarSkyPoint(
        /** stars.csv `id`；成员表 starId 按此列。 */
        val starId: String,
        /** Hipparcos 编号；缺考落 null。 */
        val hip: Int?,
        /** 展示专名：主名优先，缺主名取首条专名；全无专名落 null。 */
        val displayName: String?,
        /** 目标历元赤经（度，[0,360)）。 */
        val raEpoch: Double,
        /** 目标历元赤纬（度，[-90,90]）。 */
        val decEpoch: Double,
        /** 方位角（度，正北 0° 顺时针）。 */
        val azimuthDeg: Double,
        /** 高度角（度，-90 ~ 90；地平以下为负）。 */
        val elevationDeg: Double,
        /** 是否地平以上：严格 `elevationDeg > 0`。 */
        val visible: Boolean,
        /** 所属星官代码清单；不入任何星官为空表。 */
        val asterismIds: List<String>,
    )

    /**
     * 天球快照：观测者 + 历元 + 全量落点 + 星官分组；地平以下点保留在 [points] 内。
     */
    data class SkySnapshot(
        /** 历元年（岁差推算目标历元）。 */
        val epochYear: Int,
        /** 观测者快照原样回显。 */
        val observer: Observer,
        /** 全量星点（含地平以下）；稳定序：starId 升序。 */
        val points: List<StarSkyPoint>,
        /** 星官代码 → 该官成员星点清单。 */
        val byAsterism: Map<String, List<StarSkyPoint>>,
        /** 不入任何星官的星点。 */
        val unassigned: List<StarSkyPoint>,
        /** 地平以上星点数。 */
        val visibleCount: Int,
        /** 地平以下（含贴地平）星点数。 */
        val belowCount: Int,
    )

    /**
     * 观测台入口：观测者 + 时刻 + 历元 → 天球快照。纯函数确定性，同输入逐位一致。
     *
     * @param observer 观测者快照（经纬度 / 姿态 / 时刻由快照携带，本件不读时钟）。
     * @param at 观测时刻 UTC 毫秒戳；交求解器推地方恒星时。
     * @param epochYear 岁差目标历元年（如 2000 / 2050）。
     */
    fun skyOf(observer: Observer, at: Long, epochYear: Int): SkySnapshot =
        SkyKernel.render(stars, asterisms, observer, at, epochYear)

    companion object {
        /** 注册表工厂：星表与星官目录经注册表句柄装配；供给未注入时落空表降级态。 */
        fun fromRegistry(): SkyView {
            val catalog = StarCatalog.fromRegistry()
            val asterisms = AsterismCatalogSky.fromRegistry(catalog)
            return SkyView(catalog, asterisms)
        }

        /** 文本装配口径：测试注入内联样本；缺件文本按空表处理。 */
        fun fromText(
            starsText: String?,
            namesText: String?,
            asterismsText: String?,
            membersText: String?,
        ): SkyView {
            val catalog = StarCatalog.fromText(starsText, namesText)
            val asterisms = AsterismCatalogSky.fromText(asterismsText, membersText, catalog)
            return SkyView(catalog, asterisms)
        }

        /** 空供给口径：快照恒为空表，不崩（装配缺失占位）。 */
        fun empty(): SkyView {
            val catalog = StarCatalog.empty()
            val asterisms = AsterismCatalogSky.empty(catalog)
            return SkyView(catalog, asterisms)
        }
    }
}

/**
 * 渲染内核：观测台 [SkyView] 与实验台 [SkyLab] 共用同一套换算与分组路径，
 * 保证同一实体两路读数逐位一致；internal 不对外暴露装配细节。
 */
internal object SkyKernel {

    /** J2000 历元公历年；星表坐标按 J2000 固定，岁差自此起算。 */
    private const val J2000_YEAR: Double = 2000.0

    /** 渲染主路径：逐星岁差 → 地平换算 → 分组；非法条目降级出值，不剔除。 */
    fun render(
        stars: StarCatalog,
        asterisms: AsterismCatalogSky,
        observer: Observer,
        at: Long,
        epochYear: Int,
    ): SkyView.SkySnapshot {
        val targets = stars.all().map { entry ->
            val (raEpoch, decEpoch) = Precession.precess(
                entry.raDeg, entry.decDeg, J2000_YEAR, epochYear.toDouble(),
            )
            val point = solvePoint(entry, raEpoch, decEpoch, observer, at, epochYear, asterisms)
            point
        }
        val ordered = targets.sortedBy { it.starId }
        // 一星入多官时在每个官清单内各挂一份；不入官的进 unassigned。
        val byAsterism = LinkedHashMap<String, MutableList<SkyView.StarSkyPoint>>()
        val unassigned = mutableListOf<SkyView.StarSkyPoint>()
        for (point in ordered) {
            if (point.asterismIds.isEmpty()) {
                unassigned += point
            } else {
                point.asterismIds.forEach { code ->
                    byAsterism.getOrPut(code) { mutableListOf() } += point
                }
            }
        }
        return SkyView.SkySnapshot(
            epochYear = epochYear,
            observer = observer,
            points = ordered,
            byAsterism = byAsterism,
            unassigned = unassigned,
            visibleCount = ordered.count { it.visible },
            belowCount = ordered.count { !it.visible },
        )
    }

    /** 单星地平换算：求解器非法分支降级出值（az 0 / el -90 / 不可见），点不丢。 */
    private fun solvePoint(
        entry: StarEntry,
        raEpoch: Double,
        decEpoch: Double,
        observer: Observer,
        at: Long,
        epochYear: Int,
        asterisms: AsterismCatalogSky,
    ): SkyView.StarSkyPoint {
        val result = CelestialCoordinateSolver.solve(
            target = CelestialCoordinateSolver.SkyTarget(raEpoch, decEpoch),
            observer = CelestialCoordinateSolver.SkyObserver(
                latDeg = observer.lat,
                lonDeg = observer.lng,
                observerYear = epochYear,
            ),
            utcMillis = at,
        )
        val (az, el) = when (result) {
            is CelestialCoordinateSolver.CelestialResult.Solved ->
                result.azimuthDeg to result.altitudeDeg
            else -> 0.0 to -90.0
        }
        val primaryName = entry.names.firstOrNull { it.isPrimary == true }?.name
            ?: entry.names.firstOrNull()?.name
        return SkyView.StarSkyPoint(
            starId = entry.id,
            hip = entry.hip,
            displayName = primaryName,
            raEpoch = raEpoch,
            decEpoch = decEpoch,
            azimuthDeg = az,
            elevationDeg = el,
            visible = el > 0.0,
            asterismIds = asterisms.asterismsOfStar(entry.id),
        )
    }
}
