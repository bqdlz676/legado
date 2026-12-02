package io.legado.app.core.settings

/**
 * 设置项依赖联动裁决器（纯 JVM，零平台依赖）。
 *
 * 为什么存在：设置页里「某档位开了才允许开某项」「同组只能选一项」这类联动规则，
 * 属于不依赖存储与 UI 的纯状态演算；沉到 core 可被纯 JVM 单测，接线层只下发一次
 * 改动、拿回 sealed 结论，不自己推断谁该禁用、谁该被关。本件不读写存储、不读时钟、
 * 不持有全局状态，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 口径出处（仅作「依赖 / 默认态」示例，主题与图层逻辑不写进本件）：
 * - 规矩总纲 P-13「古籍主题。纸白/护眼 烛光+暗角 ON；暗色/纯黑 OFF；古籍也可切四套主题。」
 *   对应口径：子项随父档位开合——父档未开时子项禁用并回落默认，父档恢复后解禁但不擅自改值。
 * - 规矩总纲 P-07「图层开关六项。疆域/城池/河流/行军路线/等高线/卫星底图；默认开 疆域+城池+河流。」
 *   对应口径：每项有声明式默认值，禁用回落、开局兜底都取该默认。
 *
 * 求值顺序（写死，保证同输入两次走同一分支、结果一致）：
 * 项数上限 → 重复 id → 默认值类型 → 悬空依赖 → 改动项未知 → 成环检测 → 拓扑求值 →
 * 互斥收束 → 收口归类（生效 / 无变化）。
 */
object SettingDependencyResolver {

    /**
     * 依赖表最大项数（项）。
     *
     * 为什么是 512：设置项清单在本产品内有明确上限，超出即视为配置失控；阈值集中此处
     * 定义，不在分支里散落魔法数。
     */
    const val MAX_ITEMS: Int = 512

    /** 设置值类型封闭族：只承载三种可序列化为基础偏好的值，禁任意平台类型。 */
    sealed interface SettingValue {
        /** 布尔开关值；互斥收束与依赖满足判断都只认布尔项的开态。 */
        data class Bool(val on: Boolean) : SettingValue

        /** 整数取值；互斥与依赖满足不对非布尔项生效。 */
        data class IntNum(val value: Int) : SettingValue

        /** 文本取值；互斥与依赖满足不对非布尔项生效。 */
        data class Text(val value: String) : SettingValue
    }

    /** 声明式值类型；与 [SettingDef.defaultValue] 不符即判定义非法，防止默认值口是心非。 */
    enum class ValueKind {
        /** 布尔项：取值必须是 [SettingValue.Bool]。 */
        BOOL,

        /** 整数项：取值必须是 [SettingValue.IntNum]。 */
        INT,

        /** 文本项：取值必须是 [SettingValue.Text]。 */
        TEXT,
    }

    /**
     * 一条设置项声明（依赖表的一行）。
     *
     * @param id 项唯一标识；未知 id 改动走 [ResolverVerdict.UnknownItem]，不做近似匹配。
     * @param kind 声明式值类型，用于校验 [defaultValue] 类型一致。
     * @param defaultValue 默认值；项被禁用时回落此值，开局缺快照时也以此兜底。
     * @param mutexGroup 互斥组名；同组至多一项布尔开，后改者胜，其余被关并留痕；null 表示不互斥。
     * @param requires 依赖项 id 列表；全部依赖项「解禁且布尔开」时本项才满足依赖，任一不满足即禁用回落默认。
     */
    data class SettingDef(
        val id: String,
        val kind: ValueKind,
        val defaultValue: SettingValue,
        val mutexGroup: String? = null,
        val requires: List<String> = emptyList(),
    )

    /** 单项当前状态；不可变，[isOpen] 为派生只读口径，不代表存储侧数据被移除。 */
    data class EntryState(
        /** 项 id，与声明表逐字对齐。 */
        val id: String,
        /** 当前取值；禁用态下等于声明默认值。 */
        val value: SettingValue,
        /** 是否解禁；false 时取值已回落默认值。 */
        val enabled: Boolean,
    ) {
        /** 布尔项是否处于开态；非布尔项恒为 false，供互斥与依赖满足判断派生使用。 */
        val isOpen: Boolean
            get() = value is SettingValue.Bool && value.on
    }

