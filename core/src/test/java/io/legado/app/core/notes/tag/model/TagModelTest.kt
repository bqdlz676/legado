package io.legado.app.core.notes.tag.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标签归并层单测：归并键去空白 / 全半角 / 大小写、首见展示名、集合三运算、
 * 别名两跳与环兜底、解析去重剔空与超长截断留痕。纯 JVM 夹具，只用 org.junit。
 */
class TagModelTest {

    /** ① 归并键剔除内部与首尾空白：「楚 辞」与「楚辞」同键。 */
    @Test
    fun `merge key strips all whitespace`() {
        assertEquals("楚辞", NoteTag.of(" 楚 辞 ").mergeKey)
        assertEquals(NoteTag.of("楚辞").mergeKey, NoteTag.of("楚 辞").mergeKey)
    }

    /** ② 全角字母 / 数字归一为半角后再比。 */
    @Test
    fun `merge key normalizes fullwidth to halfwidth`() {
        assertEquals("chu", NoteTag.of("Ｃｈｕ").mergeKey)
        assertEquals(NoteTag.of("chu").mergeKey, NoteTag.of("Ｃｈｕ").mergeKey)
    }

    /** ③ 归并键不分大小写。 */
    @Test
    fun `merge key ignores case`() {
        assertEquals(NoteTag.of("Chu").mergeKey, NoteTag.of("chu").mergeKey)
        assertTrue(NoteTag.of("ABC").sameAs(NoteTag.of("abc")))
    }

    /** ④ 集合去重保留首见写法：后到的同键不覆盖先入的展示名。 */
    @Test
    fun `set keeps first seen display name`() {
        val set = TagSet.Empty.plus(NoteTag.of("楚辞")).plus(NoteTag.of("楚 辞"))
        assertEquals(1, set.size)
        assertEquals("楚辞", set.tags[0].displayName)
    }

    /** ⑤ 并集：两边标签合并，同键只留一件，次序先本后彼。 */
    @Test
    fun `union merges distinct tags`() {
        val union = TagSet.of("楚辞", "诗经").union(TagSet.of("诗经", "尚书"))
        assertEquals(3, union.size)
        assertTrue(union.containsKey(NoteTag.normalize("尚书")))
    }

    /** ⑥ 交集：只留两边都收录的标签。 */
    @Test
    fun `intersect keeps shared tags`() {
        val inter = TagSet.of("楚辞", "诗经").intersect(TagSet.of("诗经", "尚书"))
        assertEquals(1, inter.size)
        assertEquals("诗经", inter.tags[0].displayName)
    }

    /** ⑦ 差集：本集合有、对方没有的标签。 */
    @Test
    fun `diff keeps tags missing in other`() {
        val diff = TagSet.of("楚辞", "诗经").diff(TagSet.of("诗经", "尚书"))
        assertEquals(1, diff.size)
        assertEquals("楚辞", diff.tags[0].displayName)
    }

    /** ⑧ 空集合兜底：空输入得空集，不返回 null。 */
    @Test
    fun `empty set never returns null`() {
        val empty = TagSet.of(emptyList())
        assertTrue(empty.isEmpty())
        assertFalse(empty.contains(NoteTag.of("楚辞")))
    }

    /** ⑨ 别名链两跳：甲 → 乙 → 丙，落定到丙。 */
    @Test
    fun `alias resolves two hops`() {
        val alias = TagAlias.of(mapOf("楚" to "楚辞", "楚辞" to "古典"))
        assertEquals("古典", alias.resolve("楚"))
        // 别名键自身也再跳一跳：楚辞 → 古典；无第三跳映射时落第一跳古典。
        assertEquals("古典", alias.resolve("楚辞"))
    }

    /** ⑩ 别名成环：甲 → 乙 → 甲，兜底返回入参原名，不解成空。 */
    @Test
    fun `alias cycle falls back to original`() {
        val loop = TagAlias.of(mapOf("甲" to "乙", "乙" to "甲"))
        assertEquals("甲", loop.resolve("甲"))
    }

    /** ⑪ 别名无映射：原样返回，不造正式名。 */
    @Test
    fun `alias missing mapping returns original`() {
        assertEquals("孤例", TagAlias.Empty.resolve("孤例"))
    }

    /** ⑫ 解析去重：同键标签只留首见；多种分隔符都能切开。 */
    @Test
    fun `parse dedupes across separators`() {
        val result = TagParse.parse("楚辞, 诗经，楚辞、 尚书；诗经")
        assertEquals(3, result.tags.size)
        assertTrue(result.truncated.isEmpty())
    }

    /** ⑬ 解析剔空：纯分隔符与空白不产出空标签。 */
    @Test
    fun `parse drops blank tokens`() {
        val result = TagParse.parse(" , 、 　 ; ")
        assertTrue(result.tags.isEmpty())
    }

    /** ⑭ 超长单标签截断并留痕：截断后入集，原始词进 truncated 回看。 */
    @Test
    fun `parse truncates overlong tag with trace`() {
        val result = TagParse.parse("abcdef", maxLength = 3)
        assertEquals(1, result.truncated.size)
        assertEquals("abcdef", result.truncated[0])
        assertEquals("abc", result.tags[0].displayName)
        assertEquals(1, result.tags.size)
    }
}
