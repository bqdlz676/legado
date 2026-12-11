package io.legado.app.core.robust

import io.legado.app.core.robust.AliasDisambiguation.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 同名消歧转发壳：三态各一条 + 偏好命中 + 空白名。
 * 为什么验「多候选不许自选」：壳一旦自己挑一个，用户就永远看不到"其实有三个人叫这名"，
 * 而这种错在界面上表现为「详情页内容不对」，极难被当成消歧问题查回来。
 */
class AliasDisambiguationTest {

    private val table = mapOf(
        "后土" to listOf("deity-houtu", "she-houtu"),
        "东君" to listOf("chuci-dongjun"),
    )

    @Test
    fun `唯一候选直接定解`() {
        val d = AliasDisambiguation.resolve("东君", table)
        assertTrue(d is Decision.Resolved)
        assertEquals("chuci-dongjun", (d as Decision.Resolved).id)
    }

    @Test
    fun `多候选交回调用方不猜`() {
        val d = AliasDisambiguation.resolve("后土", table)
        assertTrue(d is Decision.NeedPick)
        assertEquals(listOf("deity-houtu", "she-houtu"), (d as Decision.NeedPick).ids)
    }

    @Test
    fun `零候选给未收录而不是空解`() {
        val d = AliasDisambiguation.resolve("不存在的人", table)
        assertEquals(Decision.NotFound("不存在的人"), d)
    }

    @Test
    fun `偏好命中时优先返回偏好项`() {
        val d = AliasDisambiguation.resolve("后土", table, preferredId = "she-houtu")
        assertEquals(Decision.Resolved("后土", "she-houtu"), d)
    }

    @Test
    fun `偏好不在候选里时照常走多候选`() {
        val d = AliasDisambiguation.resolve("后土", table, preferredId = "no-such-id")
        assertTrue(d is Decision.NeedPick)
    }

    @Test
    fun `空白名直接未收录_不去问候选源`() {
        var called = false
        val d = AliasDisambiguation.resolve(
            "   ",
            AliasDisambiguation.CandidateSource { called = true; emptyList() },
        )
        assertTrue(d is Decision.NotFound)
        assertTrue(!called)
    }

    @Test
    fun `候选源重复项保序去重`() {
        val d = AliasDisambiguation.resolve(
            "赤水",
            AliasDisambiguation.CandidateSource { listOf("a", "a", "b", " ", "b") },
        )
        assertEquals(listOf("a", "b"), (d as Decision.NeedPick).ids)
    }
}