    /** 设置快照；不可变，求值产出的新快照整体替换旧快照，接线层不就地改值。 */
    data class SettingSnapshot(
        /** 项 id → 状态；按 id 升序收口，保证两次求值的遍历顺序与输出一致。 */
        val entries: Map<String, EntryState>,
    )

    /** 一次改动请求：只描述目标项与目标值，联动收束由裁决器重算全部项得出。 */
    data class ChangeRequest(
        /** 被改动项 id；不在声明表内走未知项态。 */
        val id: String,
        /** 目标值；类型与声明不符按定义非法处理，不静默强转。 */
        val target: SettingValue,
    )

    /** 留痕类型；每条裁决轨迹回源到项 id，便于接线侧复盘判定理由。 */
    enum class TraceKind {
        /** 本次改动生效：目标项并入目标值。 */
        CHANGE_APPLIED,

        /** 互斥收束：同组后改者胜，其余开项被关掉并留痕。 */
        MUTEX_CLOSED,

        /** 依赖未满足：项被禁用且值回落默认。 */
        DISABLED_RESET,

        /** 依赖恢复满足：项解禁，保持原值不改。 */
        REENABLED_KEPT,

        /** 状态保持：求值前后该项未发生变化。 */
        KEPT,
    }

    /** 理由链单条：类型 + 项 id + 一句说明；按 id 升序收口，保证确定性。 */
    data class ReasonTrace(
        /** 判定类型。 */
        val kind: TraceKind,
        /** 被裁项 id 原文。 */
        val itemId: String,
        /** 判定说明一句，供接线侧展示与复盘。 */
        val note: String,
    )

    /**
     * 裁决结果封闭族：生效与无变化之外，未知项、重复定义、定义非法、悬空依赖、成环、
     * 超上限各带失败上下文；禁 null、禁静默降级、禁空白态。
     */
    sealed interface ResolverVerdict {
        /** 联动生效：[snapshot] 为新快照，[traces] 为理由链。 */
        data class Applied(
            val snapshot: SettingSnapshot,
            val traces: List<ReasonTrace>,
        ) : ResolverVerdict

        /** 净变化为零：改动与联动结果同当前态一致，[snapshot] 原样返回。 */
        data class NoChange(
            val snapshot: SettingSnapshot,
            val traces: List<ReasonTrace>,
        ) : ResolverVerdict

        /** 改动项不在声明表内；不兜底、不近似匹配。 */
        data class UnknownItem(val id: String) : ResolverVerdict

        /** 重复定义：同 id 在声明表出现多次；[firstIndex] / [secondIndex] 为下标。 */
        data class DuplicateDefinition(
            val id: String,
            val firstIndex: Int,
            val secondIndex: Int,
        ) : ResolverVerdict

        /** 定义非法：默认值类型与声明不符（或改动值类型与声明不符）；带原因一句。 */
        data class IllegalDefinition(val id: String, val reason: String) : ResolverVerdict

        /** 悬空依赖：[id] 的 requires 指向不存在的 [missing] id。 */
        data class DanglingDependency(val id: String, val missing: String) : ResolverVerdict

        /** 依赖成环：[cycle] 为环路径（首尾同 id 闭合）；不进入求值，状态不变。 */
        data class CycleDetected(val cycle: List<String>) : ResolverVerdict

        /** 声明项数超过 [MAX_ITEMS]；[count] 为实际项数。 */
        data class TooManyItems(val count: Int) : ResolverVerdict
    }

