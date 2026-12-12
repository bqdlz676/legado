package io.legado.app.ui.map.astro

import io.legado.app.core.chronicle.GanzhiCosmoAdvisor
import io.legado.app.core.chronicle.GanzhiCosmoContract
import io.legado.app.core.chronicle.JieqiSolver
import io.legado.app.core.chronicle.JieqiSolverContract
import io.legado.app.core.chronicle.SexagenaryCycleAdvisor
import io.legado.app.core.chronicle.SexagenaryCycleContract
import io.legado.app.core.chronicle.calendar.GanzhiDayQuery
import io.legado.app.core.chronicle.calendar.GanzhiDayResult
import io.legado.app.core.data.parse.CalendarTables
import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import io.legado.app.core.sky.CelestialCoordinateSolver
import io.legado.app.core.sky.PlanetEphemeris
import io.legado.app.core.sky.SkyEntry
import io.legado.app.core.sky.TwentyEightMansionsAdvisor
import io.legado.app.core.sky.TwentyEightMansionsContract
import java.time.Instant
import java.time.ZoneOffset

/**
 * 星象深推演桥接层（纯 JVM 装配件，不碰 Android / Compose / 资产 / 网络）。
 *
 * 〔本件职责〕把 core.sky 公开内核的深层推演结果收成界面可直接渲染的只读视图模型：
 *  - 星官侧：[SkyEntry.visibleAsterisms] 出可见星官清单，再经 [SkyEntry.skyOf] 当前时刻快照
 *  取每官地平以上成员星的方位角，回注「在哪个方位」；分区取星官目录 `parentGroup`（三垣 /
 *  四象七宿），宿属按 code 对照二十八宿内置宿表。
 *  - 天体侧：[PlanetEphemeris.solve] 解日月五星位置，黄经交 [TwentyEightMansionsAdvisor.resolve]
 *  定所在宿；赤经赤纬交 [CelestialCoordinateSolver.solve] 出地平方位 / 高度可见性；
 *  视运动方向取顺行 / 逆行 / 留；成象关系（合朔 / 冲 / 大距 / 五星连珠）单列。
 *  - 值日侧：[MansionDutyRoster] 按七元甲子配日推当日 / 次日值日宿（与日躔落宿分列，口径见下）。
 *  - 天球侧：[SkyRotationClock] 出地方恒星时 / 太阳地平高度 / 昼夜因子，供画布自转与昼夜分界。
 *
 * 〔值日 ≠ 日躔〕值日宿按日干支七元甲子轮推（纪日术数口径，28 日一周、420 日大循环）；
 * 日躔宿是太阳黄经当下落在二十八宿环带的哪一宿（天文实测口径，一年约一周天）。二者锚点、
 * 周期、口径都不同，页面分列两条，不互相顶替。
 *
 * 〔兜底口径〕任一内核调用抛错或落空表：对应层落空集合并置缺件标记，交渲染层出兜底文案，
 * 不抛穿透到页面；内核自身空表 / 拒绝态同样落空集合，不猜方位、不编宿名。
 */
internal object SkyDeepBridge {

    /** 单条可见星官的深推演视图：分区 / 宿属 / 方位 / 地平可见性。 */
    internal data class AsterismView(
        /** 星官代码（对齐二十八宿 code 口径）。 */
        val code: String,
        /** 星官名（目录原文）。 */
        val name: String,
        /** 上属分区：三垣 / 东方苍龙七宿 / 北方玄武七宿 / 西方白虎七宿 / 南方朱雀七宿；缺考落「分区待考」。 */
        val group: String,
        /** 本官即宿时的宿名（如「角宿」）；非宿官落 null。 */
        val mansionLabel: String?,
        /** 地平以上成员星中位方位角折得的八风方位；无可见成员星落 null。 */
        val direction: String?,
        /** 是否至少一颗成员星在地平以上。 */
        val aboveHorizon: Boolean,
    )

