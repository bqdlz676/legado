package io.legado.app.ui.map.astro

import android.content.Intent
import java.time.LocalDate

/**
 * 星象 ↔ 纪年 / 日课 日级联动契约（Intent extra 键单点维护件）。
 *
 * 〔为什么单点〕星象页写出、纪年页读取，反向跳转亦然；键名散落在两侧会漂移、错读。
 * 全部 extra 键、日级快照字段、写入 / 读取序列化收口在本件：两侧只调 [putDaySnapshot] 与
 * [readDaySnapshot]，不自拼键名、不引入第二种 extra 口径。
 *
 * 〔字段口径〕日级条目：公历日期（yyyy-MM-dd，东八）、日干支、值日宿（七元甲子配日）、
 * 日躔宿（太阳黄经落宿）、月离宿（月亮黄经落宿）、节气、年干支、月建、时辰干支（五鼠遁）；
 * 观测点经纬度与定位来源随快照回传。缺项一律落 `null`，不写 0 假装实测、不就近填默认值。
 *
 * 〔边界〕本件纯数据 + Intent 序列化，不读墙钟、不联网、不持有页面引用；日期解析失败由
 * 调用方回落当日墙钟，本件不外推历日。
 */
data class SkyDaySnapshot(
    /** 公历日期 `yyyy-MM-dd`（东八口径）；缺项 null = 调用方按当日墙钟起例。 */
    val dateText: String? = null,
    /** 日干支两字（如「庚申」）；缺表 / 越界落 null。 */
    val dayGanzhi: String? = null,
    /** 当日值日宿名（七元甲子配日轮步）；无值日结果落 null。 */
    val dutyMansion: String? = null,
    /** 值日宿所属四象组名；无值日结果落 null。 */
    val dutyGroup: String? = null,
    /** 日躔宿：太阳当下黄经所在宿（天文实测口径）；未解得落 null。 */
    val sunMansion: String? = null,
    /** 月离宿：月亮当下黄经所在宿（天文实测口径）；未解得落 null。 */
    val moonMansion: String? = null,
    /** 当日节气名；内核拒绝态落 null。 */
    val jieqi: String? = null,
    /** 年干支（含生肖注）；待定落 null。 */
    val yearGanzhi: String? = null,
    /** 月建地支；不可受理落 null。 */
    val monthJian: String? = null,
    /** 时辰干支（五鼠遁起时）；日干未知 / 时辰越界落 null。 */
    val hourGanzhi: String? = null,
    /** 观测点纬度（度）；非实测链路落 null，不写 0。 */
    val latitude: Double? = null,
    /** 观测点经度（度，东经为正）；非实测链路落 null，不写 0。 */
    val longitude: Double? = null,
    /** 定位来源：[SOURCE_SYSTEM] 系统定位 / [SOURCE_HANDOFF] 宿主快照 / [SOURCE_DEFAULT] 长安示意。 */
    val locationSource: String? = null,
    /** 降级说明一句；实测链路为 null。 */
    val locationNote: String? = null,
    /** 快照是否由星象页写出（反向跳转回星象时置回 false，供两侧标注来向）。 */
    val fromSky: Boolean = false,
) {

    companion object {
        /** 系统最后一次已知定位（GPS → 网络缓存）。 */
        const val SOURCE_SYSTEM = "system"

        /** 地球仪宿主 hand-off 快照携带的观测点。 */
        const val SOURCE_HANDOFF = "handoff"

        /** 无定位 / 无快照时回落的长安示意观测点。 */
        const val SOURCE_DEFAULT = "default"

        // ── extra 键：全仓唯一命名口，两侧禁止另造键名 ──────────────────────────────
        const val EXTRA_DATE = "io.legado.app.extra.SKY_DAY_DATE"
        const val EXTRA_DAY_GANZHI = "io.legado.app.extra.SKY_DAY_GANZHI"
        const val EXTRA_DUTY_MANSION = "io.legado.app.extra.SKY_DUTY_MANSION"
        const val EXTRA_DUTY_GROUP = "io.legado.app.extra.SKY_DUTY_GROUP"
        const val EXTRA_SUN_MANSION = "io.legado.app.extra.SKY_SUN_MANSION"
        const val EXTRA_MOON_MANSION = "io.legado.app.extra.SKY_MOON_MANSION"
        const val EXTRA_JIEQI = "io.legado.app.extra.SKY_JIEQI"
        const val EXTRA_YEAR_GANZHI = "io.legado.app.extra.SKY_YEAR_GANZHI"
        const val EXTRA_MONTH_JIAN = "io.legado.app.extra.SKY_MONTH_JIAN"
        const val EXTRA_HOUR_GANZHI = "io.legado.app.extra.SKY_HOUR_GANZHI"
        const val EXTRA_LATITUDE = "io.legado.app.extra.SKY_LATITUDE"
        const val EXTRA_LONGITUDE = "io.legado.app.extra.SKY_LONGITUDE"
        const val EXTRA_LOCATION_SOURCE = "io.legado.app.extra.SKY_LOCATION_SOURCE"
        const val EXTRA_LOCATION_NOTE = "io.legado.app.extra.SKY_LOCATION_NOTE"
        const val EXTRA_FROM_SKY = "io.legado.app.extra.SKY_FROM_SKY"

        /**
         * 日期 → 东八当日正午 UTC 毫秒戳；解析失败落 null，调用方回落墙钟，不在此跨日推算。
         */
        fun dateTextToEpochMillis(dateText: String?): Long? {
            if (dateText.isNullOrBlank()) return null
            return runCatching {
                LocalDate.parse(dateText)
                    .atTime(12, 0)
                    .toInstant(java.time.ZoneOffset.ofHours(8))
                    .toEpochMilli()
            }.getOrNull()
        }
    }
}

