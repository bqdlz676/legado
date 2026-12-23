package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 章节氛围主题解析纯逻辑单测（切片-09 §3.2）。
 *
 * 验收锚点：无主题数据（标题为空 / 未收录）时解析为 null，氛围层静默不显示；
 * 已收录战役章节关键词解析到对应主题档。
 */
class ChapterAtmosphereResolverTest {

    @Test
    fun `战役章节标题解析到 BATTLE 氛围主题`() {
        assertEquals(
            ChapterAtmosphereTheme.BATTLE,
            ChapterAtmosphereResolver.resolve("城濮之战"),
        )
    }

    @Test
    fun `空标题与空白标题解析为 null 氛围`() {
        assertNull(ChapterAtmosphereResolver.resolve(null))
        assertNull(ChapterAtmosphereResolver.resolve(""))
        assertNull(ChapterAtmosphereResolver.resolve("   "))
    }

    @Test
    fun `未收录章节解析为 null 氛围`() {
        assertNull(ChapterAtmosphereResolver.resolve("论语·学而"))
        assertNull(ChapterAtmosphereResolver.resolve("桃花源记"))
    }
}