    /** 单条天体（日月五星）的深推演视图：宿属 / 方位 / 地平可见性 / 视运动。 */
    internal data class BodyView(
        /** 天体 code（sun / moon / mercury / venus / mars / jupiter / saturn）。 */
        val bodyCode: String,
        /** 展示名（日 / 月 / 水星 / 金星 / 火星 / 木星 / 土星）。 */
        val label: String,
        /** 所在宿名（黄经落宿）；未解得落 null。 */
        val mansionName: String?,
        /** 所在宿所属四象组（东方苍龙 / 北方玄武 / 西方白虎 / 南方朱雀）；未解得落 null。 */
        val mansionGroup: String?,
        /** 八风方位；地平换算失败落 null。 */
        val direction: String?,
        /** 是否地平以上（含贴地平容差带）。 */
        val aboveHorizon: Boolean,
        /** 视运动文案：顺行 / 逆行 / 留 / —（缺上一时刻不可判）。 */
        val motion: String,
        /** 是否越低精度根数有效年限（仅定性参考留痕）。 */
        val degraded: Boolean,
    )

    /** 值日宿槽位：当日 / 次日值日宿 + 日干支 / 元序留痕 + 规则出处。 */
    internal data class DutySlot(
        val todayName: String,
        val todayGroup: String,
        val tomorrowName: String,
        val ganzhi: String,
        val yuan: Int,
        val ruleSource: String,
    )

    /** 宿位画廊单条：二十八宿按四象分组上屏，附当值状态。 */
    internal enum class DutyState { TODAY, TOMORROW, IDLE }

    internal data class MansionCard(
        val code: String,
        val name: String,
        val group: String,
        val aspectKey: String,
        val aspectLabel: String,
        val index: Int,
        val dutyState: DutyState,
    )

    /** 当日纪时槽位：日干支 / 年干支 / 节气 / 月建 / 日躔宿 / 时辰干支，口径同纪年页桥接。 */
    internal data class DayCosmoSlot(
        val dayGanzhi: String,
        val yearGanzhi: String,
        val jieqi: String,
        val monthJian: String,
        val sunMansion: String?,
        /** 时辰干支（五鼠遁起时，回源 core [GanzhiCosmoAdvisor.hourGanzhi]）；不可受理落 null。 */
        val hourGanzhi: String? = null,
        val note: String?,
    )

    /** 深推演汇总视图；各层缺件标记与清单一一对应，渲染层按标记出兜底文案。 */
    internal data class DeepReport(
        /** 可见星官视图（按内核清单序）。 */
        val asterisms: List<AsterismView>,
        /** 日月五星视图（按历表返回序）。 */
        val bodies: List<BodyView>,
        /** 太阳所在宿名；未解得落 null。 */
        val sunMansion: String?,
        /** 月亮所在宿名；未解得落 null。 */
        val moonMansion: String?,
        /** 成象关系文案（合朔 / 冲 / 大距 / 五星连珠），无成象为空表。 */
        val relations: List<String>,
        /** 星官目录 / 快照层是否缺件（true 时星官层出兜底）。 */
        val asterismMissing: Boolean,
        /** 天体历表层是否缺件（true 时天体层出兜底）。 */
        val bodyMissing: Boolean,
        /** 当日值日宿槽位；缺表 / 越界落 null，[dutyMissing] 带回原因。 */
        val duty: DutySlot?,
        /** 值日宿缺件原因；null = 解得。 */
        val dutyMissing: String?,
        /** 天球自转 / 昼夜分界帧。 */
        val rotation: SkyRotationClock.RotationReport,
        /** 二十八宿四象画廊。 */
        val gallery: List<MansionCard>,
        /** 当日纪时槽位。 */
        val dayCosmo: DayCosmoSlot,
    )

