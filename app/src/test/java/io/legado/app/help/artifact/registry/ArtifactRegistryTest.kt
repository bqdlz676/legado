package io.legado.app.help.artifact.registry

import io.legado.app.help.artifact.ArtifactRoute
import io.legado.app.help.artifact.ArtifactSchema
import io.legado.app.help.artifact.seed.ArtifactSeedTable
import io.legado.app.help.person.ConfidenceTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D16 十八类注册表纯 JVM 验收（只用 org.junit + kotlin stdlib，不依赖 Android / Compose / 资源）。
 *
 * 对照 F-07 定稿名单（`docs/口径冻结-2026-11-24-15点后.md:20`）与锚点卡 §三判据：
 * 十八类清点逐字、登记字段齐全、实体链 / 既有槽分流、种子每类 3~5 条（deity 46 条扩项单列）、type 归属不串类。
 */
class ArtifactRegistryTest {

    @Test
    fun `十八类登记清点为十八项且显示名逐字一致`() {
        val expected = listOf(
            "人物", "地名", "草木", "鸟兽", "药名", "名剑", "名马", "名寺(古刹)", "名道观",
            "名楼(台阁)", "名琴(乐器)", "名鼎(礼器)", "星宿(天文)", "名酒", "名食",
            "名锦名瓷服饰", "山川风物", "神仙",
        )
        assertEquals(18, ArtifactRegistry.REGISTRATIONS.size)
        assertEquals(expected, ArtifactRegistry.DISPLAY_NAMES)
    }

    @Test
    fun `每条登记表名资产路径来源许可非空且实体链带代表type`() {
        ArtifactRegistry.REGISTRATIONS.forEach { registration ->
            assertTrue(registration.id.isNotBlank())
            assertTrue(registration.displayName.isNotBlank())
            assertTrue(registration.schemaTable.isNotBlank())
            assertTrue(registration.assetPath.isNotBlank())
            assertTrue(registration.source.isNotBlank())
            assertTrue(registration.license.isNotBlank())
            assertTrue(registration.basis.isNotBlank())
            if (registration.route == ArtifactRoute.ENTITY_PROVIDER) {
                assertNotNull(registration.schemaType)
                assertTrue(registration.schemaType!!.isNotBlank())
            }
        }
    }

    @Test
    fun `既有槽两类实体链十六类分流防双轨`() {
        val existing = ArtifactRegistry.existingRegistrations.map { it.id }.toSet()
        val entity = ArtifactRegistry.entityRegistrations.map { it.id }.toSet()
        assertEquals(setOf("person", "place"), existing)
        assertEquals(16, entity.size)
        assertTrue(existing.intersect(entity).isEmpty())
    }

    @Test
    fun `实体链既有类别种子三至五条type合法既有槽不重复种子`() {
        ArtifactRegistry.entityRegistrations.forEach { registration ->
            // deity 为 46 条扩项，走独立断言（见下一条），不套 3~5 条口径。
            if (registration.id == "deity") return@forEach
            val seeds = ArtifactSeedTable.forRegistration(registration.id)
            assertTrue(
                "${registration.id} 种子数应在 3~5 条之间，实际 ${seeds.size}",
                seeds.size in 3..5,
            )
            // 既有表（plant/animal/medicine 等）不在 NEW_TABLES 清单内，isValidType 只对新表生效；
            // 既有表改按「type 归属本登记 schemaTypes」断言，避免把既有表误判为非法 type。
            val newTableNames = ArtifactSchema.NEW_TABLES.map { it.name }
            seeds.forEach { entry ->
                assertTrue(entry.id.isNotBlank())
                assertTrue(entry.name.isNotBlank())
                assertTrue(entry.type.isNotBlank())
                assertTrue(entry.headline.isNotBlank())
                assertTrue(entry.body.isNotBlank())
                assertTrue(entry.detail.isNotBlank())
                assertTrue(entry.source.isNotBlank())
                val typeLegal = if (registration.schemaTable in newTableNames) {
                    ArtifactSchema.isValidType(registration.schemaTable, entry.type)
                } else {
                    entry.type in registration.schemaTypes
                }
                assertTrue(
                    "${registration.id} 条目 type「${entry.type}」不在 ${registration.schemaTable} 合法清单",
                    typeLegal,
                )
            }
        }
        assertEquals(0, ArtifactSeedTable.forRegistration("person").size)
        assertEquals(0, ArtifactSeedTable.forRegistration("place").size)
    }

