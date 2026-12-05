package io.legado.app.core.a2.sym2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sym2 三件（SymbolTable2 / Scope2 / SymStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：作用域栈自内向外查找；内层遮蔽外层同名；同层重名
 * 冲突不覆盖；外层回退记推定；空名 / 未命中记非法；超长名截短记钳制；统计分项对账。
 */
class Sym2Test {

    /** 正常：全局层声明变量并同层命中，PLAIN。 */
    @Test
    fun declareAndResolvePlain() {
        val table = SymbolTable2()
        val declared = table.declare("age", SymbolKind2.VAR)
        assertEquals(SymMark2.PLAIN, declared.mark)
        val resolved = table.resolve("age")
        assertEquals(SymMark2.PLAIN, resolved.mark)
        assertEquals(0, resolved.scopeDepth)
        assertEquals("age", resolved.symbol?.name)
    }

    /** 正常：内层作用域声明并在当前层命中，深度 1。 */
    @Test
    fun nestedScopeResolvesInner() {
        val table = SymbolTable2()
        table.pushScope()
        table.declare("local", SymbolKind2.PARAM)
        val resolved = table.resolve("local")
        assertEquals(SymMark2.PLAIN, resolved.mark)
        assertEquals(1, resolved.scopeDepth)
    }

    /** 正常：内层声明遮蔽外层同名，遮蔽计数 +1，外层符号未被覆盖。 */
    @Test
    fun shadowInnerDeclaration() {
        val table = SymbolTable2()
        table.declare("x", SymbolKind2.VAR)
        table.pushScope()
        val inner = table.declare("x", SymbolKind2.CONST)
        assertEquals(SymMark2.PLAIN, inner.mark)
        assertTrue(inner.note.startsWith("内层声明遮蔽"))
        table.popScope()
        val afterPop = table.resolve("x")
        assertEquals(SymMark2.PLAIN, afterPop.mark)
        assertEquals(0, afterPop.scopeDepth)
        assertEquals(0, afterPop.symbol?.ordinal)
    }

    /** 边界：内层未命中，沿栈回退到外层同名，记 ASSUMED，深度 0。 */
    @Test
    fun resolveFallsBackOuterAssumed() {
        val table = SymbolTable2()
        table.declare("global", SymbolKind2.CONST)
        table.pushScope()
        val resolved = table.resolve("global")
        assertEquals(SymMark2.ASSUMED, resolved.mark)
        assertEquals(0, resolved.scopeDepth)
        assertEquals("global", resolved.symbol?.name)
    }

    /** 正常：三层嵌套，各层符号从顶层均可按层级命中或回退。 */
    @Test
    fun twoScopesChain() {
        val table = SymbolTable2()
        table.declare("a", SymbolKind2.VAR)
        table.pushScope()
        table.declare("b", SymbolKind2.VAR)
        table.pushScope()
        table.declare("c", SymbolKind2.VAR)
        assertEquals(SymMark2.PLAIN, table.resolve("c").mark)
        assertEquals(SymMark2.ASSUMED, table.resolve("b").mark)
        assertEquals(SymMark2.ASSUMED, table.resolve("a").mark)
        assertEquals(2, table.currentDepth)
    }

    /** 正常：入表序号随声明单调递增。 */
    @Test
    fun symbolOrdinalIncrement() {
        val table = SymbolTable2()
        val one = table.declare("first", SymbolKind2.VAR).symbol
        val two = table.declare("second", SymbolKind2.VAR).symbol
        val three = table.declare("third", SymbolKind2.FUNC).symbol
        assertEquals(0, one?.ordinal)
        assertEquals(1, two?.ordinal)
        assertEquals(2, three?.ordinal)
    }

    /** 边界：弹出内层作用域后，局部符号随帧销毁，引用回外层未命中。 */
    @Test
    fun popScopeRestoresGlobal() {
        val table = SymbolTable2()
        table.pushScope()
        table.declare("temp", SymbolKind2.VAR)
        table.popScope()
        val resolved = table.resolve("temp")
        assertEquals(SymMark2.INVALID, resolved.mark)
        assertEquals(-1, resolved.scopeDepth)
        assertNull(resolved.symbol)
    }

