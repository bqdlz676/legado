package io.legado.app.core.a2.sym2

/**
 * 符号表内核（核心件）。
 *
 * 口径：作用域栈自内向外查找；内层声明遮蔽外层同名；同层重名判冲突不覆盖；
 * 引用沿栈回退到外层记推定，完全未命中记非法。纯内存、不可变回执，无 IO 无线程。
 */
class SymbolTable2 {

    private val recorder = SymStats2Recorder()

    /** 作用域帧栈，首帧为全局层（深度 0）。 */
    private val scopes = mutableListOf(Scope2(0))

    /** 入表序号单调递增，不随出栈回退。 */
    private var ordinalCounter = 0

    /** 当前栈深（顶层作用域深度）。 */
    val currentDepth: Int get() = scopes.last().depth

    /**
     * 压入一个新作用域。
     * @return 新帧深度
     */
    fun pushScope(): Int {
        recorder.recordPushScope()
        val frame = Scope2(scopes.size)
        scopes.add(frame)
        return frame.depth
    }

    /**
     * 弹出顶层作用域；全局帧不可弹，弹到只剩全局帧为止。
     * @return 弹后栈深
     */
    fun popScope(): Int {
        if (scopes.size > 1) scopes.removeAt(scopes.size - 1)
        return scopes.last().depth
    }

    /**
     * 在当前作用域声明符号。
     *
     * @param rawName 原始标识符名（先去首尾空白）
     * @param kind 符号类别
     * @return 声明回执；同层重名回写旧符号且不覆盖
     */
    fun declare(rawName: String, kind: SymbolKind2): Declare2 {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) {
            val mark = SymMark2.INVALID
            recorder.recordDeclare(mark, shadowed = false, redeclared = false)
            return Declare2(null, mark, "声明名为空，未入表")
        }

        var mark = SymMark2.PLAIN
        var name = trimmed
        if (name.length > MAX_NAME_LEN) {
            name = name.substring(0, MAX_NAME_LEN)
            mark = SymMark2.CLAMPED
        }

        val frame = scopes.last()
        val sameScopeOld = frame.lookup(name)
        if (sameScopeOld != null) {
            recorder.recordDeclare(SymMark2.INVALID, shadowed = false, redeclared = true)
            return Declare2(
                symbol = sameScopeOld,
                mark = SymMark2.INVALID,
                note = "同层重名冲突：「$name」已在当前作用域声明",
            )
        }

        var outerHit: Symbol2? = null
        for (i in 0 until scopes.size - 1) {
            scopes[i].lookup(name)?.let { outerHit = it; break }
        }
        val shadowed = outerHit != null
        val symbol = Symbol2(name = name, kind = kind, scopeDepth = frame.depth, ordinal = ordinalCounter++)
        frame.put(symbol)

        val note = if (shadowed) {
            "内层声明遮蔽外层同名符号「$name」"
        } else if (mark == SymMark2.CLAMPED) {
            "标识符超长截到 $MAX_NAME_LEN 个字符"
        } else {
            "正常声明于深度 ${frame.depth}"
        }
        recorder.recordDeclare(mark, shadowed = shadowed, redeclared = false)
        return Declare2(symbol, mark, note)
    }

    /**
     * 按名解析引用，沿作用域栈自内向外查找。
     *
     * @param rawName 原始标识符名（先去首尾空白）
     * @return 解析回执；未命中 symbol 为 null、scopeDepth 为 -1
     */
    fun resolve(rawName: String): Resolve2 {
        val name = rawName.trim()
        if (name.isEmpty()) {
            recorder.recordResolve(SymMark2.INVALID, unresolved = true)
            return Resolve2(null, SymMark2.INVALID, -1, "引用名为空")
        }

        var hit: Symbol2? = null
        var hitDepth = -1
        for (index in scopes.indices.reversed()) {
            val candidate = scopes[index].lookup(name)
            if (candidate != null) {
                hit = candidate
                hitDepth = index
                break
            }
        }

        if (hit == null) {
            recorder.recordResolve(SymMark2.INVALID, unresolved = true)
            return Resolve2(null, SymMark2.INVALID, -1, "引用「$name」未在任何作用域声明")
        }

        val mark = if (hitDepth == scopes.last().depth) {
            SymMark2.PLAIN
        } else {
            SymMark2.ASSUMED
        }
        val note = if (mark == SymMark2.PLAIN) {
            "在当前作用域命中「$name」"
        } else {
            "内层未命中，回退到深度 $hitDepth 的外层声明「$name」"
        }
        recorder.recordResolve(mark, unresolved = false)
        return Resolve2(hit, mark, hitDepth, note)
    }

    /** 取当前累计计数只读快照。 */
    fun snapshot(): SymStats2 = recorder.snapshot()

    private companion object {
        /** 标识符名长度档位上限；超出截到该长度并记 CLAMPED。 */
        const val MAX_NAME_LEN = 64
    }
}
