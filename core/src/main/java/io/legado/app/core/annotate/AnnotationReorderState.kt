package io.legado.app.core.annotate

/**
 * 批注回复楼层按正文位置重排状态机：楼层模型 + 重排结果模型 + 封闭状态 + 追溯事件，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` / `androidx.*` 与
 * `io.legado.app.ui.*`）。
 *
 * 为什么归 core：一批回复挂在同一章正文不同偏移处，展示次序该按正文先后（而非录入序 / 楼层号
 * 原值）排定，重排后楼层序号自 1 连续、序号与锚点偏移同步落定，是不依赖阅读页、不依赖持久化的
 * 纯排序口径；本件只持有节点模型、状态类型与阈值定义，稳定排序与校验的纯函数实现见
 * [AnnotationFloorReorder]。
 *
 * 〔与同包既有件的分工〕
 * - [AnnotationReplyFolder]：按楼层号构树、末 N 层全显、更早层折叠并回报折叠条数；本件不构树、
 *   不折叠，只把平铺的回复楼层按正文偏移重排序号。
 * - [AnnotationAnchor] / [AnchorShiftState]：正文修订后锚点找回与编辑事件坐标平移；本件不做正文
 *   片段匹配、不做坐标算术，只读输入区间做次序判定。
 * - `core/shelf` 的 `ShelfReorderMachine`：书架拖拽把条目移到目标下标；本件定序键是正文偏移，
 *   不是拖拽事件，两件分域、互不引用。
 *
 * 〔口径冻结〕
 * - 区间为 0 起始半开 `[start, end)`，与 [AnnotationAnchor] 同系；空区间 `start == end` 合法。
 * - 定序先按正文起点偏移升序，同偏移按原序号升序兜底保序；稳定排序，同输入两次调用结果一致，
 *   不依赖输入原序或 hash 序。
 * - 楼层为空 / 偏移倒置 / 偏移越界 / 锚点重复 / 楼层数超上限 / 作者键为空均为显式拒绝分支，携带
 *   涉事明细与可核对原因，禁 `null` 兜底、禁默认值降级、禁静默截断。
 */
object AnnotationReorderState {

    /**
     * 楼层条数上限：一批参与重排的回复楼层不得超过此值，超过整批落
     * [ReorderState.OverLimitRejected]。
     *
     * 兜底取值（规格未载明单批回复楼层条数上限）：已检索 `docs/落文-规格切片/` 全切片、
     * `docs/落文-规格切片/落文-原文-04-八项新功能.md` §8「注释/批注播放」（第 194–220 行），
     * 其中第 206–207 行仅给区间样例 `[0, 120]` / `[120, 280]`，未约定回复楼层条数；与同包
     * [AnnotationListState.MAX_ENTRY_COUNT] 取同一档 500（单章批注 / 跟帖日常数十至数百条），
     * 超出多为数据导入或累积失控，由上层分页收敛，内核不在重排时静默截断。阈值集中此处定义，
     * 不在分支里散落魔法数。
     */
    const val MAX_FLOOR_COUNT: Int = 500

    /**
     * 坐标上界（含）：楼层锚点区间起止偏移不得超过此值。
     *
     * 兜底取值（规格未约定章内字符坐标上界）：口径与 [AnchorShiftState.MAX_COORDINATE] 对齐取
     * 1_000_000；第 206–207 行样例区间仅到 280，单章正文远不到百万字，超出即判坐标脏数据，
     * 不在排序算术上静默包绕。
     */
    const val MAX_COORDINATE: Int = 1_000_000

    /**
     * 待重排楼层（不可变纯数据；原值在拒绝分支也不丢，供上层回显「原值 + 原因」）。
     *
     * @param originalFloor 原楼层序号（录入 / 导入时的楼层号，1 起始）；同偏移定序兜底键
     * @param start 锚点正文起点偏移（含），0 起始坐标
     * @param end 锚点正文止点偏移（不含）；`start == end` 为空区间，合法
     * @param authorKey 发言者键（作者标识）；空白为非法输入
     */
    data class ReorderFloor(
        val originalFloor: Int,
        val start: Int,
        val end: Int,
        val authorKey: String,
    )

    /**
     * 重排后楼层（不可变纯数据；新序号与锚点偏移同步落定）。
     *
     * @param newFloor 重排后楼层序号，自 1 连续，按正文起点次序排定
     * @param originalFloor 原楼层序号（回链输入原值）
     * @param start 锚点正文起点偏移（含），与输入一致
     * @param end 锚点正文止点偏移（不含），与输入一致
     * @param span 锚点跨度（字符）= `end - start`
     * @param authorKey 发言者键
     * @param shift 序号位移量 = `newFloor - originalFloor`；正为后移，负为前移，0 为原位
     */
    data class ReorderedFloor(
        val newFloor: Int,
        val originalFloor: Int,
        val start: Int,
        val end: Int,
        val span: Int,
        val authorKey: String,
        val shift: Int,
    )