    /** 边界：标识符名首尾空白被剥离后可正常命中。 */
    @Test
    fun trimWhitespaceName() {
        val table = SymbolTable2()
        table.declare("  age  ", SymbolKind2.VAR)
        val resolved = table.resolve("age")
        assertEquals(SymMark2.PLAIN, resolved.mark)
        assertEquals("age", resolved.symbol?.name)
    }

    /** 边界：超长标识符截到 64 字符，记 CLAMPED；前缀可命中。 */
    @Test
    fun longNameClamped() {
        val table = SymbolTable2()
        val long = "z".repeat(70)
        val declared = table.declare(long, SymbolKind2.VAR)
        assertEquals(SymMark2.CLAMPED, declared.mark)
        val resolved = table.resolve("z".repeat(64))
        assertEquals(SymMark2.PLAIN, resolved.mark)
        assertEquals(64, resolved.symbol?.name?.length)
    }

    /** 非法：空名声明不入表，回执 symbol 为 null。 */
    @Test
    fun emptyDeclareInvalid() {
        val table = SymbolTable2()
        val declared = table.declare("   ", SymbolKind2.VAR)
        assertEquals(SymMark2.INVALID, declared.mark)
        assertNull(declared.symbol)
    }

    /** 非法：同层重复声明判冲突，回写旧符号且不覆盖，重名计数 +1。 */
    @Test
    fun duplicateSameScopeInvalid() {
        val table = SymbolTable2()
        table.declare("dup", SymbolKind2.VAR)
        val again = table.declare("dup", SymbolKind2.CONST)
        assertEquals(SymMark2.INVALID, again.mark)
        assertEquals(SymbolKind2.VAR, again.symbol?.kind)
        val stats = table.snapshot()
        assertEquals(1, stats.redeclaredCount)
    }

    /** 非法：引用从未声明的符号，未命中记 INVALID，深度 -1。 */
    @Test
    fun undeclaredReferenceInvalid() {
        val table = SymbolTable2()
        table.declare("known", SymbolKind2.VAR)
        val resolved = table.resolve("ghost")
        assertEquals(SymMark2.INVALID, resolved.mark)
        assertEquals(-1, resolved.scopeDepth)
        val stats = table.snapshot()
        assertEquals(1, stats.unresolvedCount)
    }

    /** 非法：空引用名直接判未命中。 */
    @Test
    fun emptyReferenceInvalid() {
        val table = SymbolTable2()
        val resolved = table.resolve("")
        assertEquals(SymMark2.INVALID, resolved.mark)
        assertEquals(-1, resolved.scopeDepth)
    }

    /** 正常：变量 / 常量 / 函数类别各自留存，解析回执类别不被改写。 */
    @Test
    fun kindsDistinct() {
        val table = SymbolTable2()
        table.declare("i", SymbolKind2.VAR)
        table.declare("PI", SymbolKind2.CONST)
        table.declare("f", SymbolKind2.FUNC)
        assertEquals(SymbolKind2.VAR, table.resolve("i").symbol?.kind)
        assertEquals(SymbolKind2.CONST, table.resolve("PI").symbol?.kind)
        assertEquals(SymbolKind2.FUNC, table.resolve("f").symbol?.kind)
    }

    /** 正常：累加器对账压栈 / 声明 / 引用 / 遮蔽 / 未声明与三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val table = SymbolTable2()
        table.declare("a", SymbolKind2.VAR)
        table.pushScope()
        table.declare("a", SymbolKind2.VAR)
        table.resolve("a")
        table.resolve("missing")
        val stats = table.snapshot()
        assertEquals(1, stats.scopeCount)
        assertEquals(2, stats.declaredCount)
        assertEquals(2, stats.referenceCount)
        assertEquals(1, stats.shadowedCount)
        assertEquals(1, stats.unresolvedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(SymStats2.Empty, SymStats2.snapshot(0, 0, 0, 0, 0, 0, 0, 0, 0))
    }
}
