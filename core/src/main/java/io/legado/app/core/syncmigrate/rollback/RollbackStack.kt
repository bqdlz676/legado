package io.legado.app.core.syncmigrate.rollback

/**
 * 逆操作栈：后入先出，栈顶为最近一步；不可变，入栈 / 出栈返回新栈（纯 JVM）。
 *
 * 为什么用不可变栈而不是可变队列：回退决策要对照「回退前快照」与「回退后快照」，可变栈在
 * 遍历中途被改会让一致点判断错位；每次操作返回新栈，决策过程可重放。
 * 栈内顺序：索引 0 为最早一步，末位为栈顶（最近一步）。
 *
 * @param steps 已落地步骤清单；顺序即入栈先后。
 */
data class RollbackStack(val steps: List<RollbackStep>) {

    /** 栈顶步骤；空栈返回 null。 */
    fun top(): RollbackStep? = steps.lastOrNull()

    /** 栈内步数。 */
    fun size(): Int = steps.size

    /** 是否空栈。 */
    fun isEmpty(): Boolean = steps.isEmpty()

    /** 入栈一步返回新栈；不修改原栈。 */
    fun push(step: RollbackStep): RollbackStack = RollbackStack(steps + step)

    /** 弹出栈顶返回新栈；空栈原样返回空栈，不抛异常。 */
    fun pop(): RollbackStack = if (steps.isEmpty()) this else RollbackStack(steps.dropLast(1))

    companion object {
        /** 空栈：无可回退步骤。 */
        val Empty: RollbackStack = RollbackStack(emptyList())
    }
}
