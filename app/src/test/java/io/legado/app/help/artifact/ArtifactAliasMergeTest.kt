package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 名物别名归并与正名择定纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 * 覆盖四态：Merged（异体 / 繁简 / 字符集 / 简称前缀 / 敬称 / 字号 / 频次 / 笔画 / 字典序 / 重复剔除 /
 * 确定性）；Ambiguous（跨组别名冲突不猜）；Degraded（表覆盖不足留痕）；InsufficientData
 * （空表 / 正名空白 / 别名空白 / 超上限）。既有 W118 / W132 / W135 契约只读参考，本测试不改既有文件。
 */
class ArtifactAliasMergeTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 条目构造器：只填被测试字段，出现次数缺省 1。 */
    private fun entry(
        name: String,
        aliases: List<String> = emptyList(),
        occurrences: Int = 1,
    ) = AliasEntry(name, aliases, occurrences)

    private fun merged(r: AliasMergeResult) = r as AliasMergeResult.Merged

    private fun ambiguous(r: AliasMergeResult) = r as AliasMergeResult.Ambiguous

    private fun degraded(r: AliasMergeResult) = r as AliasMergeResult.Degraded

    private fun insufficient(r: AliasMergeResult) = r as AliasMergeResult.InsufficientData

    @Test
    fun `异体字归并同组`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("峯峦"), entry("峰峦")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        val group = merged(result).groups.single()
        assertTrue(group.members.contains("峯峦"))
        assertTrue(group.members.contains("峰峦"))
    }

    @Test
    fun `繁简归并同组`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("書院"), entry("书院")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        assertEquals(1, merged(result).groups.size)
    }

    @Test
    fun `字符集相同归并同组`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("山高"), entry("高山")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        val group = merged(result).groups.single()
        assertTrue(group.members.contains("山高"))
        assertTrue(group.members.contains("高山"))
    }

    @Test
    fun `简称前缀差一归并`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("水浒传"), entry("水浒")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        assertEquals(1, merged(result).groups.size)
    }

    @Test
    fun `前缀长度差二归并`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("史记评林"), entry("史记")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        assertEquals(1, merged(result).groups.size)
    }

    @Test
    fun `前缀长差不归并`() {
        // 前缀差 4 超出 PREFIX_MAX_LENGTH_DIFF=2，不命中前缀简称；两标签各自成组。
        // 取笔画表已收录字，避免落入 Degraded 未决分支，组清单仍在 Merged 内回读。
        val result = ArtifactAliasMerge.merge(listOf(entry("三国演义红楼"), entry("三国")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        assertEquals(2, merged(result).groups.size)
    }

    @Test
    fun `敬称后缀剥除后归并`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("孔夫子"), entry("孔子")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        assertEquals(1, merged(result).groups.size)
    }

    @Test
    fun `字号表命中归并`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("诸葛亮"), entry("孔明")))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        assertEquals(1, merged(result).groups.size)
    }

    @Test
    fun `正名取出现次数最多`() {
        val result = ArtifactAliasMerge.merge(
            listOf(
                entry("苏轼", aliases = listOf("子瞻"), occurrences = 3),
                entry("东坡居士", occurrences = 1),
            ),
        )

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        val group = merged(result).groups.single()
        assertEquals("苏轼", group.canonical)
        assertTrue(group.aliases.contains("子瞻"))
        assertTrue(group.aliases.contains("东坡居士"))
    }

    @Test
    fun `频次并列取笔画少者为正名`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("诸葛亮", aliases = listOf("孔明"))))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        val group = merged(result).groups.single()
        assertEquals("孔明", group.canonical)
        assertTrue(group.aliases.contains("诸葛亮"))
    }

    @Test
    fun `笔画并列取字典序靠前为正名`() {
        // 「山水」「子凤」笔画合计均为 7（山3+水4 / 子3+凤4），频次与笔画双并列，落字典序。
        val expected = minOf("山水", "子凤")
        val result = ArtifactAliasMerge.merge(listOf(entry("山水", aliases = listOf("子凤"))))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        val group = merged(result).groups.single()
        assertEquals(expected, group.canonical)
    }

    @Test
    fun `跨组别名歧义不猜留两组`() {
        val result = ArtifactAliasMerge.merge(
            listOf(
                entry("红楼梦", aliases = listOf("石头记")),
                entry("情僧录", aliases = listOf("石头记")),
            ),
        )

        assertInstanceOf(AliasMergeResult.Ambiguous::class.java, result)
        val ambiguous = ambiguous(result)
        assertEquals(2, ambiguous.groups.size)
        assertEquals(1, ambiguous.conflicts.size)
        val conflict = ambiguous.conflicts.single()
        assertEquals("石头记", conflict.label)
        assertTrue(conflict.groupA != conflict.groupB)
    }

    @Test
    fun `空条目表拒绝`() {
        val result = ArtifactAliasMerge.merge(emptyList())

        assertInstanceOf(AliasMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.isNotBlank())
    }

    @Test
    fun `正名空白拒绝`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("   ")))

        assertInstanceOf(AliasMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("正名空白"))
    }

    @Test
    fun `别名空白拒绝`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("书院", aliases = listOf(" "))))

        assertInstanceOf(AliasMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("别名"))
    }

    @Test
    fun `条目超上限拒绝`() {
        val overLimit = List(ArtifactAliasMerge.MAX_ENTRIES + 1) { index ->
            entry("名$index")
        }

        val result = ArtifactAliasMerge.merge(overLimit)

        assertInstanceOf(AliasMergeResult.InsufficientData::class.java, result)
        assertTrue(insufficient(result).reason.contains("超上限"))
    }

    @Test
    fun `两次归并结果确定一致`() {
        val input = listOf(
            entry("苏轼", aliases = listOf("子瞻"), occurrences = 3),
            entry("东坡居士"),
            entry("書院"),
            entry("书院"),
        )

        val first = ArtifactAliasMerge.merge(input)
        val second = ArtifactAliasMerge.merge(input)

        assertInstanceOf(AliasMergeResult.Merged::class.java, first)
        assertInstanceOf(AliasMergeResult.Merged::class.java, second)
        val firstGroups = merged(first).groups.map { it.canonical to it.aliases }
        val secondGroups = merged(second).groups.map { it.canonical to it.aliases }
        assertEquals(firstGroups, secondGroups)
    }

    @Test
    fun `表覆盖不足落降级留未决标签`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("龘龘"), entry("靐靐")))

        assertInstanceOf(AliasMergeResult.Degraded::class.java, result)
        val degraded = degraded(result)
        assertEquals(2, degraded.groups.size)
        assertTrue(degraded.reason.contains("龘龘"))
        assertTrue(degraded.reason.contains("靐靐"))
    }

    @Test
    fun `组内重复登记标签入剔除清单`() {
        val result = ArtifactAliasMerge.merge(listOf(entry("书院", aliases = listOf("书院"))))

        assertInstanceOf(AliasMergeResult.Merged::class.java, result)
        val merged = merged(result)
        assertEquals(1, merged.dropped.size)
        assertEquals("书院", merged.dropped.single().label)
        assertTrue(merged.groups.single().aliases.isEmpty())
    }
}
