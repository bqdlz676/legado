package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.abs

/**
 * N-020 国学宇宙观层 · 二十四节气锚表与定气黄经单测（切片-27 冲突 5 / T2）。
 *
 * 口径：定气，太阳视黄经每 15° 一气，立春 315° 起；二分二至锚角 0/90/180/270。
 * 2026 交节时刻以年历为准，单测只断言节气区间与黄经锚角对应，不断言钟点；
 * 交节日期允许 ±1 天（简化星历残差约 0.01°，约 15 分钟量级）。
 * 纯 JVM：只用 java.time + org.junit，不碰 Android / Compose。
 */
class JieqiTest {

    private companion object {
        const val ZONE: Int = 8
        const val LON_TOLERANCE_DEG: Double = 0.02

        /** 出处行号锚点口径：`礼记.txt:行号`，非空且带行号。 */
        val SOURCE_REF_REGEX: Regex = Regex(""".+:\d+""")
    }

    /** 二分二至锚角 / 月建 / 初候（JIEQI_TABLE 逐字字段）。 */
    private val solarTerms = listOf(
        Anchor("春分", 0.0, "卯", "玄鸟至"),
        Anchor("夏至", 90.0, "午", "鹿角解"),
        Anchor("秋分", 180.0, "酉", "雷始收声"),
        Anchor("冬至", 270.0, "子", "蚯蚓结"),
    )

    private data class Anchor(
        val name: String,
        val longitude: Double,
        val monthBranch: String,
        val houFirst: String,
    )

    @Test
    fun `二十四节气表齐全 黄经等差 15 度 字段非空`() {
        val table = Jieqi.JIEQI_TABLE
        assertEquals("节气总数应为 24", 24, table.size)

        table.forEachIndexed { index, jieqi ->
            assertEquals("${jieqi.name} 锚角", index * 15.0, jieqi.solarLongitudeDeg, 1e-9)
            assertTrue("${jieqi.name} 节气名非空", jieqi.name.isNotBlank())
            assertTrue("${jieqi.name} 月建非空", jieqi.monthBranch.isNotBlank())
            assertTrue("${jieqi.name} 消息卦非空", jieqi.messageGua.isNotBlank())
            assertTrue("${jieqi.name} 律名非空", jieqi.lüName.isNotBlank())
            assertTrue("${jieqi.name} 初候非空", jieqi.houFirst.isNotBlank())
        }
    }

    @Test
    fun `二分二至锚角 月建 初候逐字对应`() {
        for (anchor in solarTerms) {
            val jieqi = Jieqi.JIEQI_TABLE.first { it.name == anchor.name }
            assertEquals(anchor.longitude, jieqi.solarLongitudeDeg, 1e-9)
            assertEquals(anchor.monthBranch, jieqi.monthBranch)
            assertEquals(anchor.houFirst, jieqi.houFirst)
        }
    }

    @Test
    fun `2026 四节气交节落在锚定日前后一日内 黄经回到锚角`() {
        // 参考时刻取锚定日 12:00 北京；求根只回最近一次穿越，日期断言行号不断言钟点。
        val cases = listOf(
            Triple("春分", 0.0, LocalDate.of(2026, 3, 20)),
            Triple("夏至", 90.0, LocalDate.of(2026, 6, 21)),
            Triple("秋分", 180.0, LocalDate.of(2026, 9, 23)),
            Triple("冬至", 270.0, LocalDate.of(2026, 12, 21)),
        )
        for ((name, target, anchorDate) in cases) {
            val near = anchorDate.atTime(12, 0)
                .atZone(ZoneOffset.ofHours(ZONE))
                .toInstant()
                .toEpochMilli()
            val crossing = Jieqi.utcMillisOfLongitude(target, near)
            val crossingDate = Instant.ofEpochMilli(crossing)
                .atZone(ZoneOffset.ofHours(ZONE))
                .toLocalDate()

            val dayDistance = abs(crossingDate.dayOfMonth - anchorDate.dayOfMonth)
            assertTrue(
                "$name 交节 $crossingDate 应落在 ${anchorDate} 前后一日内",
                crossingDate.monthValue == anchorDate.monthValue && dayDistance <= 1,
            )

            val crossedLon = Jieqi.solarLongitudeDeg(crossing)
            val circularDiff = abs(((crossedLon - target) % 360.0 + 360.0) % 360.0)
            assertTrue(
                "$name 交节黄经应回到 $target°，实为 $crossedLon",
                circularDiff <= LON_TOLERANCE_DEG || circularDiff >= 360.0 - LON_TOLERANCE_DEG,
            )
        }
    }

    @Test
    fun `初候 24 条齐全 出处行号非空且可回源`() {
        assertEquals("初候总数应为 24", 24, Jieqi.HOU_TABLE.size)
        Jieqi.HOU_TABLE.forEach { hou ->
            assertTrue("初候名非空", hou.name.isNotBlank())
            assertTrue("所属节气非空", hou.jieqiName.isNotBlank())
            assertTrue("${hou.name} 出处行号非空", hou.sourceRef.isNotBlank())
            assertTrue("${hou.name} 出处应为 库内文件:行号", SOURCE_REF_REGEX.matches(hou.sourceRef))
        }

        val lichunHou = Jieqi.houOf("立春")
        assertEquals("东风解冻", lichunHou?.name)
        assertEquals("立春", lichunHou?.jieqiName)
    }
}
