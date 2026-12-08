package io.legado.app.core.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DataAssetRegistry] 装载契约单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖门禁五态：域齐全 / 域缺失 / 字段缺列 / 版本不符 / 未知域；另补未登记资产与
 * 域表完备性两条。每条用例标注「改坏哪条规则会让它红」。
 */
class DataAssetRegistryTest {

    /** 齐全探测：地理实体表全字段、版本 1.0。 */
    private fun geoEntityProbe(present: Boolean, fields: List<String>, version: String) = AssetProbe(
        domainRaw = "GEO",
        assetName = "place_entity.txt",
        present = present,
        fieldNames = fields,
        version = version,
    )

    private val geoEntityFields = listOf(
        "实体id", "类型", "正名", "经度", "纬度", "起年", "止年", "朝代", "source",
    )

    /** 域齐全：在场、版本相符、必填字段齐 → Admitted，整域报告准入。 */
    @Test
    fun `域齐全 资产在场字段齐版本相符 准入通过`() {
        val probe = geoEntityProbe(present = true, fields = geoEntityFields, version = "1.0")
        val verdict = DataAssetRegistry.admit(probe)
        assertEquals("齐全资产应准入", true, verdict is AdmissionVerdict.Admitted)

        val report = DataAssetRegistry.admitDomain(DataDomain.GEO, listOf(probe))
        assertEquals("地理域整域应准入", true, report.admitted)
    }

    /** 域缺失：域下没有一件在场资产 → DomainMissing，整域不准入。 */
    @Test
    fun `域缺失 无在场探测 落 DomainMissing`() {
        val report = DataAssetRegistry.admitDomain(DataDomain.GEO, emptyList())
        assertEquals("空探测不应准入", false, report.admitted)
        val verdict = report.verdicts.single()
        assertEquals("应落 DomainMissing", true, verdict is AdmissionVerdict.DomainMissing)
        assertEquals(DataDomain.GEO, (verdict as AdmissionVerdict.DomainMissing).domain)
    }

    /** 字段缺列：必填字段未带回 → FieldMissing，缺名逐条列出。 */
    @Test
    fun `字段缺列 必填字段未带回 落 FieldMissing`() {
        val probe = geoEntityProbe(
            present = true,
            fields = listOf("实体id", "正名", "朝代"),
            version = "1.0",
        )
        val verdict = DataAssetRegistry.admit(probe)
        assertEquals("缺字段应落 FieldMissing", true, verdict is AdmissionVerdict.FieldMissing)
        val missing = (verdict as AdmissionVerdict.FieldMissing).missing
        assertTrue("应含缺项 source", "source" in missing)
        assertTrue("应含缺项 经度", "经度" in missing)
    }

    /** 版本不符：实际版本低于契约最低版本 → VersionMismatch。 */
    @Test
    fun `版本不符 实际版本低于契约 落 VersionMismatch`() {
        val probe = geoEntityProbe(present = true, fields = geoEntityFields, version = "0.9")
        val verdict = DataAssetRegistry.admit(probe)
        assertEquals("旧版本应落 VersionMismatch", true, verdict is AdmissionVerdict.VersionMismatch)
        val mismatch = verdict as AdmissionVerdict.VersionMismatch
        assertEquals("1.0", mismatch.required)
        assertEquals("0.9", mismatch.actual)
    }

    /** 未知域：探测域名不在域表内 → UnknownDomain，不落到未知资产分支。 */
    @Test
    fun `未知域 域名不在域表 落 UnknownDomain`() {
        val probe = AssetProbe(
            domainRaw = "火星水文",
            assetName = "place.txt",
            present = true,
            fieldNames = geoEntityFields,
            version = "1.0",
        )
        val verdict = DataAssetRegistry.admit(probe)
        assertEquals("未登记域应落 UnknownDomain", true, verdict is AdmissionVerdict.UnknownDomain)
        assertEquals("火星水文", (verdict as AdmissionVerdict.UnknownDomain).domainRaw)
    }

    /** 未登记资产：域合法但资产名无契约 → UnknownAsset。 */
    @Test
    fun `未登记资产 资产名无契约 落 UnknownAsset`() {
        val probe = AssetProbe(
            domainRaw = "GEO",
            assetName = "place_does_not_exist.txt",
            present = true,
            fieldNames = emptyList(),
            version = "1.0",
        )
        val verdict = DataAssetRegistry.admit(probe)
        assertEquals("未登记资产应落 UnknownAsset", true, verdict is AdmissionVerdict.UnknownAsset)
    }

    /** 域表完备性：规格点名八域 + 纪年 / 基础设施均有契约声明。 */
    @Test
    fun `契约覆盖全部登记域 无空域`() {
        for (domain in DataDomain.entries) {
            val hasContract = DataAssetRegistry.contracts.any { it.domain == domain }
            assertTrue("域 ${domain.wire} 应有至少一条契约", hasContract)
        }
    }