    @Test
    fun `deity种子四十六条四体系分流五帝五神十名骨架字段兜底合规`() {
        val registration = ArtifactRegistry.byId("deity")
        assertNotNull(registration)
        assertEquals("deity", registration!!.schemaTable)
        assertEquals(listOf("state_cult", "myth", "taoist", "folk"), registration.schemaTypes)

        val seeds = ArtifactSeedTable.forRegistration("deity")
        assertEquals(46, seeds.size)
        val bySystem = seeds.groupBy { it.system }
        assertEquals(27, bySystem["state_cult"]!!.size)
        assertEquals(12, bySystem["myth"]!!.size)
        assertEquals(4, bySystem["taoist"]!!.size)
        assertEquals(3, bySystem["folk"]!!.size)

        // 条目 type 与体系 wire 一致，且落在 deity 表合法 type 清单内。
        seeds.forEach { entry ->
            assertEquals(entry.system, entry.type)
            assertTrue(ArtifactSchema.isValidType("deity", entry.type))
        }

        // 五帝五神 10 名含在 A 组 18–27。
        val tenNames = setOf("大皞", "炎帝", "黄帝", "少皞", "颛顼", "句芒", "祝融", "后土", "蓐收", "玄冥")
        val names = seeds.map { it.name }.toSet()
        assertTrue(tenNames.all { it in names })
        assertEquals(10, tenNames.count { it in names })

        // C/D 7 条：六条按台账定位公版文本（S-05/S-06/S-08/S-09/S-10/S-12）回填史源句，
        // 在线转录版本待核，licenseRegistered 仍为 false；土地（deity-45，S-11 待核）仍留骨架。
        val cd = seeds.filter { it.system == "taoist" || it.system == "folk" }
        assertEquals(7, cd.size)
        val cdById = cd.associateBy { it.id }

        // 七条许可闸均未闭环：公版文本不等于版本复核通过，不得提前置 true。
        cdById.values.forEach { entry ->
            assertFalse("${entry.id} 许可应未闭环", entry.licenseRegistered)
            assertTrue("${entry.id} duty 不得留空串", entry.duty.isNotBlank())
        }

        // 已回填六条：body/detail 非空、锚点为台账 S 编号；锚点逐条可回源。
        val filledAnchors = mapOf(
            "deity-40" to "S-05",
            "deity-41" to "S-05",
            "deity-42" to "S-05",
            "deity-43" to "S-12",
            "deity-44" to "S-06",
            "deity-46" to "S-08；S-09；S-10",
        )
        filledAnchors.forEach { (id, anchor) ->
            val entry = cdById.getValue(id)
            assertTrue("${id} body 应非空", entry.body.isNotBlank())
            assertTrue("${id} detail 应非空", entry.detail.isNotBlank())
            assertEquals("${id} 锚点", anchor, entry.sourceAnchor)
        }
        // 无定型职司句者 duty 写「史源未载」并说明，不留空串；神荼郁垒 duty 据 S-08/S-10 原文填文献职司。
        listOf("deity-40", "deity-41", "deity-42", "deity-43", "deity-44", "deity-45").forEach {
            assertTrue("${it} duty 应标注史源未载", cdById.getValue(it).duty.startsWith("史源未载"))
        }
        assertTrue(cdById.getValue("deity-46").duty.isNotBlank())
        // tier 按可回源程度判：46 三源公版互证 L2；其余单源 / 待核 L3，不为好看升层。
        assertEquals(ConfidenceTier.L2, cdById.getValue("deity-46").tier)
        listOf("deity-40", "deity-41", "deity-42", "deity-43", "deity-44", "deity-45").forEach {
            assertEquals(ConfidenceTier.L3, cdById.getValue(it).tier)
        }

        // 土地（S-11 待核）：史源边界裁决前不进全量数据，body/detail 留空、无锚点；duty 标注史源未载。
        val land = cdById.getValue("deity-45")
        assertEquals("", land.body)
        assertEquals("", land.detail)
        assertNull(land.sourceAnchor)

        val sourced = seeds.filter { it.system == "state_cult" || it.system == "myth" }
        assertEquals(39, sourced.size)
        sourced.forEach { entry ->
            assertTrue(entry.body.isNotBlank())
            assertTrue(entry.detail.isNotBlank())
            assertNotNull(entry.sourceAnchor)
            assertTrue(entry.sourceAnchor!!.isNotBlank())
        }
    }