    /**
     * 装配深推演汇总；[nowMillis] UTC 毫秒戳，[lat]/[lon] 无定位默认观测点，[epochYear] 历元年。
     * 全程 `runCatching` 收口：内核拒入 / 空表 / 异常不穿透，落空集合 + 缺件标记。
     */
    fun build(nowMillis: Long, lat: Double, lon: Double, epochYear: Int): DeepReport {
        // ── 星官侧：可见清单 + 当前时刻地平方位 ────────────────────────────────
        var asterisms: List<AsterismView> = emptyList()
        var asterismMissing = false
        runCatching {
            val report = SkyEntry.visibleAsterisms(lat, epochYear)
            val observer = Observer.of(
                lat = lat,
                lng = lon,
                altM = 0.0,
                utcMillis = nowMillis,
                headingDeg = 0.0,
                pitchDeg = 0.0,
                rollDeg = 0.0,
                source = ObserverSource.MANUAL,
            )
            val snapshot = SkyEntry.skyOf(observer, nowMillis, epochYear)
            val byCode = snapshot.byAsterism
            asterisms = report.visible.map { asterism ->
                val points = byCode[asterism.code].orEmpty()
                val visiblePoints = points.filter { it.visible }
                val azimuth = visiblePoints.map { it.azimuthDeg }.medianOrNull()
                AsterismView(
                    code = asterism.code,
                    name = asterism.name,
                    group = asterism.parentGroup ?: "分区待考",
                    mansionLabel = mansionNameOf(asterism.code),
                    direction = azimuth?.let { directionOf(it) },
                    aboveHorizon = visiblePoints.isNotEmpty(),
                )
            }
        }.onFailure { asterismMissing = true }

        // ── 天体侧：日月五星位置 + 落宿 + 地平方位 + 视运动 ─────────────────────
        var bodies: List<BodyView> = emptyList()
        var relations: List<String> = emptyList()
        var bodyMissing = false
        var sunMansion: String? = null
        var moonMansion: String? = null
        runCatching {
            val result = PlanetEphemeris.solve(
                ids = PlanetEphemeris.BodyId.entries.toList(),
                utcMillis = nowMillis,
                // 取一日前时刻算黄经日变化，供内核判顺行 / 逆行 / 留；缺上一时刻则落「—」。
                prevMillis = nowMillis - ONE_DAY_MS,
            )
            if (result is PlanetEphemeris.EphemerisResult.Solved) {
                bodies = result.positions.map { position ->
                    val mansion = TwentyEightMansionsAdvisor.resolve(position.eclipticLongitudeDeg)
                    val (mansionName, mansionGroup) = when (mansion) {
                        is TwentyEightMansionsContract.MansionResult.Resolved ->
                            mansion.name to mansion.group
                        else -> null to null
                    }
                    val horizon = CelestialCoordinateSolver.solve(
                        target = CelestialCoordinateSolver.SkyTarget(position.raDeg, position.decDeg),
                        observer = CelestialCoordinateSolver.SkyObserver(latDeg = lat, lonDeg = lon, observerYear = epochYear),
                        utcMillis = nowMillis,
                    )
                    val (azimuth, above) = when (horizon) {
                        is CelestialCoordinateSolver.CelestialResult.Solved ->
                            horizon.azimuthDeg to (horizon.visibility == CelestialCoordinateSolver.Visibility.ABOVE_HORIZON)
                        else -> null to false
                    }
                    BodyView(
                        bodyCode = position.body.code,
                        label = bodyLabel(position.body),
                        mansionName = mansionName,
                        mansionGroup = mansionGroup,
                        direction = azimuth?.let { directionOf(it) },
                        aboveHorizon = above,
                        motion = motionLabel(position.direction),
                        degraded = position.degraded,
                    )
                }
                sunMansion = bodies.firstOrNull { it.bodyCode == "sun" }?.mansionName
                moonMansion = bodies.firstOrNull { it.bodyCode == "moon" }?.mansionName
                relations = result.relations.mapNotNull { relationLabel(it) }
            } else {
                bodyMissing = true
            }
        }.onFailure { bodyMissing = true }

        // ── 值日侧：七元甲子配日推当日 / 次日值日宿 ────────────────────────────
        val local = Instant.ofEpochMilli(nowMillis + ZONE_OFFSET_MINUTES * 60_000L)
            .atOffset(ZoneOffset.ofHours(8))
        val date = local.toLocalDate()
        var duty: DutySlot? = null
        var dutyMissing: String? = null
        var dutyTodayCode: String? = null
        var dutyTomorrowCode: String? = null
        when (val dutyResult = MansionDutyRoster.resolve(date)) {
            is MansionDutyRoster.DutyResult.Resolved -> {
                duty = DutySlot(
                    todayName = dutyResult.today.name,
                    todayGroup = dutyResult.today.group,
                    tomorrowName = dutyResult.tomorrow.name,
                    ganzhi = dutyResult.ganzhi,
                    yuan = dutyResult.yuan,
                    ruleSource = MansionDutyRoster.RULE_SOURCE,
                )
                dutyTodayCode = dutyResult.today.code
                dutyTomorrowCode = dutyResult.tomorrow.code
            }
            is MansionDutyRoster.DutyResult.Missing -> dutyMissing = dutyResult.reason
        }

        // ── 天球侧：恒星时 / 太阳地平高度 / 昼夜因子 ───────────────────────────
        val rotation = SkyRotationClock.rotate(nowMillis, lat, lon, epochYear)

        // ── 画廊：二十八宿按四象分组，标当日 / 次日当值 ────────────────────────
        val gallery = TwentyEightMansionsContract.Contract.TABLE.mapIndexed { index, entry ->
            val aspect = MansionAspectPalette.aspectOf(entry.group)
            val state = when (entry.code) {
                dutyTodayCode -> DutyState.TODAY
                dutyTomorrowCode -> DutyState.TOMORROW
                else -> DutyState.IDLE
            }
            MansionCard(
                code = entry.code,
                name = entry.name,
                group = entry.group,
                aspectKey = aspect.key,
                aspectLabel = aspect.label,
                index = index,
                dutyState = state,
            )
        }

        // ── 当日纪时槽位：口径同纪年页桥接（节气 / 年干支 / 月建 / 日躔宿）──────
        val dayCosmo = buildDayCosmo(
            nowMillis = nowMillis,
            date = date,
            year = local.year,
            month = local.monthValue,
            hour = local.hour,
            dayGanzhi = duty?.ganzhi,
            sunMansion = sunMansion,
        )

        return DeepReport(
            asterisms = asterisms,
            bodies = bodies,
            sunMansion = sunMansion,
            moonMansion = moonMansion,
            relations = relations,
            asterismMissing = asterismMissing,
            bodyMissing = bodyMissing,
            duty = duty,
            dutyMissing = dutyMissing,
            rotation = rotation,
            gallery = gallery,
            dayCosmo = dayCosmo,
        )
    }

