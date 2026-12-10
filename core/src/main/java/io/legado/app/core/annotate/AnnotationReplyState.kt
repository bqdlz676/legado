package io.legado.app.core.annotate

/**
 * 批注回复楼层折叠状态机：楼层模型 + 折叠展示封闭状态 + 折叠事件，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` / `androidx.*` 与
 * `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「一条批注之下的回复按楼层谁挂谁之下、哪几层全显、更早层折几条、哪条回复链失控」
 * 是不依赖阅读页、不依赖持久化的纯展示口径；本件只持有节点模型、状态类型与事件定义，构树 / 校验 /
 * 分层折叠的纯函数实现见 [AnnotationReplyFolder]。
 *
 * 〔与既有件的分工〕
 * - [AnnotationThread] 管回复线程的同作者连发合并、按作者过滤、未读定位与摘要；环引用 / 悬空父并入
 *   单一孤儿桶，不算层级、无可见层口径。
 * - [AnnotationThreadAssembler] 按 String 标识做拓扑装配：算层级、孤儿分流、环路径、超深整树拒绝；
 *   不按楼层号（Int）建模，也不出「末 N 层全显、更早层折叠并回报折叠条数」的展示态。
 * - 本件以楼层号为节点键，沿父楼层构树，按层级带分出可见层与折叠层；两件同包、互不引用。
 *
 * 〔口径冻结〕
 * - 层级 0 起始：直接挂在批注之下的根回复为 0 层，子回复逐层 +1；空树最大深度取 -1。
 * - 可见层 = 树内最深的 [VISIBLE_LEVELS] 层；更早（更浅）层折叠，折叠条数显式回报，禁静默丢回复。
 * - 父楼层悬空、楼层重复、成环、超深、负条数均为显式拒绝分支，携带涉事楼层清单与可核对原因，
 *   禁 `null` 兜底、禁默认值降级、禁猜挂接位置。
 */
object AnnotationReplyState {

    /**
     * 可见层数：一棵回复树最深的 N 层全显，更早层折叠并计入折叠条数。
     *
     * 兜底取值（规格未载明回复可见层数）：已检索 `docs/落文-规格切片/` 全切片、
     * `docs/落文-规格切片/落文-原文-04-八项新功能.md` §8「注释/批注播放」，均未约定回复楼层可见
     * 层数。阅读跟帖日常为「根回复 → 二层 → 三层」，末 2 层全显可保住对话末梢上下文，更早层收起避免
     * 长链刷屏；阈值集中此处定义，不在分支里散落魔法数。
     */
    const val VISIBLE_LEVELS: Int = 2

    /**
     * 楼层深度上限：根到叶允许的最大层级（0 起始），超过即整树落 [OverDepthRejected]。
     *
     * 兜底取值（规格未载明回复嵌套上限）：检索范围同上；与同包
     * `AnnotationThreadState.MAX_DEPTH` 取同一档 5（根 + 4 层跟帖），避免域内两套深度口径；超限说明
     * 回复链失控（常为脏数据或外部导入），由上层收敛，内核不在装配时静默截断深层回复。
     */
    const val MAX_DEPTH: Int = 5

    /**
     * 待折叠输入回复（不可变纯数据；层级在构树时沿父楼层计算，输入不自带层级）。
     *
     * @param floor 楼层号（节点键）；同一批输入内不得重复
     * @param parentFloor 上一层父楼层号；null 表示直接挂在批注之下（根回复）
     * @param author 发言者
     * @param text 回复正文
     * @param timestamp 发言时刻（毫秒时间戳，同级次序不依赖它，定序以楼层号为准）
     */
    data class ReplyInput(
        val floor: Int,
        val parentFloor: Int?,
        val author: String,
        val text: String,
        val timestamp: Long,
    )

    /**
     * 构树后回复节点（不可变纯数据；子节点已按楼层升序排定）。
     *
     * @param floor 楼层号
     * @param parentFloor 上一层父楼层号；根节点为 null
     * @param author 发言者
     * @param text 回复正文
     * @param timestamp 发言时刻（毫秒时间戳）
     * @param level 层级，0 起始；根节点为 0
     * @param children 直接子节点，按楼层号升序
     */
    data class ReplyNode(
        val floor: Int,
        val parentFloor: Int?,
        val author: String,
        val text: String,
        val timestamp: Long,
        val level: Int,
        val children: List<ReplyNode> = emptyList(),
    )

    /** 悬空父引用：[floor] 回复指向输入中不存在的 [parentFloor]。 */
    data class MissingParentRef(
        val floor: Int,
        val parentFloor: Int,
    )

    /**
     * 折叠展示封闭结果：已展开 / 仅根楼层 / 拒绝 三族互斥，禁 `null`。
     */
    sealed interface ReplyFoldState {

