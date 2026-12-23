package io.legado.app.core.relativity.sky

import io.legado.app.core.observer.GeoMath
import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 第一人称天球宿主内核（纯 JVM，可单测；相对论专题 R4 地面模式）。
 *
 * ## 职责
 *
 * 持有观测者位置 / 姿态，每帧把各卫星预采样星下点折成地平 az / el / 斜距，归站取过境
 * 窗口并算下一次倒计时，按根数纪元落时效档。罗盘 / 陀螺仪在线时姿态由传感器覆盖；
 * 缺传感器退回触屏手动拖动（初始姿态即拖动起点），两条支路都不出空白态。
 *
 * ## 不做什么
 *
 * - 不读盘、不解析 JSON、不取系统钟：utcMillis 与数据 DTO 一律由调用方传入；
 * - 不按 Kepler 根数推星历：轨道位置只插值 `subsats` 预采样点；
 * - 不做地形遮蔽 / 大气折射：球面几何地平线口径（observer_runtime.terrainOcclusion 未接线）；
 * - 不内置展示文案：档位 / 文案归 app 层，本件只出枚举与数值。
 */
class RelativitySkyHost(
    val config: RelativitySkyConfig,
    val thresholds: PassThresholds,
    val stalenessPolicy: StalenessPolicy,
    val stations: List<SkyStation>,
    satellites: List<SkySatellite>,
) {

    /** 卫星展示表（只读副本；装配侧给空表时本帧落 missing 兜底态）。 */
    val satellites: List<SkySatellite> = satellites.toList()

    /** 当前观测者快照（位置 + 姿态）；初始取数据包兜底演示点。 */
    var observer: Observer = Observer.of(
        lat = config.defaultLat,
        lng = config.defaultLng,
        altM = config.defaultAltM,
        utcMillis = 0L,
        headingDeg = config.initialAzDeg,
        pitchDeg = config.initialElDeg,
        rollDeg = 0.0,
        source = ObserverSource.MANUAL,
    )
        private set

    /** 姿态传感器是否可用（罗盘 / 陀螺仪至少一路在线）；false = 触屏手动拖动兜底。 */
    var sensorAvailable: Boolean = false
        private set

    /** 传感器最近一次姿态（度）；未在线时不参与成帧。 */
    private var sensorHeadingDeg: Double = config.initialAzDeg
    private var sensorPitchDeg: Double = config.initialElDeg
    private var sensorRollDeg: Double = 0.0

    /** 手动拖动姿态（缺传感器支路的镜头指向）。 */
    private var manualHeadingDeg: Double = config.initialAzDeg
    private var manualPitchDeg: Double = config.initialElDeg

    /** 最近一次归站站点 id；无匹配为 null。 */
    var stationId: String? = null
        private set

    // ───────────────────── 装配入口 ─────────────────────

    /** 注入观测者位置（系统定位）；越界由 [Observer.of] 归一。海拔非有限回落 0。 */
    fun setLocation(latDeg: Double, lngDeg: Double, altM: Double) {
        observer = observer.withPosition(latDeg, lngDeg, altM)
    }

    /**
     * 传感器在线标记与姿态注入。
     * @param available 罗盘 / 陀螺仪至少一路可用；false 时姿态退回手动拖动支路。
     * @param headingDeg 航向（正北 0° 顺时针）；@param pitchDeg 俯仰（上仰正）；@param rollDeg 横滚。
     */
    fun setSensorPose(available: Boolean, headingDeg: Double, pitchDeg: Double, rollDeg: Double) {
        sensorAvailable = available
        if (available) {
            sensorHeadingDeg = wrap360(headingDeg)
            sensorPitchDeg = clampEl(pitchDeg)
            sensorRollDeg = rollDeg
        }
    }

    /**
     * 触屏拖动增量（度）；只改手动支路镜头指向，不回写星历与过境窗口。
     * 右拖 az 增大、上拖 el 增大；az 按 360 循环，el 夹在 [elClampMin, elClampMax]。
     */
    fun applyDrag(dxDeg: Double, dyDeg: Double) {
        manualHeadingDeg = wrap360(manualHeadingDeg + dxDeg)
        manualPitchDeg = clampEl(manualPitchDeg + dyDeg)
    }

    // ───────────────────── 帧产物 ─────────────────────

    /** 推进一帧：返回各卫星天球落点 + 过境结论 + 时效档。纯函数确定性，同输入逐帧相等。 */
    fun frame(utcMillis: Long): SkyFrame {
        if (satellites.isEmpty()) {
            return SkyFrame(
                points = emptyList(),
                passes = emptyList(),
                staleness = Staleness.UNKNOWN,
                missing = true,
                sensorAligned = false,
                stationId = null,
            )
        }

        val heading = if (sensorAvailable) sensorHeadingDeg else manualHeadingDeg
        val pitch = if (sensorAvailable) sensorPitchDeg else manualPitchDeg
        val roll = if (sensorAvailable) sensorRollDeg else 0.0
        observer = Observer.of(
            lat = observer.lat,
            lng = observer.lng,
            altM = observer.altM,
            utcMillis = utcMillis,
            headingDeg = heading,
            pitchDeg = pitch,
            rollDeg = roll,
            source = if (sensorAvailable) ObserverSource.SENSOR else ObserverSource.MANUAL,
        )
        stationId = matchStation(observer.lat, observer.lng)

        val points = satellites.map { sat -> projectSatellite(sat, utcMillis, heading, pitch) }
        val passes = satellites.map { sat -> resolvePass(sat, utcMillis) }
        val staleness = worstStaleness(satellites, utcMillis)

        return SkyFrame(
            points = points,
            passes = passes,
            staleness = staleness,
            missing = false,
            sensorAligned = sensorAvailable,
            stationId = stationId,
        )
    }

    // ───────────────────── 天球投影（球面地平几何，口径同数据脚本 spherical_az_el） ─────────────────────

    private fun projectSatellite(
        sat: SkySatellite,
        utcMillis: Long,
        headingDeg: Double,
        pitchDeg: Double,
    ): SkySatPoint {
        val subsat = interpolateSubsat(sat, utcMillis)
        val rM = (config.earthRadiusKm + sat.altitudeKm) * 1000.0
        val rEarthM = config.earthRadiusKm * 1000.0

        val phi = observer.lat * DEG2RAD
        val phiS = subsat.lat * DEG2RAD
        val dLam = (subsat.lng - observer.lng) * DEG2RAD

        val cosSig = (sin(phiS) * sin(phi) + cos(phiS) * cos(phi) * cos(dLam)).coerceIn(-1.0, 1.0)
        val sinEl = ((rM * cosSig - rEarthM) /
            sqrt(rM * rM + rEarthM * rEarthM - 2.0 * rM * rEarthM * cosSig)).coerceIn(-1.0, 1.0)
        val el = asin(sinEl) * RAD2DEG
        // 方位角复用 core/observer 共享 bearingDeg：分母两项顺序固定 cosφ·sinφ_s − sinφ·cosφ_s·cosΔλ，
        // 写反会偏到对角（数据脚本已互证）；本层不另立一套方位角公式。
        val az = GeoMath.bearingDeg(observer.lat, observer.lng, subsat.lat, subsat.lng)
        val rangeKm = sqrt(rM * rM + rEarthM * rEarthM - 2.0 * rM * rEarthM * cosSig) / 1000.0

        val deviceAz = wrap360(az - headingDeg)
        val deviceEl = (el - pitchDeg).coerceIn(config.elClampMin, config.elClampMax)
        return SkySatPoint(
            id = sat.id,
            name = sat.name,
            nameEn = sat.nameEn,
            azDeg = az,
            elDeg = el,
            rangeKm = rangeKm,
            deviceAzDeg = deviceAz,
            deviceElDeg = deviceEl,
            visible = el >= thresholds.minElevationDeg,
            belowHorizon = el < 0.0,
        )
    }

    /** 周期内线性插值星下点；采样表为空时退回首点（兜底，不抛）。 */
    private fun interpolateSubsat(sat: SkySatellite, utcMillis: Long): SubsatPoint {
        val pts = sat.subsats
        if (pts.isEmpty()) return SubsatPoint(0.0, 0.0, 0.0, 0.0)
        if (pts.size == 1) return pts.first()
        val periodSec = sat.periodMin * 60.0
        val epochMillis = parseEpochMillis(sat.epochISO)
        val tSec = if (epochMillis != null) {
            ((utcMillis - epochMillis) / 1000.0).mod(periodSec)
        } else {
            (utcMillis / 1000.0).mod(periodSec)
        }
        if (tSec <= pts.first().tOffsetSec) return pts.first()
        if (tSec >= pts.last().tOffsetSec) return pts.last()

        var lo = 0
        var hi = pts.size - 1
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (pts[mid].tOffsetSec <= tSec) lo = mid else hi = mid
        }
        val a = pts[lo]
        val b = pts[hi]
        val span = (b.tOffsetSec - a.tOffsetSec).coerceAtLeast(1e-9)
        val f = ((tSec - a.tOffsetSec) / span).coerceIn(0.0, 1.0)
        return SubsatPoint(
            tOffsetSec = tSec,
            lat = a.lat + (b.lat - a.lat) * f,
            lng = a.lng + (b.lng - a.lng) * f,
            unwrapLng = a.unwrapLng + (b.unwrapLng - a.unwrapLng) * f,
        )
    }

    // ───────────────────── 过境窗口归站与倒计时 ─────────────────────

    private fun resolvePass(sat: SkySatellite, utcMillis: Long): PassInfo {
        val station = stationId
        val windows = station?.let { sat.windows[it] }.orEmpty()
        if (windows.isEmpty()) {
            return PassInfo(
                satelliteId = sat.id,
                stationId = station ?: "",
                stationLabel = stationLabel(station),
                countdownSec = Double.NaN,
                startSec = Double.NaN,
                endSec = Double.NaN,
                maxElDeg = Double.NaN,
                active = false,
            )
        }
        val periodSec = sat.periodMin * 60.0
        val epochMillis = parseEpochMillis(sat.epochISO)
        val tSec = if (epochMillis != null) {
            ((utcMillis - epochMillis) / 1000.0).mod(periodSec)
        } else {
            (utcMillis / 1000.0).mod(periodSec)
        }

        val active = windows.any { it.startSec <= tSec && tSec <= it.endSec }
        val upcoming = windows.firstOrNull { it.startSec > tSec }
        val countdown = when {
            active -> 0.0
            upcoming != null -> upcoming.startSec - tSec
            else -> periodSec - tSec + windows.first().startSec
        }
        val ref = upcoming ?: windows.first()
        return PassInfo(
            satelliteId = sat.id,
            stationId = station ?: "",
            stationLabel = stationLabel(station),
            countdownSec = countdown,
            startSec = ref.startSec,
            endSec = ref.endSec,
            maxElDeg = ref.maxElDeg,
            active = active,
        )
    }

    /** 就近归站：经纬度欧氏距离最小的自测站；无站点表时返回 null。 */
    private fun matchStation(lat: Double, lng: Double): String? {
        if (stations.isEmpty()) return null
        return stations.minByOrNull { hypot(it.latDeg - lat, it.lngDeg - lng) }?.id
    }

    private fun stationLabel(stationId: String?): String =
        stations.firstOrNull { it.id == stationId }?.label ?: ""

    // ───────────────────── 时效口径 ─────────────────────

    private fun worstStaleness(sats: List<SkySatellite>, utcMillis: Long): Staleness {
        var worst = Staleness.OK
        for (sat in sats) {
            when (stalenessOf(sat.epochISO, utcMillis)) {
                Staleness.LOW -> return Staleness.LOW
                Staleness.WARN -> worst = Staleness.WARN
                Staleness.UNKNOWN -> if (worst == Staleness.OK) worst = Staleness.UNKNOWN
                Staleness.OK -> Unit
            }
        }
        return worst
    }

    private fun stalenessOf(epochISO: String?, utcMillis: Long): Staleness {
        val epoch = parseEpochMillis(epochISO) ?: return Staleness.UNKNOWN
        val days = abs(utcMillis - epoch) / 86_400_000.0
        return when {
            days <= stalenessPolicy.okDays -> Staleness.OK
            days <= stalenessPolicy.warnDays -> Staleness.WARN
            else -> Staleness.LOW
        }
    }

    // ───────────────────── 归一与解析（纯工具，不引日期库） ─────────────────────

    private fun wrap360(deg: Double): Double {
        if (!deg.isFinite()) return 0.0
        var d = deg % config.azWrapDeg
        if (d < 0.0) d += config.azWrapDeg
        return d
    }

    private fun clampEl(deg: Double): Double =
        if (!deg.isFinite()) 0.0 else deg.coerceIn(config.elClampMin, config.elClampMax)

    /**
     * 解析 ISO-8601 UTC 纪元（`yyyy-MM-ddTHH:mm:ssZ`，可选小数秒）；失败返回 null。
     * 不引 java.time / 日期库：core 兼容旧版 API，且本件只需 epoch 毫秒做时效与周期归算。
     */
    private fun parseEpochMillis(iso: String?): Long? {
        if (iso.isNullOrBlank()) return null
        return runCatching {
            val t = iso.removeSuffix("Z")
            val datePart = t.substringBefore('T')
            val timePart = t.substringAfter('T', "")
            val (y, m, d) = datePart.split('-').map { it.toInt() }
            val hms = timePart.split(':')
            val h = hms.getOrElse(0) { "0" }.toIntOrNull() ?: 0
            val min = hms.getOrElse(1) { "0" }.toIntOrNull() ?: 0
            val secFrac = hms.getOrElse(2) { "0" }
            val sec = secFrac.substringBefore('.').toIntOrNull() ?: 0
            val millis = if (secFrac.contains('.')) {
                (secFrac.substringAfter('.').padEnd(3, '0').take(3)).toIntOrNull() ?: 0
            } else 0
            val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
            cal.clear()
            cal.set(y, m - 1, d, h, min, sec)
            cal.timeInMillis + millis
        }.getOrNull()
    }

    private companion object {
        const val DEG2RAD: Double = Math.PI / 180.0
        const val RAD2DEG: Double = 180.0 / Math.PI
    }
}
