package io.legado.app.core.meta

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [validate] 出处与许可标注单测（纯 JVM，只用 org.junit）。
 *
 * 锁定口径：全合规返空表；缺 licenseUrl 记 P-01；GPL-3.0 记 P-02；confidence `maybe`
 * 记 P-03；许可大小写不敏感；同时多问题时返回顺序固定 P-01 → P-02 → P-03；白名单可
 * 由调用方覆盖。
 */
class ProvenanceTest {

    /** 一条全合规凭证：各字段均为非空合法值。 */
    private fun valid() = Provenance(
        source = "史记·绛侯周勃世家",
        license = "CC-BY-4.0",
        licenseUrl = "https://creativecommons.org/licenses/by/4.0/",
        fetchedAt = "2026-12-05",
        confidence = "high",
    )

    @Test
    fun `全合规凭证返回空问题清单`() {
        val issues = validate(valid())
        assertTrue("合规凭证不应有问题码，实得 $issues", issues.isEmpty())
    }

    @Test
    fun `缺 licenseUrl 记 P-01`() {
        val p = valid().copy(licenseUrl = "")
        val issues = validate(p)
        assertEquals(listOf(ProvenanceIssue.MISSING_FIELD), issues)
        assertEquals("P-01", issues.first().code)
    }

    @Test
    fun `许可 GPL-3_0 不在白名单 记 P-02`() {
        val p = valid().copy(license = "GPL-3.0")
        val issues = validate(p)
        assertEquals(listOf(ProvenanceIssue.LICENSE_NOT_ALLOWED), issues)
        assertEquals("P-02", issues.first().code)
    }

    @Test
    fun `置信度 maybe 档位非法 记 P-03`() {
        val p = valid().copy(confidence = "maybe")
        val issues = validate(p)
        assertEquals(listOf(ProvenanceIssue.CONFIDENCE_OUT_OF_RANGE), issues)
        assertEquals("P-03", issues.first().code)
    }

    @Test
    fun `许可匹配大小写不敏感 小写 cc-by-4_0 放行`() {
        val p = valid().copy(license = "cc-by-4.0")
        val issues = validate(p)
        assertTrue("小写许可不应判 P-02，实得 $issues", issues.isEmpty())
    }

    @Test
    fun `多问题并存返回顺序固定 P-01 到 P-03`() {
        val p = valid().copy(
            licenseUrl = "",
            license = "GPL-3.0",
            confidence = "maybe",
        )
        val issues = validate(p)

        assertEquals(3, issues.size)
        assertEquals(ProvenanceIssue.MISSING_FIELD, issues[0])
        assertEquals(ProvenanceIssue.LICENSE_NOT_ALLOWED, issues[1])
        assertEquals(ProvenanceIssue.CONFIDENCE_OUT_OF_RANGE, issues[2])
        assertEquals(listOf("P-01", "P-02", "P-03"), issues.map { it.code })
    }

    @Test
    fun `置信度大写 HIGH 大小写不敏感放行`() {
        val p = valid().copy(confidence = "HIGH")
        val issues = validate(p)
        assertTrue("大写置信度不应判 P-03，实得 $issues", issues.isEmpty())
    }

    @Test
    fun `调用方可覆盖白名单 自定义许可放行`() {
        val p = valid().copy(license = "GPL-3.0")
        val issues = validate(p, allowed = setOf("GPL-3.0", "MIT"))
        assertTrue("自定义白名单含 GPL-3.0 不应判 P-02，实得 $issues", issues.isEmpty())
    }
}