    /**
     * 对一次改动重算全部设置项的联动结果。纯函数：同输入两次结果一致；不读时钟、
     * 不读写存储、不碰全局状态。
     *
     * @param defs 声明式依赖表（项 id、类型、默认值、互斥组、依赖项）
     * @param current 当前快照；缺项以声明默认值兜底，不抛空指针
     * @param change 本次改动请求
     */
    fun resolve(
        defs: List<SettingDef>,
        current: SettingSnapshot,
        change: ChangeRequest,
    ): ResolverVerdict {
        if (defs.size > MAX_ITEMS) return ResolverVerdict.TooManyItems(defs.size)

        val duplicate = findDuplicate(defs)
        if (duplicate != null) return duplicate

        defs.forEach { def -> validateDefaultType(def)?.let { return it } }

        defs.forEach { def ->
            def.requires.forEach { dep ->
                if (defs.none { it.id == dep }) return ResolverVerdict.DanglingDependency(def.id, dep)
            }
        }

        val defById = defs.associateBy { it.id }
        val targetDef = defById[change.id] ?: return ResolverVerdict.UnknownItem(change.id)
        if (!valueMatches(change.target, targetDef.kind)) {
            return ResolverVerdict.IllegalDefinition(
                change.id,
                "改动值类型与声明 ${targetDef.kind} 不符，未静默强转",
            )
        }

        detectCycle(defs)?.let { return ResolverVerdict.CycleDetected(it) }

        val traces = mutableListOf<ReasonTrace>()
        val candidate = mutableMapOf<String, SettingValue>()
        defs.forEach { def ->
            candidate[def.id] = current.entries[def.id]?.value ?: def.defaultValue
        }
        candidate[change.id] = change.target

        val order = topoOrder(defs)
        val enabled = mutableMapOf<String, Boolean>()
        order.forEach { id ->
            val def = defById[id]!!
            enabled[id] = def.requires.all { dep ->
                enabled[dep] == true && currentOpen(candidate[dep]!!)
            }
        }

        val evaluated = mutableMapOf<String, EntryState>()
        defs.forEach { def ->
            val isEnabled = enabled[def.id]!!
            val prior = current.entries[def.id]
            if (isEnabled) {
                val kept = candidate[def.id]!!
                evaluated[def.id] = EntryState(def.id, kept, enabled = true)
                if (prior != null && !prior.enabled) {
                    traces.add(ReasonTrace(TraceKind.REENABLED_KEPT, def.id, "依赖满足解禁，保持原值不改"))
                } else {
                    traces.add(ReasonTrace(TraceKind.KEPT, def.id, "依赖满足，值保持不变"))
                }
            } else {
                evaluated[def.id] = EntryState(def.id, def.defaultValue, enabled = false)
                traces.add(
                    ReasonTrace(
                        TraceKind.DISABLED_RESET,
                        def.id,
                        "依赖未满足，禁用并回落默认值",
                    ),
                )
            }
        }

        applyMutex(defs, evaluated, change.id, traces)

        traces.add(ReasonTrace(TraceKind.CHANGE_APPLIED, change.id, "本次改动已并入目标值"))
        val next = SettingSnapshot(evaluated.toSortedMap().mapValues { it.value })

        if (snapshotEquals(current, next, defById)) {
            return ResolverVerdict.NoChange(next, traces.sortedBy { it.itemId }.toList())
        }
        return ResolverVerdict.Applied(next, traces.sortedBy { it.itemId }.toList())
    }

    /** 重复 id 检测：返回首处重复的封闭结论；无重复返回 null。 */
    private fun findDuplicate(defs: List<SettingDef>): ResolverVerdict.DuplicateDefinition? {
        val seen = mutableMapOf<String, Int>()
        defs.forEachIndexed { index, def ->
            val first = seen.putIfAbsent(def.id, index)
            if (first != null) return ResolverVerdict.DuplicateDefinition(def.id, first, index)
        }
        return null
    }

    /** 默认值类型校验：不符返回定义非法结论；相符返回 null。 */
    private fun validateDefaultType(def: SettingDef): ResolverVerdict.IllegalDefinition? {
        if (valueMatches(def.defaultValue, def.kind)) return null
        return ResolverVerdict.IllegalDefinition(
            def.id,
            "默认值类型与声明 ${def.kind} 不符，定义非法",
        )
    }

    /** 值类型与声明类型是否一致；非布尔值对布尔声明、布尔值对非布尔声明均判不符。 */
    private fun valueMatches(value: SettingValue, kind: ValueKind): Boolean = when (kind) {
        ValueKind.BOOL -> value is SettingValue.Bool
        ValueKind.INT -> value is SettingValue.IntNum
        ValueKind.TEXT -> value is SettingValue.Text
    }

