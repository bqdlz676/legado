package io.legado.app.core.settings

import io.legado.app.core.settings.SettingDependencyResolver.ChangeRequest
import io.legado.app.core.settings.SettingDependencyResolver.EntryState
import io.legado.app.core.settings.SettingDependencyResolver.ResolverVerdict
import io.legado.app.core.settings.SettingDependencyResolver.SettingDef
import io.legado.app.core.settings.SettingDependencyResolver.SettingSnapshot
import io.legado.app.core.settings.SettingDependencyResolver.SettingValue
import io.legado.app.core.settings.SettingDependencyResolver.TraceKind
import io.legado.app.core.settings.SettingDependencyResolver.ValueKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SettingDependencyResolver] 设置项依赖联动单测（纯 JVM，只用 org.junit）。
 *
 * 锁定口径：互斥组后改者胜并关同组其余项留痕；requires 不满足禁用回落默认，满足解禁
 * 不改值；成环先于求值并回环路径；未知项 / 重复定义 / 默认值类型不符 / 悬空依赖 /
 * 无变化各有封闭分支；链式依赖两层逐级传导；同输入两次裁决一致。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class SettingDependencyResolverTest {

    /** 夹具：布尔声明。 */
    private fun boolDef(
        id: String,
        default: Boolean,
        mutexGroup: String? = null,
        requires: List<String> = emptyList(),
    ): SettingDef = SettingDef(
        id = id,
        kind = ValueKind.BOOL,
        defaultValue = SettingValue.Bool(default),
        mutexGroup = mutexGroup,
        requires = requires,
    )

    /** 夹具：文本声明。 */
    private fun textDef(id: String, default: String, mutexGroup: String? = null): SettingDef =
        SettingDef(
            id = id,
            kind = ValueKind.TEXT,
            defaultValue = SettingValue.Text(default),
            mutexGroup = mutexGroup,
        )

    /** 夹具：整数声明。 */
    private fun intDef(id: String, default: Int): SettingDef =
        SettingDef(id = id, kind = ValueKind.INT, defaultValue = SettingValue.IntNum(default))

    /** 夹具：由值表构造快照；缺省项 enabled 按入参表对齐。 */
    private fun snapshot(vararg states: EntryState): SettingSnapshot =
        SettingSnapshot(states.associateBy { it.id })

    /** 夹具：单项状态。 */
    private fun entry(id: String, value: SettingValue, enabled: Boolean): EntryState =
        EntryState(id, value, enabled)

    @Test
    fun `mutex later changer wins and closes other open member with trace`() {
        // 红点：互斥收束不关旧开项，或不留 MUTEX_CLOSED 痕迹，下面断言会红。
        val defs = listOf(
            boolDef("x", default = false, mutexGroup = "g"),
            boolDef("y", default = false, mutexGroup = "g"),
        )
        val current = snapshot(
            entry("x", SettingValue.Bool(true), enabled = true),
            entry("y", SettingValue.Bool(false), enabled = true),
        )

        val verdict = SettingDependencyResolver.resolve(defs, current, ChangeRequest("y", SettingValue.Bool(true)))

        assertTrue(verdict is ResolverVerdict.Applied)
        val next = (verdict as ResolverVerdict.Applied).snapshot
        assertEquals("后改者 y 保持开", true, (next.entries["y"]!!.value as SettingValue.Bool).on)
        assertEquals("同组 x 被关掉", false, (next.entries["x"]!!.value as SettingValue.Bool).on)
        assertTrue(
            verdict.traces.any { it.kind == TraceKind.MUTEX_CLOSED && it.itemId == "x" },
        )
    }

    @Test
    fun `requires unsatisfied disables item and resets to default`() {
        // 红点：依赖未满足仍保留子项非默认值，或不禁用，下面值与 enabled 断言会红。
        val defs = listOf(
            boolDef("parent", default = false),
            boolDef("child", default = false, requires = listOf("parent")),
        )
        val current = snapshot(
            entry("parent", SettingValue.Bool(true), enabled = true),
            entry("child", SettingValue.Bool(true), enabled = true),
        )

        val verdict = SettingDependencyResolver.resolve(defs, current, ChangeRequest("parent", SettingValue.Bool(false)))

        assertTrue(verdict is ResolverVerdict.Applied)
        val child = (verdict as ResolverVerdict.Applied).snapshot.entries["child"]!!
        assertFalse("父档关闭后子项禁用", child.enabled)
        assertEquals("子项回落默认 false", false, (child.value as SettingValue.Bool).on)
        assertTrue(
            verdict.traces.any { it.kind == TraceKind.DISABLED_RESET && it.itemId == "child" },
        )
    }

    @Test
    fun `requires satisfied reenables but keeps prior value`() {
        // 红点：解禁时擅自把子项重置回默认，下面保留 true 的断言会红。
        val defs = listOf(
            boolDef("parent", default = false),
            boolDef("child", default = false, requires = listOf("parent")),
        )
        val current = snapshot(
            entry("parent", SettingValue.Bool(false), enabled = true),
            entry("child", SettingValue.Bool(true), enabled = false),
        )

        val verdict = SettingDependencyResolver.resolve(defs, current, ChangeRequest("parent", SettingValue.Bool(true)))

        assertTrue(verdict is ResolverVerdict.Applied)
        val child = (verdict as ResolverVerdict.Applied).snapshot.entries["child"]!!
        assertTrue("依赖满足后解禁", child.enabled)
        assertEquals("解禁不改值，保留先前 true", true, (child.value as SettingValue.Bool).on)
        assertTrue(
            verdict.traces.any { it.kind == TraceKind.REENABLED_KEPT && it.itemId == "child" },
        )
    }

    @Test
    fun `cycle dependency detected and reported with cycle path before evaluation`() {
        // 红点：成环仍进入求值，或环路径缺节点，下面断言会红。
        val defs = listOf(
            boolDef("a", default = false, requires = listOf("b")),
            boolDef("b", default = false, requires = listOf("a")),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("a", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.CycleDetected)
        val cycle = (verdict as ResolverVerdict.CycleDetected).cycle
        assertTrue("环路径含 a", cycle.contains("a"))
        assertTrue("环路径含 b", cycle.contains("b"))
        assertEquals("环路径首尾闭合", cycle.first(), cycle.last())
    }

    @Test
    fun `unknown change item returns unknown item verdict`() {
        // 红点：未知 id 被兜底成默认项或静默忽略，下面类型断言会红。
        val defs = listOf(boolDef("a", default = false))

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("ghost", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.UnknownItem)
        assertEquals("ghost", (verdict as ResolverVerdict.UnknownItem).id)
    }

    @Test
    fun `duplicate definition id returns duplicate definition verdict`() {
        // 红点：重复 id 被静默去重，下面类型与下标断言会红。
        val defs = listOf(
            boolDef("a", default = false),
            boolDef("a", default = true),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("a", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.DuplicateDefinition)
        val dup = verdict as ResolverVerdict.DuplicateDefinition
        assertEquals("a", dup.id)
        assertEquals(0, dup.firstIndex)
        assertEquals(1, dup.secondIndex)
    }

    @Test
    fun `default value type mismatch declaration returns illegal definition`() {
        // 红点：默认值口是心非仍放行，下面类型断言会红。
        val defs = listOf(
            SettingDef(
                id = "a",
                kind = ValueKind.BOOL,
                defaultValue = SettingValue.Text("not-a-bool"),
            ),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("a", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.IllegalDefinition)
        assertEquals("a", (verdict as ResolverVerdict.IllegalDefinition).id)
    }

    @Test
    fun `dangling dependency returns dangling dependency verdict`() {
        // 红点：指向不存在 id 的依赖被忽略，下面类型与缺失 id 断言会红。
        val defs = listOf(
            boolDef("a", default = false, requires = listOf("missing")),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("a", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.DanglingDependency)
        val dangling = verdict as ResolverVerdict.DanglingDependency
        assertEquals("a", dangling.id)
        assertEquals("missing", dangling.missing)
    }

    @Test
    fun `unchanged change request returns no change verdict`() {
        // 红点：值与解禁态都没变仍判生效，下面 NoChange 类型断言会红。
        val defs = listOf(boolDef("a", default = false))
        val current = snapshot(entry("a", SettingValue.Bool(false), enabled = true))

        val verdict = SettingDependencyResolver.resolve(
            defs,
            current,
            ChangeRequest("a", SettingValue.Bool(false)),
        )

        assertTrue(verdict is ResolverVerdict.NoChange)
        val next = (verdict as ResolverVerdict.NoChange).snapshot
        assertEquals("false", false, (next.entries["a"]!!.value as SettingValue.Bool).on)
    }

    @Test
    fun `two layer chain propagates enablement step by step`() {
        // 红点：链式依赖越级判定（祖父一开孙辈即解禁），下面第二层禁用断言会红。
        val defs = listOf(
            boolDef("a", default = false),
            boolDef("b", default = false, requires = listOf("a")),
            boolDef("c", default = false, requires = listOf("b")),
        )

        val first = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("a", SettingValue.Bool(true)),
        )
        assertTrue(first is ResolverVerdict.Applied)
        val afterA = (first as ResolverVerdict.Applied).snapshot
        val entryB = requireNotNull(afterA.entries["b"]) { "解禁后 b 条目应在场" }
        assertTrue("a 开后 b 解禁", entryB.enabled)
        assertFalse("b 未开，c 仍禁用", afterA.entries["c"]!!.enabled)

        val second = SettingDependencyResolver.resolve(
            defs,
            afterA,
            ChangeRequest("b", SettingValue.Bool(true)),
        )
        assertTrue(second is ResolverVerdict.Applied)
        val afterB = (second as ResolverVerdict.Applied).snapshot
        val entryC = requireNotNull(afterB.entries["c"]) { "解禁后 c 条目应在场" }
        assertTrue("b 开后 c 解禁", entryC.enabled)
    }

    @Test
    fun `same input twice yields identical verdict`() {
        // 红点：求值依赖遍历序/时钟/全局态导致两次结果不一致，下面相等断言会红。
        val defs = listOf(
            boolDef("parent", default = false),
            boolDef("child", default = false, requires = listOf("parent")),
            boolDef("sibling", default = false, mutexGroup = "g"),
            boolDef("mate", default = false, mutexGroup = "g"),
        )
        val current = snapshot(
            entry("parent", SettingValue.Bool(false), enabled = true),
            entry("child", SettingValue.Bool(false), enabled = false),
            entry("sibling", SettingValue.Bool(true), enabled = true),
            entry("mate", SettingValue.Bool(false), enabled = true),
        )
        val change = ChangeRequest("mate", SettingValue.Bool(true))

        val first = SettingDependencyResolver.resolve(defs, current, change)
        val second = SettingDependencyResolver.resolve(defs, current, change)

        assertEquals("两次裁决结论一致", first, second)
    }

    @Test
    fun `mutex closes exactly prior open member not the winner`() {
        // 红点：互斥把后改者自己关掉，或同组两项都留开，下面断言会红。
        val defs = listOf(
            boolDef("p", default = false, mutexGroup = "m"),
            boolDef("q", default = false, mutexGroup = "m"),
            boolDef("r", default = false, mutexGroup = "m"),
        )
        val current = snapshot(
            entry("p", SettingValue.Bool(true), enabled = true),
            entry("q", SettingValue.Bool(false), enabled = true),
            entry("r", SettingValue.Bool(false), enabled = true),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            current,
            ChangeRequest("q", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.Applied)
        val next = (verdict as ResolverVerdict.Applied).snapshot
        val entryP = requireNotNull(next.entries["p"]) { "条目 p 应在场" }
        val entryQ = requireNotNull(next.entries["q"]) { "条目 q 应在场" }
        val entryR = requireNotNull(next.entries["r"]) { "条目 r 应在场" }
        assertFalse((entryP.value as SettingValue.Bool).on)
        assertTrue((entryQ.value as SettingValue.Bool).on)
        assertFalse((entryR.value as SettingValue.Bool).on)
    }

    @Test
    fun `disabled item resets to declared default not to zero literal`() {
        // 红点：禁用回落写死成 false/0 而非声明默认值，下面文本默认断言会红。
        val defs = listOf(
            boolDef("gate", default = false),
            SettingDef(
                id = "note",
                kind = ValueKind.TEXT,
                defaultValue = SettingValue.Text("draft"),
                requires = listOf("gate"),
            ),
        )
        val current = snapshot(
            entry("gate", SettingValue.Bool(true), enabled = true),
            entry("note", SettingValue.Text("custom"), enabled = true),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            current,
            ChangeRequest("gate", SettingValue.Bool(false)),
        )

        assertTrue(verdict is ResolverVerdict.Applied)
        val note = (verdict as ResolverVerdict.Applied).snapshot.entries["note"]!!
        assertFalse(note.enabled)
        assertEquals("draft", (note.value as SettingValue.Text).value)
    }

    @Test
    fun `target value type mismatch declaration returns illegal definition`() {
        // 红点：改动值类型不符被静默强转，下面类型断言会红。
        val defs = listOf(intDef("count", default = 0))

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("count", SettingValue.Text("three")),
        )

        assertTrue(verdict is ResolverVerdict.IllegalDefinition)
        assertEquals("count", (verdict as ResolverVerdict.IllegalDefinition).id)
    }

    @Test
    fun `item count over max returns too many items verdict`() {
        // 红点：超上限配置被放行进入求值，下面类型断言会红。
        val defs = (0..SettingDependencyResolver.MAX_ITEMS).map { boolDef("item-$it", default = false) }

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("item-0", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.TooManyItems)
        assertEquals(SettingDependencyResolver.MAX_ITEMS + 1, (verdict as ResolverVerdict.TooManyItems).count)
    }

    @Test
    fun `non bool members do not participate in mutex closure`() {
        // 红点：互斥收束误关文本/整数项，下面原值保留断言会红。
        val defs = listOf(
            textDef("alpha", default = "a", mutexGroup = "g"),
            textDef("beta", default = "b", mutexGroup = "g"),
        )
        val current = snapshot(
            entry("alpha", SettingValue.Text("a"), enabled = true),
            entry("beta", SettingValue.Text("b"), enabled = true),
        )

        val verdict = SettingDependencyResolver.resolve(
            defs,
            current,
            ChangeRequest("beta", SettingValue.Text("b")),
        )

        assertTrue(verdict is ResolverVerdict.NoChange)
        val next = (verdict as ResolverVerdict.NoChange).snapshot
        assertEquals("a", (next.entries["alpha"]!!.value as SettingValue.Text).value)
        assertEquals("b", (next.entries["beta"]!!.value as SettingValue.Text).value)
    }

    @Test
    fun `self dependency forms cycle and reports closed path`() {
        // 红点：自依赖被当成无依赖放行，下面成环断言会红。
        val defs = listOf(boolDef("self", default = false, requires = listOf("self")))

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("self", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.CycleDetected)
        val cycle = (verdict as ResolverVerdict.CycleDetected).cycle
        assertEquals(listOf("self", "self"), cycle)
    }

    @Test
    fun `dangling dependency checked before unknown change item`() {
        // 红点：校验顺序漂移，悬空依赖被未知项结论抢先，下面类型断言会红。
        val defs = listOf(boolDef("a", default = false, requires = listOf("void")))

        val verdict = SettingDependencyResolver.resolve(
            defs,
            snapshot(),
            ChangeRequest("nobody", SettingValue.Bool(true)),
        )

        assertTrue(verdict is ResolverVerdict.DanglingDependency)
        assertNotNull(verdict)
    }
}