    /** 锚点重复明细：同一正文区间在一批输入中出现多次。 */
    data class DuplicateAnchor(
        val start: Int,
        val end: Int,
        val originalFloors: List<Int>,
    )

    /** 偏移非法明细：某楼层坐标倒置 / 越界。 */
    data class OffsetViolation(
        val originalFloor: Int,
        val start: Int,
        val end: Int,
    )

    /**
     * 重排封闭结果：已重排 / 拒绝 两族互斥，禁 `null`。
     */
    sealed interface ReorderState {

        /**
         * 已重排：全部楼层通过校验，按正文起点稳定排定，新序号自 1 连续。
         *
         * @param entries 重排后楼层序列，按 newFloor 升序
         * @param movedCount 被移动条数：新序号 ≠ 原序号的楼层数（原位不计）
         * @param events 追溯事件流
         */
        data class Reordered(
            val entries: List<ReorderedFloor>,
            val movedCount: Int,
            val events: List<ReorderEvent>,
        ) : ReorderState

        /**
         * 拒绝族：输入非法，整批退回；各子态携带涉事明细与可核对原因，不静默截断、不丢原值。
         */
        sealed interface Rejected : ReorderState {

            /** 可直接展示给上层核对的中文短句。 */
            val reason: String
        }

        /** 楼层为空：一批输入不含任何楼层，无可重排序列。 */
        data object EmptyFloorRejected : Rejected {
            override val reason: String = "楼层列表为空，无可重排的回复楼层"
        }

        /**
         * 偏移倒置：某楼层起点 > 止点，区间方向非法。
         *
         * @param violations 逐条倒置楼层明细，按原序号升序
         * @param reason 可核对原因短句
         */
        data class ReversedOffsetRejected(
            val violations: List<OffsetViolation>,
            override val reason: String,
        ) : Rejected

        /**
         * 偏移越界：起点 / 止点为负，或任一偏移超出 [MAX_COORDINATE]。
         *
         * @param violations 逐条越界楼层明细，按原序号升序
         * @param limit 生效坐标上界（[MAX_COORDINATE]）
         * @param reason 可核对原因短句
         */
        data class OffsetOutOfRangeRejected(
            val violations: List<OffsetViolation>,
            val limit: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 锚点重复：同一正文区间出现多次，无法按位置区分两条回复。
         *
         * @param duplicates 重复区间明细，按起点升序
         * @param reason 可核对原因短句
         */
        data class DuplicateAnchorRejected(
            val duplicates: List<DuplicateAnchor>,
            override val reason: String,
        ) : Rejected

        /**
         * 楼层数超上限：批内条数超过 [MAX_FLOOR_COUNT]。
         *
         * @param count 实测条数
         * @param limit 生效条数上限（[MAX_FLOOR_COUNT]）
         * @param reason 可核对原因短句
         */
        data class OverLimitRejected(
            val count: Int,
            val limit: Int,
            override val reason: String,
        ) : Rejected

        /**
         * 作者键为空：某楼层发言者键为空白串，无法指认发言者。
         *
         * @param offendingFloors 涉事原序号清单，按升序
         * @param reason 可核对原因短句
         */
        data class AuthorKeyEmptyRejected(
            val offendingFloors: List<Int>,
            override val reason: String,
        ) : Rejected
    }

    /**
     * 重排追溯事件流：状态机在校验 / 重排各阶段产出的可追溯记录，供上层留痕；与两族结果对应。
     */
    sealed interface ReorderEvent {

        /** 收到一批待重排楼层；[count] 为输入条数。 */
        data class BatchProvided(val count: Int) : ReorderEvent

        /** 一条楼层通过合法性校验，进入定序。 */
        data class FloorAccepted(val originalFloor: Int) : ReorderEvent

        /** 重排完成；[floorCount] 条数，[movedCount] 被移动条数。 */
        data class Resolved(val floorCount: Int, val movedCount: Int) : ReorderEvent

        /** 空批次被拒绝。 */
        data object EmptyBlocked : ReorderEvent

        /** 偏移倒置被拒绝；[floors] 为涉事原序号清单。 */
        data class ReversedOffsetBlocked(val floors: List<Int>) : ReorderEvent

        /** 偏移越界被拒绝；[floors] 为涉事原序号清单。 */
        data class OffsetOutOfRangeBlocked(val floors: List<Int>) : ReorderEvent

        /** 锚点重复被拒绝；[anchors] 为重复区间明细。 */
        data class DuplicateAnchorBlocked(val anchors: List<DuplicateAnchor>) : ReorderEvent

        /** 楼层数超上限被拒绝；[count] 实测条数，[limit] 上限。 */
        data class OverLimitBlocked(val count: Int, val limit: Int) : ReorderEvent

        /** 作者键为空被拒绝；[floors] 为涉事原序号清单。 */
        data class AuthorKeyEmptyBlocked(val floors: List<Int>) : ReorderEvent
    }
}