    /** 资产缺失：契约登记但未随包注入 → AssetMissing，不冒充在场。 */
    @Test
    fun `资产未随包注入 落 AssetMissing`() {
        val probe = geoEntityProbe(present = false, fields = emptyList(), version = "1.0")
        val verdict = DataAssetRegistry.admit(probe)
        assertEquals("未在场资产应落 AssetMissing", true, verdict is AdmissionVerdict.AssetMissing)
    }

    /** 测试后复位供给：避免单测间 fake 文本串扰（注册表为进程内单例）。 */
    @After
    fun resetSource() {
        DataAssetRegistry.attachSource(object : AssetSource {
            override fun load(domain: DataDomain, assetName: String): String? = null
        })
    }

    /** 工厂入口：契约登记资产开出句柄，文本随供给带出，契约 minRows 一并回源。 */
    @Test
    fun `open 契约登记资产 句柄带出文本与契约`() {
        DataAssetRegistry.attachSource(object : AssetSource {
            override fun load(domain: DataDomain, assetName: String): String? =
                if (assetName == "calendar/ganzhi_days.tsv") "date\tganzhi_day\n1900-01-01\t甲戌\n" else null
        })
        val reader = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/ganzhi_days.tsv")
        assertNotNull("登记资产应开出句柄", reader)
        assertEquals("甲戌", reader?.text?.split("\t")?.last()?.trim())
        assertEquals("干支日契约行下限应回源 73414", 73414, reader!!.contract.minRows)
        assertEquals(AssetFormat.TSV, reader.contract.format)
    }

    /** 工厂入口：未登记资产返回 null，不抛异常穿透。 */
    @Test
    fun `open 未登记资产 返回null`() {
        val reader = DataAssetRegistry.open(DataDomain.CALENDAR, "calendar/does_not_exist.tsv")
        assertNull("未登记资产不应开句柄", reader)
    }

    /** 工厂入口：供给未注入时句柄仍可开出，文本落 null 交解析器走降级态。 */
    @Test
    fun `open 供给未注入 句柄在文本null`() {
        val reader = DataAssetRegistry.open(DataDomain.MEASURE, "entity/measure.tsv")
        assertNotNull("契约登记即开句柄", reader)
        assertNull("无供给文本应为 null", reader?.text)
    }

    /** 新五域契约齐备：历法 / 度量衡 / 货币 / 星官 / 古地名坐标均有登记条目。 */
    @Test
    fun `新五域 契约齐备且必填列对齐真实表头`() {
        val newDomains = listOf(
            DataDomain.CALENDAR,
            DataDomain.MEASURE,
            DataDomain.CURRENCY,
            DataDomain.ASTERISM,
            DataDomain.ANCIENT_COORD,
        )
        for (domain in newDomains) {
            assertTrue("域 ${domain.wire} 应有契约条目", DataAssetRegistry.contracts.any { it.domain == domain })
        }
        val measure = DataAssetRegistry.contractOf(DataDomain.MEASURE, "entity/measure.tsv")
        assertTrue("度量衡必填列应含基准值与基准单位",
            listOf("value_in_base", "base_unit").all { it in measure!!.requiredFields })
        val ancient = DataAssetRegistry.contractOf(DataDomain.ANCIENT_COORD, "map/ancient/ancient_coords.tsv")
        assertTrue("古地名坐标必填列应含经度纬度",
            listOf("lon", "lat").all { it in ancient!!.requiredFields })
    }

    /** 准入闸对新域生效：历法探测字段齐 → Admitted。 */
    @Test
    fun `准入闸 历法域字段齐 准入通过`() {
        val probe = AssetProbe(
            domainRaw = "CALENDAR",
            assetName = "calendar/shushu_tables.tsv",
            present = true,
            fieldNames = listOf("kind", "key", "value", "note"),
            version = "1.0",
        )
        assertEquals("术数表字段齐应准入", true, DataAssetRegistry.admit(probe) is AdmissionVerdict.Admitted)
    }

    /** 准入闸对异象域生效：史源表必填列齐 → Admitted，整域准入。 */
    @Test
    fun `准入闸 异象域史源表列齐 准入通过`() {
        val probe = AssetProbe(
            domainRaw = "ANOMALY",
            assetName = "anomaly/sources.tsv",
            present = true,
            fieldNames = listOf(
                "anomalyId", "bookName", "sectionName", "lineNo", "quote", "sourceResolved",
            ),
            version = "1.0",
        )
        assertEquals("异象史源表列齐应准入", true, DataAssetRegistry.admit(probe) is AdmissionVerdict.Admitted)
        val report = DataAssetRegistry.admitDomain(DataDomain.ANOMALY, listOf(probe))
        assertEquals("异象域整域应准入", true, report.admitted)
    }
}
