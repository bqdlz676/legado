package io.legado.app.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        assertTrue("齐全资产应准入", verdict is AdmissionVerdict.Admitted)

        val report = DataAssetRegistry.admitDomain(DataDomain.GEO, listOf(probe))
        assertTrue("地理域整域应准入", report.admitted)
    }

    /** 域缺失：域下没有一件在场资产 → DomainMissing，整域不准入。 */
    @Test
    fun `域缺失 无在场探测 落 DomainMissing`() {
        val report = DataAssetRegistry.admitDomain(DataDomain.GEO, emptyList())
        assertFalse("空探测不应准入", report.admitted)
        val verdict = report.verdicts.single()
        assertTrue("应落 DomainMissing", verdict is AdmissionVerdict.DomainMissing)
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
        assertTrue("缺字段应落 FieldMissing", verdict is AdmissionVerdict.FieldMissing)
        val missing = (verdict as AdmissionVerdict.FieldMissing).missing
        assertTrue("应含缺项 source", "source" in missing)
        assertTrue("应含缺项 经度", "经度" in missing)
    }

    /** 版本不符：实际版本低于契约最低版本 → VersionMismatch。 */
    @Test
    fun `版本不符 实际版本低于契约 落 VersionMismatch`() {
        val probe = geoEntityProbe(present = true, fields = geoEntityFields, version = "0.9")
        val verdict = DataAssetRegistry.admit(probe)
        assertTrue("旧版本应落 VersionMismatch", verdict is AdmissionVerdict.VersionMismatch)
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
        assertTrue("未登记域应落 UnknownDomain", verdict is AdmissionVerdict.UnknownDomain)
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
        assertTrue("未登记资产应落 UnknownAsset", verdict is AdmissionVerdict.UnknownAsset)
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
        assertTrue("未在场资产应落 AssetMissing", verdict is AdmissionVerdict.AssetMissing)
    }
}
