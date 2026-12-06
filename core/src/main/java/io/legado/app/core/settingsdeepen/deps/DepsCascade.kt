package io.legado.app.core.settingsdeepen.deps

/**
 * 级联禁用：关闭一个父开关时，其传递下游子项一并禁用（纯 JVM 纯函数）。
 *
 * 为什么级联沿边方向只走下游：上游开关的去留由它自己的父项决定，本件不反向改上游；
 * 传递闭包用 BFS 逐层展开，避免深层依赖靠手写多层 if 漏掉隔代子项。
 */
object DepsCascade {

    /** 级联结果封闭族。 */
    sealed interface Outcome {

        /**
         * 级联完成。
         * @param root 被关闭的根开关。
         * @param disabled 本次新置为禁用的键（含根；已处于禁用态的列入 [alreadyOff]）。
         * @param alreadyOff 闭包内原本就已禁用的键；留痕区分「新禁」与「本已禁」。
         */
        data class Cascaded(
            val root: String,
            val disabled: List<String>,
            val alreadyOff: List<String>,
        ) : Outcome

        /** 根键不在图内：不臆造节点，回带原因供接线层核对清单。 */
        data class MissingRoot(val key: String, val reason: String) : Outcome
    }

    /**
     * 计算关闭 [root] 后的传递禁用闭包。
     *
     * @param root 根开关键。
     * @param graph 建图结果；非 Built 按图未建成驳回。
     * @param enabled 当前启用态表；缺键按禁用处理（与 items 层「未配置即默认态」口径对齐）。
     */
    fun disableDownstream(
        root: String,
        graph: DepsBuildOutcome,
        enabled: Map<String, Boolean>,
    ): Outcome {
        val built = graph as? DepsBuildOutcome.Built
            ?: return Outcome.MissingRoot(root, "依赖图未建成，无法级联: $root")
        if (!built.contains(root)) {
            return Outcome.MissingRoot(root, "根开关不在依赖图内: $root")
        }

        val disabled = mutableListOf<String>()
        val alreadyOff = mutableListOf<String>()
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque(listOf(root))

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (!visited.add(current)) continue
            if (enabled[current] == true) {
                disabled.add(current)
            } else {
                alreadyOff.add(current)
            }
            built.childrenOf(current).sorted().forEach { queue.addLast(it) }
        }

        return Outcome.Cascaded(
            root = root,
            disabled = disabled.sorted(),
            alreadyOff = alreadyOff.sorted(),
        )
    }

    /**
     * 把级联结论落到一份新启用态表：闭包内键全部置 false，其余键原样保留。
     * 原表不被修改；缺键不补 true，避免把未知项默认成开启。
     */
    fun applyToEnabled(
        outcome: Outcome,
        enabled: Map<String, Boolean>,
    ): Map<String, Boolean> {
        val cascaded = outcome as? Outcome.Cascaded ?: return enabled
        val affected = cascaded.disabled + cascaded.alreadyOff
        return enabled.mapValues { (key, value) ->
            if (key in affected) false else value
        }
    }
}