    // ── 当日纪时装配（纯内核公开入口，口径同 InkChronicleBridge）─────────────────

    private fun buildDayCosmo(
        nowMillis: Long,
        date: java.time.LocalDate,
        year: Int,
        month: Int,
        hour: Int,
        dayGanzhi: String?,
        sunMansion: String?,
    ): DayCosmoSlot {
        val jieqiName = when (
            val out = JieqiSolver.solve(
                utcMillis = nowMillis,
                zoneOffsetMinutes = ZONE_OFFSET_MINUTES,
                followLocalDay = true,
                snap = JieqiSolverContract.SnapRequest(enabled = false, radiusDeg = 0.0),
            )
        ) {
            is JieqiSolverContract.JieqiOutcome.Resolved -> out.snapshot.termName
            is JieqiSolverContract.JieqiOutcome.InsufficientData -> "节气待定"
        }

        val yearGanzhi = when (val r = SexagenaryCycleAdvisor.resolveYear(year)) {
            is SexagenaryCycleContract.CycleResult.Resolved -> "${r.ganzhi}（${r.zodiac}）"
            else -> "干支待定"
        }
        val monthJian = when (val r = GanzhiCosmoAdvisor.monthJian(month, pastJieqi = true, leapMonth = false)) {
            is GanzhiCosmoContract.MonthJianResult.Resolved -> r.branch
            else -> "—"
        }

        var dayGanzhiText = dayGanzhi ?: "干支待定"
        var note: String? = "值日宿按日干支七元甲子轮推；日躔宿为太阳黄经所在宿，二者口径不同，分列不互替。"
        if (dayGanzhi == null) {
            val tables = runCatching { CalendarTables.fromRegistry() }.getOrNull()
            val dayResult = tables?.let { GanzhiDayQuery.from(it).of(date) }
            if (dayResult is GanzhiDayResult.Missing) {
                dayGanzhiText = "干支待定"
                note = "日干支缺表：${dayResult.reason}；值日宿与日躔宿口径分列。"
            }
        }

        // 时辰干支（起例回源 core 五鼠遁）：日干未知 / 时辰越界落 null，不默认起甲、不就近归支。
        val hourGanzhi: String? = when {
            dayGanzhi == null || dayGanzhiText == "干支待定" -> null
            else -> when (val h = GanzhiCosmoAdvisor.hourGanzhi(hour, dayGanzhiText)) {
                is GanzhiCosmoContract.HourGanzhiResult.Resolved -> h.ganzhi
                else -> null
            }
        }

        return DayCosmoSlot(
            dayGanzhi = dayGanzhiText,
            yearGanzhi = yearGanzhi,
            jieqi = jieqiName,
            monthJian = monthJian,
            sunMansion = sunMansion,
            hourGanzhi = hourGanzhi,
            note = note,
        )
    }