    @Test
    fun `deity数据块禁词零命中红线扫描`() {
        // 红线：deity 条目正文 / 注记不得出现祈福灵验、香火保佑、占验吉凶等表述；
        // 古礼记述（阅领万鬼、食虎等）带出处保留，不在此列。
        val forbidden = listOf(
            "吉凶", "宜忌", "祈福", "供奉", "灵验", "占验", "现役宗教", "封神",
            "保佑", "显灵", "降祸", "香火", "赐福", "禳祷", "签运",
        )
        val seeds = ArtifactSeedTable.forRegistration("deity")
        seeds.forEach { entry ->
            val text = listOf(
                entry.headline, entry.body, entry.detail, entry.source, entry.originCitation,
                entry.duty, entry.variantNote ?: "", entry.disambiguation ?: "",
                entry.aliases.joinToString(), entry.relations.joinToString(),
            ).joinToString()
            forbidden.forEach { word ->
                assertFalse("${entry.id} 命中禁词「$word」", text.contains(word))
            }
        }
    }

    @Test
    fun `type反查登记唯一且不串到别的类`() {
        assertEquals("horse", ArtifactRegistry.byType("horse")?.id)
        assertEquals("sword", ArtifactRegistry.byType("sword")?.id)
        assertEquals("temple", ArtifactRegistry.byType("temple")?.id)
        assertEquals("landscape", ArtifactRegistry.byType("mountain")?.id)
        // 子类型归入所属类别：星宿子类、山川子类、台阁子类均不串到别的类。
        assertEquals("astronomy", ArtifactRegistry.byType("constellation")?.id)
        assertEquals("astronomy", ArtifactRegistry.byType("calendar_term")?.id)
        assertEquals("landscape", ArtifactRegistry.byType("river")?.id)
        assertEquals("landscape", ArtifactRegistry.byType("lake")?.id)
        assertEquals("tower", ArtifactRegistry.byType("pavilion")?.id)
        // 同表多类：food 下名酒 / 名食各自独立登记，type 不互串。
        assertEquals("wine", ArtifactRegistry.byType("wine")?.id)
        assertEquals("dish", ArtifactRegistry.byType("dish")?.id)
        // deity 四体系 type 与表 wire 同归神仙登记；表 wire 走 byId 兜底命中。
        assertEquals("deity", ArtifactRegistry.byType("deity")?.id)
        assertEquals("deity", ArtifactRegistry.byType("state_cult")?.id)
        assertEquals("deity", ArtifactRegistry.byType("myth")?.id)
        assertEquals("deity", ArtifactRegistry.byType("taoist")?.id)
        assertEquals("deity", ArtifactRegistry.byType("folk")?.id)
        assertTrue(ArtifactRegistry.byType("no_such_type") == null)
    }

    @Test
    fun `山川独立landscape表不混入artifact表`() {
        val landscape = ArtifactRegistry.byId("landscape")
        assertNotNull(landscape)
        assertEquals("landscape", landscape!!.schemaTable)
        ArtifactRegistry.byTable("artifact").forEach {
            assertTrue(it.id != "landscape")
        }
    }

    @Test
    fun `注册表机器id唯一无重复键`() {
        val ids = ArtifactRegistry.REGISTRATIONS.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
    }
}
