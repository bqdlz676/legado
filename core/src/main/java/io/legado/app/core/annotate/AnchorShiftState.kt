package io.legado.app.core.annotate

/**
 * 批注锚点偏移校正状态机：区间模型 + 编辑事件模型 + 五态封闭结果 + 追溯事件，纯规则内核
 * （零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与
 * `io.legado.app.ui.*`，纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 为什么归 core：正文做一次插入 / 删除之后，旧批注的字符坐标该整体平移、止端内收还是
 * 整段失效，是不依赖阅读页、不依赖持久化的纯坐标算术口径；本件只持有数据模型、状态类型
 * 与阈值定义，坐标平移的纯函数实现见 [AnchorShiftCorrector]。
 *
 * 〔与同包既有件的分工〕
 * - [AnnotationAnchor] / `AnchorRelocator`：拿旧原片段到新正文里做子串 / 前后文指纹匹配，
 *   回答「批注钉回新正文哪个区间」；本件不匹配正文内容，只按编辑事件做坐标算术平移。
 * - [AnnotationValidity]：按编辑距离判旧批注在修订后的有效性处境；本件不计算文本相似度。
 * - `AnnotationVisibilityState`：按类型 / 章节 / 批注员过滤列表，与坐标校正无关。
 * - `AnnotationThreadState`：回复线程拓扑装配，与本件互不持有状态。
 *
 * 〔口径冻结〕
 * - 区间为 0 起始半开 `[start, end)`，与 [AnnotationAnchor] 同系；空区间 `start == end` 合法。
 * - 校正只做坐标平移，不重新比对 `excerpt` 与正文；片段身份找回归锚定 / 定位链路。
 * - 失效与拒绝全部走显式 sealed 分支并携带原因，禁 `null` 兜底、禁静默丢弃批注。
 */
object AnchorShiftState {

    /**
     * 坐标上界（含）：批注区间与编辑事件的坐标不得超过此值。
     *
     * 兜底取值（规格未约定章内字符坐标上界）：`docs/落文-规格切片/落文-原文-04-八项新功能.md`
     * 第 199 行示例区间为 `[0, 120]` / `[120, 280]`，仅给样例未给上限；单章正文远不到百万字，
     * 取 1_000_000 作为脏坐标护栏，超出即判区间 / 事件非法，不在算术上静默包绕。
     */
    const val MAX_COORDINATE: Int = 1_000_000

    /**
     * 单次编辑事件跨度上界（字符）：一次插入长度或一次删除区间长度不得超过此值。
     *
     * 兜底取值（规格未约定单次编辑上限）：常规章内编辑为改字 / 短句增删，取 100_000 覆盖整段
     * 重写仍留余量；超限多为坐标损坏或外部导入脏数据，由上层收敛，内核不在校正时静默截断。
     */
    const val MAX_EVENT_SPAN: Int = 100_000

    /**
     * 批注覆盖的正文区间（不可变纯数据）。
     *
     * @param start 区间起点（含），0 起始坐标
     * @param end 区间止点（不含）；`start == end` 为空区间，合法
     * @param excerpt 被覆盖的原文片段；仅作身份留档，校正器不据此重新匹配正文
     */
    data class AnchorRange(
        val start: Int,
        val end: Int,
        val excerpt: String,
    )

    /**
     * 正文编辑事件封闭模型：一次校正只处理一个事件，累积多次编辑由校正器逐条喂入。
     */
    sealed interface ShiftEvent {

        /**
         * 在旧坐标 [pos] 处插入 [length] 个字符。
         *
         * @param pos 插入位置（旧坐标，插入发生在该位置之前）
         * @param length 插入字符数；0 长度视为空操作
         */
        data class Insert(
            val pos: Int,
            val length: Int,
        ) : ShiftEvent

        /**
         * 删除旧坐标半开区间 `[start, end)`。
         *
         * @param start 删除起点（含）
         * @param end 删除止点（不含）
         */
        data class Delete(
            val start: Int,
            val end: Int,
        ) : ShiftEvent
    }

    /**
     * 失效原因：批注所覆盖的正文已被编辑抹掉，原坐标无法再挂；批注原值保留在
     * [ShiftState.Invalidated.original]，由上层走提示 / 人工找回分支，禁静默丢弃。
     */
    enum class InvalidationReason {

        /** 删除区间完整覆盖批注区间，原片段在正文中不再存在。 */
        RangeDeletedWhole,

        /** 部分删除后剩余区间起点 ≥ 止点，区间塌缩为空，无法再挂有效坐标。 */
        RangeCollapsed,
    }

    /**
     * 拒绝原因：输入自身非法（脏坐标 / 倒置 / 超限），与「编辑后失效」区分开；数据补齐后
     * 可重试，不解释为「批注已失效」。
     */
    enum class RejectReason {

        /** 批注区间非法：坐标为负、起点 > 止点、坐标超出 [MAX_COORDINATE]。 */
        RangeIllegal,

        /** 编辑事件非法：位置 / 长度为负、删除起止倒置、跨度超出 [MAX_EVENT_SPAN]。 */
        EventIllegal,
    }

    /**
     * 校正封闭结果五态：未受影响 / 已平移 / 已收缩 / 已失效 / 拒绝，五态互斥，禁 `null`。
     */
    sealed interface ShiftState {

        /** 未受影响：本次编辑未触及批注区间，坐标保持原值。 */
        data object Untouched : ShiftState

        /**
         * 已平移：区间两个边界同向移动（插入在区间前 / 后、删除完全在区间前）。
         *
         * @param delta 坐标增量（字符）；正为右移，负为左移
         * @param range 平移后的新区间
         */
        data class ShiftedRight(
            val delta: Int,
            val range: AnchorRange,
        ) : ShiftState

        /**
         * 已收缩 / 止端调整：区间边界不对称移动（插入落在区间内只动止端；删除部分覆盖内收）。
         *
         * @param newStart 调整后起点
         * @param newEnd 调整后止点（不含）
         * @param range 调整后的新区间
         */
        data class Shrunk(
            val newStart: Int,
            val newEnd: Int,
            val range: AnchorRange,
        ) : ShiftState

        /**
         * 已失效：批注区间被正文编辑整体抹掉或塌缩；原值保留在 [original]，不静默丢弃。
         *
         * @param reason 失效口径（整体删除 / 塌缩为空）
         * @param original 失效前的原始区间
         */
        data class Invalidated(
            val reason: InvalidationReason,
            val original: AnchorRange,
        ) : ShiftState

        /**
         * 拒绝：输入自身非法，本次校正不出坐标结果；待数据补齐后可重试。
         *
         * @param reason 拒绝口径（区间非法 / 事件非法）
         * @param message 可直接展示给上层核对的中文短句
         */
        data class Rejected(
            val reason: RejectReason,
            val message: String,
        ) : ShiftState
    }

    /**
     * 校正追溯事件流：状态机在各阶段产出的可追溯记录，供上层留痕校正过程；与五态结果对应。
     */
    sealed interface ShiftTraceEvent {

        /** 区间通过合法性校验，进入校正。 */
        data class RangeAccepted(val range: AnchorRange) : ShiftTraceEvent

        /** 一个编辑事件已喂入，并产出 [result]。 */
        data class EventApplied(
            val event: ShiftEvent,
            val result: ShiftState,
        ) : ShiftTraceEvent

        /** 到达终止态（失效 / 拒绝），后续事件不再喂入。 */
        data class TerminalReached(val state: ShiftState) : ShiftTraceEvent
    }
}