    // ── 纯展示小工具（同口径可单测，不引平台类型）─────────────────────────────

    /** 八风方位：方位角正北 0° 顺时针，东 90 / 南 180 / 西 270；按 45° 扇区折中文。 */
    internal fun directionOf(azimuthDeg: Double): String {
        val norm = ((azimuthDeg % 360.0) + 360.0) % 360.0
        val sector = Math.round(norm / 45.0).toInt() % WIND_LABELS.size
        return WIND_LABELS[sector]
    }

    /** 视运动方向文案：缺上一时刻不可判落「—」。 */
    internal fun motionLabel(direction: PlanetEphemeris.Direction): String = when (direction) {
        PlanetEphemeris.Direction.DIRECT -> "顺行"
        PlanetEphemeris.Direction.RETROGRADE -> "逆行"
        PlanetEphemeris.Direction.STATIONARY -> "留"
        PlanetEphemeris.Direction.UNKNOWN -> "—"
    }

    /** 天体展示名：古典五星以通行今名为准，日 / 月单列。 */
    internal fun bodyLabel(body: PlanetEphemeris.BodyId): String = when (body) {
        PlanetEphemeris.BodyId.SUN -> "日"
        PlanetEphemeris.BodyId.MOON -> "月"
        PlanetEphemeris.BodyId.MERCURY -> "水星"
        PlanetEphemeris.BodyId.VENUS -> "金星"
        PlanetEphemeris.BodyId.MARS -> "火星"
        PlanetEphemeris.BodyId.JUPITER -> "木星"
        PlanetEphemeris.BodyId.SATURN -> "土星"
    }

    /** 星官 code 对照二十八宿内置宿表；命中（本官即宿）返宿名，否则 null。 */
    private fun mansionNameOf(code: String): String? =
        TwentyEightMansionsContract.Contract.TABLE.firstOrNull { it.code == code }?.name

    /** 成象关系文案；[PlanetEphemeris.RelationKind.NONE] 不入返回序列。 */
    private fun relationLabel(relation: PlanetEphemeris.BodyRelation): String? = when (relation.kind) {
        PlanetEphemeris.RelationKind.CONJUNCTION -> "日月合朔"
        PlanetEphemeris.RelationKind.OPPOSITION -> "日月冲"
        PlanetEphemeris.RelationKind.GREATEST_ELONGATION -> "${bodyLabel(relation.bodyB)}大距"
        PlanetEphemeris.RelationKind.FIVE_PEERS_CONJUNCTION -> "五星连珠"
        PlanetEphemeris.RelationKind.NONE -> null
    }

    /** 方位角中位值：样本空落 null；偶数样本取两中值均值。 */
    private fun List<Double>.medianOrNull(): Double? {
        if (isEmpty()) return null
        val sorted = sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 八风方位标签序：正北起顺时针。 */
    private val WIND_LABELS = listOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")

    /** 一日毫秒数：视运动方向判定的上一时刻步长。 */
    private const val ONE_DAY_MS: Long = 86_400_000L

    /** 东八区偏移分钟；与纪年页 / 既有星象页同一口径。 */
    private const val ZONE_OFFSET_MINUTES: Int = 480
}
