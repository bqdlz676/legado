package io.legado.app.core.people.dossier

import io.legado.app.core.people.dossier.profile.DossierProfile
import io.legado.app.core.people.dossier.profile.ProfileProcessor
import io.legado.app.core.people.dossier.profile.ProfileRawRecord
import io.legado.app.core.people.dossier.profile.ProfileRule
import io.legado.app.core.people.dossier.profile.ProfileVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProfileProcessor] 档案校验与归一纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：全字段 Valid；生卒不详兜底标签；主键空白拒绝；生卒互斥／年份越界拒绝；
 * 字号拆分去重保序；朝代缺失填不详；来源清洗；公元前纪年负值；时间戳透传；
 * 软缺项登记；同输入两次归一一致。
 */
class ProfileTest {

    /** 夹具快捷构造原始记录；缺省字段合法，各用例只覆盖本条关心的维度。 */
    private fun record(
        id: String = "p-1",
        name: String = "张衡",
        courtesy: String = "平子",
        dynasty: String = "东汉",
        birth: String = "78",
        death: String = "139",
        sources: List<String> = listOf("source-a"),
    ) = ProfileRawRecord(id, name, courtesy, dynasty, birth, death, sources)

    /** 从 Valid／Incomplete 取档案；Invalid 直接断失败。 */
    private fun profileOf(verdict: ProfileVerdict): DossierProfile = when (verdict) {
        is ProfileVerdict.Valid -> verdict.profile
        is ProfileVerdict.Incomplete -> verdict.profile
        is ProfileVerdict.Invalid -> throw AssertionError("期望可归一，实际 Invalid：${verdict.reason}")
    }

    @Test
    fun `全字段齐全落 Valid 且归一保留原值`() {
        val verdict = ProfileProcessor.normalize(record(), nowMs = 123456L)
        assertTrue(verdict is ProfileVerdict.Valid)
        val profile = profileOf(verdict)
        assertEquals("张衡", profile.name)
        assertEquals(listOf("平子"), profile.courtesyNames)
        assertEquals("东汉", profile.dynasty)
        assertEquals(78, profile.birthYear)
        assertEquals(139, profile.deathYear)
        assertEquals("78年", profile.birthLabel)
        assertEquals("139年", profile.deathLabel)
        assertEquals(listOf("source-a"), profile.sourceRefs)
        assertEquals(123456L, profile.recordedAt)
        assertTrue(profile.missingFields.isEmpty())
    }

    @Test
    fun `生卒年不详兜底标签不崩且进缺项`() {
        val verdict = ProfileProcessor.normalize(
            record(birth = "不详", death = "？"), nowMs = 0L,
        )
        assertTrue(verdict is ProfileVerdict.Incomplete)
        val profile = profileOf(verdict)
        assertNull(profile.birthYear)
        assertNull(profile.deathYear)
        assertEquals(ProfileRule.UNKNOWN_LABEL, profile.birthLabel)
        assertEquals(ProfileRule.UNKNOWN_LABEL, profile.deathLabel)
        assertTrue(profile.missingFields.contains(ProfileRule.FIELD_BIRTH))
        assertTrue(profile.missingFields.contains(ProfileRule.FIELD_DEATH))
    }

    @Test
    fun `姓名空白落 Invalid 不兜底成不详`() {
        val verdict = ProfileProcessor.normalize(record(name = "   "), nowMs = 0L)
        assertTrue(verdict is ProfileVerdict.Invalid)
        assertTrue((verdict as ProfileVerdict.Invalid).reason.contains("姓名"))
    }

    @Test
    fun `档案标识空白落 Invalid`() {
        val verdict = ProfileProcessor.normalize(record(id = ""), nowMs = 0L)
        assertTrue(verdict is ProfileVerdict.Invalid)
        assertTrue((verdict as ProfileVerdict.Invalid).reason.contains("标识"))
    }

    @Test
    fun `生年晚于卒年落 Invalid`() {
        val verdict = ProfileProcessor.normalize(record(birth = "200", death = "100"), nowMs = 0L)
        assertTrue(verdict is ProfileVerdict.Invalid)
        assertTrue((verdict as ProfileVerdict.Invalid).reason.contains("互斥"))
    }

    @Test
    fun `年份越界落 Invalid`() {
        val verdict = ProfileProcessor.normalize(record(birth = "9999"), nowMs = 0L)
        assertTrue(verdict is ProfileVerdict.Invalid)
        assertTrue((verdict as ProfileVerdict.Invalid).reason.contains("越界"))
    }

    @Test
    fun `字号混用分隔符拆分去重保序`() {
        val profile = profileOf(
            ProfileProcessor.normalize(record(courtesy = "平子、平子 / 衡翁"), nowMs = 0L),
        )
        assertEquals(listOf("平子", "衡翁"), profile.courtesyNames)
    }

    @Test
    fun `朝代缺失填不详并进缺项清单`() {
        val verdict = ProfileProcessor.normalize(record(dynasty = ""), nowMs = 0L)
        assertTrue(verdict is ProfileVerdict.Incomplete)
        val profile = profileOf(verdict)
        assertEquals(ProfileRule.UNKNOWN_LABEL, profile.dynasty)
        assertTrue(profile.missingFields.contains(ProfileRule.FIELD_DYNASTY))
    }

    @Test
    fun `来源空白项剔除并保序去重`() {
        val profile = profileOf(
            ProfileProcessor.normalize(
                record(sources = listOf("b", "", "a", "b")), nowMs = 0L,
            ),
        )
        assertEquals(listOf("b", "a"), profile.sourceRefs)
    }

    @Test
    fun `公元前纪年解析为负值`() {
        val profile = profileOf(
            ProfileProcessor.normalize(record(birth = "公元前 202", death = "前 121"), nowMs = 0L),
        )
        assertEquals(-202, profile.birthYear)
        assertEquals(-121, profile.deathYear)
    }

    @Test
    fun `登记时间戳由入参透传不读系统钟`() {
        val profile = profileOf(ProfileProcessor.normalize(record(), nowMs = 987654321L))
        assertEquals(987654321L, profile.recordedAt)
    }

    @Test
    fun `缺字号进缺项清单且字号表为空`() {
        val verdict = ProfileProcessor.normalize(record(courtesy = ""), nowMs = 0L)
        assertTrue(verdict is ProfileVerdict.Incomplete)
        val profile = profileOf(verdict)
        assertTrue(profile.courtesyNames.isEmpty())
        assertTrue(profile.missingFields.contains(ProfileRule.FIELD_COURTESY))
    }

    @Test
    fun `仅卒年缺失生年保留`() {
        val profile = profileOf(
            ProfileProcessor.normalize(record(death = "不详"), nowMs = 0L),
        )
        assertEquals(78, profile.birthYear)
        assertNull(profile.deathYear)
        assertTrue(profile.missingFields.contains(ProfileRule.FIELD_DEATH))
    }

    @Test
    fun `同输入两次归一结论逐字段一致`() {
        val raw = record(courtesy = "平子、衡翁", sources = listOf("x", "y"))
        val first = profileOf(ProfileProcessor.normalize(raw, nowMs = 1L))
        val second = profileOf(ProfileProcessor.normalize(raw, nowMs = 1L))
        assertEquals(first.name, second.name)
        assertEquals(first.courtesyNames, second.courtesyNames)
        assertEquals(first.birthYear, second.birthYear)
        assertEquals(first.sourceRefs, second.sourceRefs)
        assertEquals(first.missingFields, second.missingFields)
    }
}