/** 写入日级快照：缺项字段不写 extra（读取侧按 null 兜底），不塞空串 / 0 占位。 */
fun Intent.putDaySnapshot(snapshot: SkyDaySnapshot) {
    snapshot.dateText?.let { putExtra(SkyDaySnapshot.EXTRA_DATE, it) }
    snapshot.dayGanzhi?.let { putExtra(SkyDaySnapshot.EXTRA_DAY_GANZHI, it) }
    snapshot.dutyMansion?.let { putExtra(SkyDaySnapshot.EXTRA_DUTY_MANSION, it) }
    snapshot.dutyGroup?.let { putExtra(SkyDaySnapshot.EXTRA_DUTY_GROUP, it) }
    snapshot.sunMansion?.let { putExtra(SkyDaySnapshot.EXTRA_SUN_MANSION, it) }
    snapshot.moonMansion?.let { putExtra(SkyDaySnapshot.EXTRA_MOON_MANSION, it) }
    snapshot.jieqi?.let { putExtra(SkyDaySnapshot.EXTRA_JIEQI, it) }
    snapshot.yearGanzhi?.let { putExtra(SkyDaySnapshot.EXTRA_YEAR_GANZHI, it) }
    snapshot.monthJian?.let { putExtra(SkyDaySnapshot.EXTRA_MONTH_JIAN, it) }
    snapshot.hourGanzhi?.let { putExtra(SkyDaySnapshot.EXTRA_HOUR_GANZHI, it) }
    snapshot.latitude?.let { putExtra(SkyDaySnapshot.EXTRA_LATITUDE, it) }
    snapshot.longitude?.let { putExtra(SkyDaySnapshot.EXTRA_LONGITUDE, it) }
    snapshot.locationSource?.let { putExtra(SkyDaySnapshot.EXTRA_LOCATION_SOURCE, it) }
    snapshot.locationNote?.let { putExtra(SkyDaySnapshot.EXTRA_LOCATION_NOTE, it) }
    putExtra(SkyDaySnapshot.EXTRA_FROM_SKY, snapshot.fromSky)
}

/** 读取日级快照：键缺失 / 类型不符落对应 null 槽位，不抛穿透到页面。 */
fun Intent.readDaySnapshot(): SkyDaySnapshot = runCatching {
    SkyDaySnapshot(
        dateText = getStringExtra(SkyDaySnapshot.EXTRA_DATE),
        dayGanzhi = getStringExtra(SkyDaySnapshot.EXTRA_DAY_GANZHI),
        dutyMansion = getStringExtra(SkyDaySnapshot.EXTRA_DUTY_MANSION),
        dutyGroup = getStringExtra(SkyDaySnapshot.EXTRA_DUTY_GROUP),
        sunMansion = getStringExtra(SkyDaySnapshot.EXTRA_SUN_MANSION),
        moonMansion = getStringExtra(SkyDaySnapshot.EXTRA_MOON_MANSION),
        jieqi = getStringExtra(SkyDaySnapshot.EXTRA_JIEQI),
        yearGanzhi = getStringExtra(SkyDaySnapshot.EXTRA_YEAR_GANZHI),
        monthJian = getStringExtra(SkyDaySnapshot.EXTRA_MONTH_JIAN),
        hourGanzhi = getStringExtra(SkyDaySnapshot.EXTRA_HOUR_GANZHI),
        latitude = if (hasExtra(SkyDaySnapshot.EXTRA_LATITUDE)) {
            getDoubleExtra(SkyDaySnapshot.EXTRA_LATITUDE, Double.NaN).takeIf { it.isFinite() }
        } else null,
        longitude = if (hasExtra(SkyDaySnapshot.EXTRA_LONGITUDE)) {
            getDoubleExtra(SkyDaySnapshot.EXTRA_LONGITUDE, Double.NaN).takeIf { it.isFinite() }
        } else null,
        locationSource = getStringExtra(SkyDaySnapshot.EXTRA_LOCATION_SOURCE),
        locationNote = getStringExtra(SkyDaySnapshot.EXTRA_LOCATION_NOTE),
        fromSky = getBooleanExtra(SkyDaySnapshot.EXTRA_FROM_SKY, false),
    )
}.getOrElse { SkyDaySnapshot() }
