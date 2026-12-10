package io.legado.app.core.port

import io.legado.app.core.port.ProvenanceIssue.CONFIDENCE_OUT_OF_RANGE
import io.legado.app.core.port.ProvenanceIssue.LICENSE_NOT_ALLOWED
import io.legado.app.core.port.ProvenanceIssue.MISSING_FIELD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProvenanceValidator] 出处许可校验单测（纯 JVM，只用 org.junit）。
 * 覆盖：全合规、缺 licenseUrl 判 P-01、GPL-3.0 判 P-02、confidence `maybe` 判 P-03、
 * 许可大小写不敏感、五字段全空白并列五条 P-01。
 */
class ProvenanceTest {

    private fun valid(
        source: String = "《马克思恩格斯全集》",
        license: String = "CC-BY-4.0",
        licenseUrl: String = "https://creativecommons.org/licenses/by/4.0/",
        fetchedAt: String = "2026-12-05",
        confidence: String = "high",
    ) = Provenance(source, license, licenseUrl, fetchedAt, confidence)

    @Test
    fun `全合规凭证 issues 为空`() {
        // 红点：合规凭证被误判出问题，issues 非空断言红。
        val issues = ProvenanceValidator.validate(valid())
        assertEquals(0, issues.size)
    }

    @Test
    fun `缺 licenseUrl 判 P-01 缺字段`() {
        // 红点：链接空白未被识别为缺字段，MISSING_FIELD 断言红。
        val issues = ProvenanceValidator.validate(valid(licenseUrl = "  "))
        assertTrue(issues.contains(MISSING_FIELD))
        assertFalse(issues.contains(LICENSE_NOT_ALLOWED))
    }

    @Test
    fun `许可 GPL-3_0 不在白名单判 P-02`() {
        // 红点：未列入许可被放行，LICENSE_NOT_ALLOWED 断言红。
        val issues = ProvenanceValidator.validate(valid(license = "GPL-3.0"))
        assertTrue(issues.contains(LICENSE_NOT_ALLOWED))
        assertEquals("P-02", LICENSE_NOT_ALLOWED.code)
    }

    @Test
    fun `置信度 maybe 非法判 P-03`() {
        // 红点：非档位取值被放行，CONFIDENCE_OUT_OF_RANGE 断言红。
        val issues = ProvenanceValidator.validate(valid(confidence = "maybe"))
        assertTrue(issues.contains(CONFIDENCE_OUT_OF_RANGE))
        assertEquals("P-03", CONFIDENCE_OUT_OF_RANGE.code)
    }

    @Test
    fun `许可匹配大小写不敏感`() {
        // 红点：白名单比较区分大小写导致 mit 被误判 P-02，断言红。
        val issues = ProvenanceValidator.validate(valid(license = "mit"))
        assertFalse(issues.contains(LICENSE_NOT_ALLOWED))
    }

    @Test
    fun `五字段全空白并列五条 P-01`() {
        // 红点：缺字段被短路只报第一条，issue 数断言红。
        val blank = Provenance(" ", " ", " ", " ", " ")
        val issues = ProvenanceValidator.validate(blank)
        assertEquals(5, issues.size)
        assertTrue(issues.all { it == MISSING_FIELD })
        assertEquals("P-01", MISSING_FIELD.code)
    }
}