        /**
         * 已展开：全部回复均可挂树，按层级带分出可见层与折叠层。
         *
         * @param roots 根节点列表（parentFloor 为 null），按楼层号升序
         * @param visibleFloors 可见楼层号集合（最深 [VISIBLE_LEVELS] 层），按楼层号升序
         * @param collapsedCount 折叠回复条数（更早层回复数；0 = 全显）
         * @param visibleReplies 可见层回复节点，按楼层号升序
         * @param collapsedReplies 折叠层回复节点，按楼层号升序
         * @param maxDepth 树内最大层级（0 起始）；空树取 -1
         */
        data class Expanded(
            val roots: List<ReplyNode>,
            val visibleFloors: List<Int>,
            val collapsedCount: Int,
            val visibleReplies: List<ReplyNode>,
            val collapsedReplies: List<ReplyNode>,
            val maxDepth: Int,
        ) : ReplyFoldState

        /** 仅根楼层：无回复可折叠；批注自身占位，不解释为「线程已展开」。 */
        data object RootOnly : ReplyFoldState

        /**
         * 拒绝族：输入或拓扑非法，整树退回；各子态携带涉事楼层与可核对原因，不静默截断、不丢原值。
         */
        sealed interface Rejected : ReplyFoldState {

            /** 可直接展示给上层核对的中文短句。 */
            val reason: String
        }

        /**
         * 回复数为负：声明条数小于 0，回复口径非法。
         *
         * @param declaredCount 非法声明条数
         * @param reason 可核对原因短句
         */
        data class NegativeCountRejected(
            val declaredCount: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 父楼层不存在：父楼层号在输入楼层集中查无此层；[missing] 逐条列出涉事回复楼层与其悬空父楼层。
         *
         * @param missing 悬空父引用清单，按涉事楼层号升序
         * @param reason 可核对原因短句
         */
        data class MissingParentRejected(
            val missing: List<MissingParentRef>,
            override val reason: String,
        ) : Rejected

        /**
         * 楼层重复：同一楼层号出现多次，无法区分两条回复。
         *
         * @param duplicateFloors 重复楼层号清单，按升序
         * @param reason 可核对原因短句
         */
        data class DuplicateFloorRejected(
            val duplicateFloors: List<Int>,
            override val reason: String,
        ) : Rejected

        /**
         * 深度超上限：某回复沿父楼层链到达的层级超过 [MAX_DEPTH]，整树退回（不静默截断深层节点）。
         *
         * @param offendingFloor 触限回复楼层号
         * @param depth 该回复实测层级（0 起始）
         * @param limit 生效的深度上限（[MAX_DEPTH]）
         * @param reason 可核对原因短句
         */
        data class OverDepthRejected(
            val offendingFloor: Int,
            val depth: Int,
            val limit: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 成环拒绝：父楼层链成环（含自指），无法排成树；拒绝并携带完整环路径。
         *
         * @param cyclePath 环路径楼层序列（含首尾重复的成环楼层），形如 `[1, 2, 3, 1]`；自指为 `[1, 1]`
         * @param reason 可核对原因短句
         */
        data class CycleRejected(
            val cyclePath: List<Int>,
            override val reason: String,
        ) : Rejected
    }

    /**
     * 折叠事件流：状态机在校验 / 折叠各阶段产出的可追溯事件，供上层记录处理过程；与三族结果一一对应。
     */
    sealed interface ReplyFoldEvent {

        /** 收到一批待折叠回复；[declaredCount] 为声明条数。 */
        data class InputProvided(
            val replies: List<ReplyInput>,
            val declaredCount: Int,
        ) : ReplyFoldEvent

        /** 折叠完成；[visibleCount] 可见条数，[collapsedCount] 折叠条数。 */
        data class Resolved(
            val visibleCount: Int,
            val collapsedCount: Int,
        ) : ReplyFoldEvent

        /** 悬空父引用被拒绝；[missingFloors] 为涉事回复楼层清单。 */
        data class MissingParentBlocked(
            val missingFloors: List<Int>,
        ) : ReplyFoldEvent

        /** 重复楼层被拒绝；[floors] 为重复楼层清单。 */
        data class DuplicateFloorBlocked(
            val floors: List<Int>,
        ) : ReplyFoldEvent

        /** 成环被拒绝；[cyclePath] 为成环楼层路径。 */
        data class CycleBlocked(
            val cyclePath: List<Int>,
        ) : ReplyFoldEvent

        /** 深度超限被整树拒绝；[offendingFloor] 触限楼层，[depth] 实测层级。 */
        data class DepthBlocked(
            val offendingFloor: Int,
            val depth: Int,
        ) : ReplyFoldEvent

        /** 负条数被拒绝；[declaredCount] 为非法声明条数。 */
        data class NegativeCountBlocked(
            val declaredCount: Int,
        ) : ReplyFoldEvent
    }
}
