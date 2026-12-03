package io.legado.app.ui.font

/**
 * 回退链指针图裁决状态机 · 模型 / sealed 状态 / 事件 / 集中阈值（纯 Kotlin，平台无关，普通 JVM 单测可直接驱动）。
 *
 * 〔本单边界〕本件只做「字体键 → 后备键」单向指针图的结构判定：沿指针从起点单向前进，
 * 收束于空后备，或显式拒绝（起点不存在 / 成环 / 超深 / 表内键重复 / 自引用 / 节点数超上限 / 悬空指针）。
 * 不选字、不加载字体文件、不做字形度量、不淘汰缓存；实际选字与加载归 [FontFallbackMachine] /
 * [InkFontLoader]，注册表装配归 [FontRegistry]，缓存淘汰归 [FontCacheEvictor]，本件不反向改动上述既有件。
 *
 * 〔规格锚点〕unicode-range 分片、正文常用 2500 字首屏子集 ≤200KB：
 * `docs/落文-规格切片/切片-14-字体系统.md:7`；指针链深度 / 节点数上限规格未单列，兜底取值见 [FallbackChainLimits]。
 */

/** 阈值集中区：改口径只改这里，禁在裁决分支里散落魔法数。 */
object FallbackChainLimits {

    /**
     * 解析深度上限（含本值，单位：后备指针跳数）。兜底取值：规格切片-14 与 `docs/落文-设计规格.md`
     * 未单列回退指针链深度（grep「深度 / 链长 / 级数 / 环」无条目）；取 24 跳，大于本单 20 跳抽样长链；
     * 与既有有序候选表长度口径 `core/font/FontFallbackResolver.kt:42`（MAX_CHAIN_LENGTH=16）不同轴，不在此对齐。
     */
    const val MAX_DEPTH: Int = 24

    /**
     * 链节点数上限（含本值，单位：输入表内声明的节点条数）。兜底取值：同上规格无条目；取 32，
     * 大于深度上限对应的节点数（MAX_DEPTH + 1 = 25），避免长链在深度闸之前先撞节点数闸。
     */
    const val MAX_NODE_COUNT: Int = 32
}

/**
 * 链上一个节点：字体键与其指向的后备键；后备键为 `null` 表示空后备，视为终点正常收束。
 *
 * @property key 字体名义键；表内重复键由裁决器按名义键判重，不按对象身份。
 * @property fallbackKey 指向的后备键；`null` = 空后备终点。
 */
data class FallbackChainNode(
    val key: String,
    val fallbackKey: String?,
)

/**
 * 解析结果封闭状态（sealed 互斥，拒绝另立 sealed 子层），不返回 `null`、不抛异常。
 */
sealed interface FallbackChainState {

    /**
     * 已裁决：从起点沿后备指针单向前进至空后备终点，整链无环、未超上限。
     *
     * @property resolutionOrder 从起点到终点的完整解析序（首元素为起点，末元素为终点键），次序只由指针走向决定。
     * @property depth 途经深度 = 跳数 = resolutionOrder.size - 1；空后备单节点深度为 0。
     */
    data class Resolved(
        val resolutionOrder: List<String>,
        val depth: Int,
    ) : FallbackChainState

    /**
     * 拒绝：图结构非法或越界，不做选字 / 加载；原因结构化，上层须先补数据再裁决。
     */
    sealed interface Rejected : FallbackChainState {

        /** 拒绝原因（可定位的结构化说明），禁止裸 `null` 兜底。 */
        val reason: String

        /** 起点不存在：起点键不在输入节点表内；须上层先经注册表装入该节点。 */
        data class StartMissing(val startKey: String, override val reason: String) : Rejected

        /** 存在环：再次踏入解析序内已出现的键；[cycleKeys] 为最小环键序列（首现次序，不含闭合重复键）。 */
        data class CycleFound(val cycleKeys: List<String>, override val reason: String) : Rejected

        /** 深度超上限：下一跳将使跳数超过 [FallbackChainLimits.MAX_DEPTH]；不静默截断成「环已跳过」。 */
        data class DepthExceeded(val depth: Int, override val reason: String) : Rejected

        /** 节点键重复：输入表内同一名义键出现多次；按名义键判重，须收敛为一条。 */
        data class DuplicateKey(val key: String, override val reason: String) : Rejected

        /** 自引用：节点后备键指向自身；属单节点环，单列分支便于上层定位。 */
        data class SelfReference(val key: String, override val reason: String) : Rejected

        /** 链节点数超上限：输入表条数超过 [FallbackChainLimits.MAX_NODE_COUNT]；整批不落半批。 */
        data class NodeCountExceeded(val nodeCount: Int, override val reason: String) : Rejected

        /** 悬空指针：后备键非空但不在输入节点表内；属引用缺字段，显式拒绝不猜终点。 */
        data class DanglingTarget(val targetKey: String, override val reason: String) : Rejected
    }
}

/**
 * 状态机事件。解析请求、收束结果与拒绝由上层翻译为本层事件后喂给 [FallbackChainResolver]；
 * 本层不直接调注册表 / 加载器，保持纯函数可测。
 */
sealed interface FallbackChainEvent {

    /** 发起一次回退链指针图裁决请求。 */
    data class ResolveRequested(val startKey: String, val nodes: List<FallbackChainNode>) : FallbackChainEvent

    /** 整链裁决收束：无环未超上限，解析序与深度随结果回传。 */
    data class ChainResolved(val state: FallbackChainState.Resolved) : FallbackChainEvent

    /** 图结构被拒绝，携带结构化拒绝原因。 */
    data class ChainRejected(val rejection: FallbackChainState.Rejected) : FallbackChainEvent
}
