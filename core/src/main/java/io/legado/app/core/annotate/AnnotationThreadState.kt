package io.legado.app.core.annotate

/**
 * 批注回复线程装配状态机：输入节点模型 + 六态封闭装配结果 + 装配事件，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与 `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「一条批注之下的回复谁挂在谁之下、挂得多深、谁是悬空回复、谁成了环」是不依赖
 * 阅读页、不依赖持久化的纯拓扑口径；本件只持有节点模型、状态类型与事件定义，挂树 / 校验 / 排序
 * 的纯函数实现见 [AnnotationThreadAssembler]。
 *
 * 〔与既有 [AnnotationThread] 的分工〕
 * - 既有件管单条批注下的回复折叠合并、按作者过滤、未读定位与摘要；环引用 / 悬空父全部并入单一
 *   `Orphaned` 桶，不带环路径、不计算层级、无层级上限。
 * - 本件面向「跨批注回复树的装配状态机」：计算层级与最大深度，悬空父进独立孤儿清单保留不丢弃，
 *   环引用作为独立拒绝态并携带环路径，超深作为独立拒绝态整树退回；两件同包、互不引用。
 *
 * 〔口径冻结〕
 * - 层级 0 起始：直接挂在批注之下的回复为 0 层，其子回复逐层 +1；空树最大深度取 -1。
 * - 输入标识空白、标识重复、拓扑成环、深度超限均为显式封闭分支，禁 `null` 兜底、禁默认值降级、
 *   禁静默丢弃回复；悬空父回复原值保留进孤儿清单，待上层补齐父节点后重装。
 */
object AnnotationThreadState {

    /**
     * 回复层级上限：单棵回复树从根到叶允许的最大层级（0 起始），超过即整树落 [OverDepthRejected]。
     *
     * 兜底取值（规格未载明回复层级上限）：已检索 `docs/落文-规格切片/` 全切片、
     * `docs/落文-原文-04-八项新功能.md` 批注节，均未约定回复嵌套层数。阅读跟帖场景日常为「根回复 →
     * 二层 → 三层」，取 5（根 + 4 层跟帖）留出余量；超限说明回复链失控（常为脏数据或外部导入），
     * 由上层收敛，内核不在装配时静默截断深层回复。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_DEPTH: Int = 5

    /**
     * 待装配输入节点（不可变纯数据；层级在装配时沿父链计算，输入不自带层级）。
     *
     * @param id 回复唯一标识；空白为脏数据，装配入口落失败分支
     * @param parentId 上一层父回复标识；null 表示直接挂在批注之下（根回复）
     * @param timestamp 发言时刻（毫秒时间戳，同级排序键）
     */
    data class ThreadInput(
        val id: String,
        val parentId: String?,
        val timestamp: Long,
    )

    /**
     * 装配后树节点（不可变纯数据；子节点已按同级时间升序排定，tie-break 按标识升序）。
     *
     * @param id 回复唯一标识
     * @param parentId 上一层父回复标识；根节点为 null
     * @param timestamp 发言时刻（毫秒时间戳）
     * @param level 层级，0 起始；根节点为 0
     * @param children 直接子节点，按时间升序、同时间按标识升序
     */
    data class ThreadNode(
        val id: String,
        val parentId: String?,
        val timestamp: Long,
        val level: Int,
        val children: List<ThreadNode> = emptyList(),
    )

    /**
     * 装配封闭结果六态：未装配 / 已装配 / 含孤儿 / 超深拒绝 / 环引用拒绝 / 失败，六态互斥，禁 `null`。
     */
    sealed interface ThreadAssemblyState {

        /** 未装配：尚未喂入任何输入节点；装配入口不会主动产出此态，仅作状态机初始占位。 */
        data object NotAssembled : ThreadAssemblyState

        /**
         * 已装配：全部输入均可挂树，无悬空父、无环、未超深。
         *
         * @param roots 根节点列表（parentId 为 null），已按时间升序排定
         * @param rootCount 根节点数量（等于 [roots] 条数）
         * @param maxDepth 树内最大层级（0 起始）；空树取 -1
         */
        data class Assembled(
            val roots: List<ThreadNode>,
            val rootCount: Int,
            val maxDepth: Int,
        ) : ThreadAssemblyState

        /**
         * 含孤儿：部分回复的父标识在输入中不存在，无法挂树；原值保留进 [orphans] 清单不丢弃，
         * 可挂接的部分照常装配进 [roots]。补齐父节点后可重新装配。
         *
         * @param roots 已挂接部分的根节点列表
         * @param orphans 悬空父回复原值清单（父标识仍指向缺失的父），按输入原序
         */
        data class WithOrphans(
            val roots: List<ThreadNode>,
            val orphans: List<ThreadInput>,
        ) : ThreadAssemblyState

        /**
         * 超深拒绝：某回复沿父链到达的层级超过 [MAX_DEPTH]，整树退回（不静默截断深层节点）。
         *
         * @param offendingId 触限回复标识
         * @param depth 该回复实测层级（0 起始）
         * @param limit 生效的层级上限（[MAX_DEPTH]）
         * @param reason 可直接展示给上层核对的中文短句
         */
        data class OverDepthRejected(
            val offendingId: String,
            val depth: Int,
            val limit: Int,
            val reason: String,
        ) : ThreadAssemblyState

        /**
         * 环引用拒绝：父标识链成环（含自指），无法排成树；拒绝并携带完整环路径，禁静默丢弃成环节点。
         *
         * @param cyclePath 环路径标识序列（含首尾重复的成环节点），形如 `[a, b, c, a]`；
         *                  自指为 `[a, a]`
         * @param reason 可直接展示给上层核对的中文短句
         */
        data class CycleRejected(
            val cyclePath: List<String>,
            val reason: String,
        ) : ThreadAssemblyState

        /**
         * 失败：输入自身不可用（标识空白、标识重复等），与拓扑非法区分开；待数据补齐后可重试，
         * 不解释为「线程已装配完毕」。
         *
         * @param reason 失败原因中文短句
         */
        data class Failed(val reason: String) : ThreadAssemblyState
    }

    /**
     * 装配事件流：状态机在装配各阶段产出的可追溯事件，供上层记录装配过程；与六态结果一一对应。
     */
    sealed interface AssemblyEvent {

        /** 收到一批待装配输入节点。 */
        data class InputProvided(val inputs: List<ThreadInput>) : AssemblyEvent

        /** 装配完成，产出根数量与最大深度。 */
        data class Resolved(val rootCount: Int, val maxDepth: Int) : AssemblyEvent

        /** 保留了一批悬空父回复为孤儿；[orphanIds] 为孤儿标识清单。 */
        data class OrphanKept(val orphanIds: List<String>) : AssemblyEvent

        /** 父链成环被拒绝；[cyclePath] 为成环路径。 */
        data class CycleBlocked(val cyclePath: List<String>) : AssemblyEvent

        /** 层级超限被整树拒绝；[offendingId] 为触限回复，[depth] 为实测层级。 */
        data class DepthBlocked(val offendingId: String, val depth: Int) : AssemblyEvent

        /** 输入不可用导致装配失败；[reason] 为失败原因。 */
        data class AssemblyFailed(val reason: String) : AssemblyEvent
    }
}