    /** 依赖项是否处于可满足依赖的开态：布尔开；非布尔项不满足依赖。 */
    private fun currentOpen(value: SettingValue): Boolean =
        value is SettingValue.Bool && value.on

    /**
     * 依赖成环检测：DFS 白灰黑三色，命中灰节点即回环路径（首尾同 id 闭合）。
     * 无环返回 null；环上节点之外的项不影响成环结论。
     */
    private fun detectCycle(defs: List<SettingDef>): List<String>? {
        val requires = defs.associate { it.id to it.requires }
        val state = mutableMapOf<String, Int>() // 0 未访问 / 1 访问中 / 2 已完成
        val stack = mutableListOf<String>()

        fun dfs(id: String): List<String>? {
            state[id] = 1
            stack.add(id)
            requires[id]!!.forEach { dep ->
                when (state[dep] ?: 0) {
                    1 -> {
                        val start = stack.indexOf(dep)
                        return stack.subList(start, stack.size) + dep
                    }
                    0 -> dfs(dep)?.let { return it }
                }
            }
            state[id] = 2
            stack.removeAt(stack.lastIndex)
            return null
        }

        defs.forEach { def ->
            if (state[def.id] ?: 0 == 0) dfs(def.id)?.let { return it }
        }
        return null
    }

    /** 拓扑序：被依赖项先求值，依赖项在后；输入已保证无环，Kahn 算法收口。 */
    private fun topoOrder(defs: List<SettingDef>): List<String> {
        val dependents = mutableMapOf<String, MutableList<String>>()
        val indegree = defs.associate { it.id to it.requires.size }.toMutableMap()
        defs.forEach { def ->
            def.requires.forEach { dep ->
                dependents.getOrPut(dep) { mutableListOf() }.add(def.id)
            }
        }
        val queue = ArrayDeque(defs.filter { it.requires.isEmpty() }.map { it.id })
        val out = mutableListOf<String>()
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            out.add(node)
            dependents[node].orEmpty().forEach { child ->
                val left = (indegree[child] ?: 1) - 1
                indegree[child] = left
                if (left == 0) queue.add(child)
            }
        }
        return out
    }

    /**
     * 互斥收束：同组至多一项布尔开。本次改动项在组内且为开态即后改者胜，关掉同组其余
     * 开项并留痕；改动项不在组内时，保留声明序最先的开项，其余关掉。非布尔项不参与收束。
     */
    private fun applyMutex(
        defs: List<SettingDef>,
        evaluated: MutableMap<String, EntryState>,
        changedId: String,
        traces: MutableList<ReasonTrace>,
    ) {
        val byGroup = defs.filter { it.mutexGroup != null }
            .groupBy { it.mutexGroup!! }
        byGroup.forEach { (_, members) ->
            val openMembers = members.filter { evaluated[it.id]!!.isOpen }
            if (openMembers.size <= 1) return@forEach

            val winner = if (openMembers.any { it.id == changedId }) {
                evaluated[changedId]!!.let { if (it.isOpen) changedId else openMembers.first().id }
            } else {
                openMembers.first().id
            }
            openMembers.forEach { member ->
                if (member.id == winner) return@forEach
                evaluated[member.id] = EntryState(
                    id = member.id,
                    value = SettingValue.Bool(on = false),
                    enabled = evaluated[member.id]!!.enabled,
                )
                traces.add(
                    ReasonTrace(
                        TraceKind.MUTEX_CLOSED,
                        member.id,
                        "互斥组内 $winner 后改者胜，本项被关掉",
                    ),
                )
            }
        }
    }

    /** 前后快照是否逐项相等（值与解禁态都比）；缺项按默认值口径对齐比较。 */
    private fun snapshotEquals(
        current: SettingSnapshot,
        next: SettingSnapshot,
        defById: Map<String, SettingDef>,
    ): Boolean {
        defById.keys.forEach { id ->
            val before = current.entries[id]?.value ?: defById[id]!!.defaultValue
            val beforeEnabled = current.entries[id]?.enabled ?: false
            val after = next.entries[id]!!
            if (before != after.value || beforeEnabled != after.enabled) return false
        }
        return true
    }
}
