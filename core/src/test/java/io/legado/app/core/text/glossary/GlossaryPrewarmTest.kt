package io.legado.app.core.text.glossary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlossaryPrewarm] 单测：单类台账读失败只记 reason，不向上抛，其余类别照常预热。
 */
class GlossaryPrewarmTest {

    /** 典故源正常；人物三类台账读取时统一抛错，模拟人物层不可用。 */
    private fun failingPersonReader(): LineReader = { relPath ->
        if (relPath.startsWith("people/") || relPath == "person_alias.txt" || relPath.startsWith("astro/")) {
            throw IllegalStateException("boom: $relPath")
        }
        emptySequence()
    }

    @Test
    fun `prewarm failure records reason without throwing`() {
        val result = GlossaryPrewarm.prewarm(failingPersonReader())

        assertTrue(result.prepared.contains(GlossaryKind.ALLUSION))
        assertTrue(!result.prepared.contains(GlossaryKind.PERSON))
        assertEquals(1, result.failures.size)
        val failure = result.failures.first()
        assertEquals(GlossaryKind.PERSON, failure.kind)
        assertTrue(failure.reason.contains("boom"))
        assertTrue(failure.reason.contains("IllegalStateException"))
    }

    @Test
    fun `prewarm happy path prepares all whitelist kinds`() {
        val result = GlossaryPrewarm.prewarm({ _ -> emptySequence<String>() })

        assertEquals(2, result.prepared.size)
        assertTrue(result.failures.isEmpty())
    }
}
