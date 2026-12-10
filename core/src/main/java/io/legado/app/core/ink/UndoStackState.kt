package io.legado.app.core.ink

/**
 * 画板操作「撤销 / 重做」栈状态机冻结纯 JVM 内核（core 侧只落不可变模型、封闭事件与显式结论）。
 *
 * 〔干什么〕把落笔 / 擦除 / 清空三类操作记成双栈：新操作压入撤销栈并清空重做栈；同笔画且时间差
 * 在合并窗口内的连续操作并入栈顶、不新增栈深；撤销把撤销栈顶移到重做栈，重做把重做栈顶移回撤销栈；
 * 两侧为空时撤销 / 重做落显式拒绝态且模型原样不动；撤销栈深超容量上限时从最旧端裁剪。
 *
 * 〔分工划界〕本件只承担「操作条目 → 撤销 / 重做双栈 → 游标与深度留痕」的纯函数流转：不判断笔迹几何、
 * 不做橡皮命中判定、不建 Path / Canvas；单笔轨迹采样归 [InkStrokeState] / [InkStrokeSampler]，
 * 橡皮截断归 [InkEraseState]，图层换位归 [InkLayerMachine]（既有件只读禁改）。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；无可撤销、无可重做、容量为零、标识空、窗口非法各落
 * 显式分支并带原因码，禁 `null` 兜底、禁裸抛、禁静默降级；阈值集中在 [UndoStackConfig]，改口径
 * 只动这一处。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 操作类型封闭枚举：落笔、擦除、清空；清空作为单体可撤销记录，不拆成逐笔。
 */
enum class UndoOpType {

    /** 落笔：一条新笔迹入栈，撤销时整笔回退。 */
    STROKE,

    /** 擦除：被擦除的笔迹标识入栈，撤销时整笔恢复。 */
    ERASE,

    /** 清空：整板擦除作为一条单体记录；本类型允许标识为空。 */
    CLEAR,
}

/**
 * 一条可撤销操作条目；构造后不可变，列表与标识均不被外部改写。
 *
 * @param seq 机内单调递增序号；拒绝态不消耗序号，合并条目沿用被并入条目的序号。
 * @param strokeId 笔画标识；[UndoOpType.CLEAR] 允许为空，其余类型须非空白串。
 * @param timestampMs 时间戳毫秒，由上层传入；本件不读系统时钟、不接平台随机源。
 * @param type 操作类型，见 [UndoOpType]。
 */
data class UndoStackEntry(
    val seq: Long,
    val strokeId: String,
    val timestampMs: Long,
    val type: UndoOpType,
)

/**
 * 撤销 / 重做阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * @param capacity 撤销栈容量上限（条目数）；超出后从最旧端裁剪，新条目照常入栈。
 * @param mergeWindowMs 同笔画连续操作合并窗口毫秒；同笔画相邻条目时间差落在窗口内即并入栈顶。
 */
data class UndoStackConfig(
    val capacity: Int = DEFAULT_CAPACITY,
    val mergeWindowMs: Long = DEFAULT_MERGE_WINDOW_MS,
) {

    companion object {

        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: UndoStackConfig = UndoStackConfig()

        /**
         * 撤销栈容量兜底锚规格 300 笔：出处 `docs/落文-设计规格.md:438`「撤销栈 300 笔」。
         */
        const val DEFAULT_CAPACITY: Int = 300

        /**
         * 合并窗口兜底 500ms：规格未给操作合并粒度（`docs/落文-设计规格.md:438` 的 2s 是
         * `ACTION_UP` 后防抖落盘间隔，属持久化口径，不是栈内合并窗口）。取 500ms（约 30 帧
         * @60fps），小于单笔会话间隙 `InkStrokeState.DEFAULT_TIMEOUT_GAP_MS = 2_000L`，
         * 只把同提笔内的连续微批并为一条；B 段接线若有产品口径，只改本常量。
         */
        const val DEFAULT_MERGE_WINDOW_MS: Long = 500L
    }
}

/** 拒绝态原因码；每一条对应一条独立校验分支，不共用一条笼统失败。 */
enum class UndoRejectReason {

    /** 容量为零：配置上限 ≤ 0，栈无可容纳条目；拒绝后模型原样不动。 */
    CAPACITY_ZERO,

    /** 操作标识空：落笔 / 擦除的笔画标识为空白串；拒绝后模型原样不动。 */
    EMPTY_ID,

    /** 合并窗口非法：配置合并窗口毫秒为负值；拒绝后模型原样不动。 */
    INVALID_WINDOW,

    /** 无可用撤销：撤销栈为空，当前没有可撤销操作；拒绝后模型原样不动。 */
    NO_UNDO,

    /** 无可用重做：重做栈为空，当前没有可重做操作；拒绝后模型原样不动。 */
    NO_REDO,
}

/**
 * 栈快照只读视图；供上层留痕与单测核对，外部拿不到可变内部列表。
 *
 * @param undo 撤销栈条目列，顺序为最早 → 最新，尾端为栈顶。
 * @param redo 重做栈条目列，顺序为最早搬入 → 最新搬入，尾端为栈顶。
 * @param cursor 游标：当前撤销栈深度；撤销减一、重做加一、新入栈归位到撤销侧。
 * @param depth 总深度：撤销栈与重做栈现存条目数之和。
 */
data class UndoStackSnapshot(
    val undo: List<UndoStackEntry>,
    val redo: List<UndoStackEntry>,
    val cursor: Int,
    val depth: Int,
)

/**
 * 撤销 / 重做事件；封闭分支，上层事件驱动栈推进，机器按事件分派到纯函数入口。
 */
sealed class UndoStackEvent {

    /**
     * 入栈事件：携带待记录的标识、时间戳与操作类型；机内分配序号并判定是否并入栈顶。
     *
     * @param strokeId 笔画标识；[UndoOpType.CLEAR] 允许为空。
     * @param timestampMs 时间戳毫秒，上层传入。
     * @param type 操作类型。
     */
    data class Push(
        val strokeId: String,
        val timestampMs: Long,
        val type: UndoOpType,
    ) : UndoStackEvent()

    /** 撤销事件：撤销栈顶移到重做栈；撤销栈为空时落 [UndoStackState.Rejected]。 */
    object Undo : UndoStackEvent()

    /** 重做事件：重做栈顶移回撤销栈；重做栈为空时落 [UndoStackState.Rejected]。 */
    object Redo : UndoStackEvent()
}

/**
 * 机内不可变流转模型；机器每次流转返回新模型，不持有可变成员，不暴露内部列表引用。
 *
 * @param undo 撤销栈条目列，最早 → 最新。
 * @param redo 重做栈条目列，最早搬入 → 最新搬入。
 * @param nextSeq 下一条目序号；拒绝态不推进，合并条目不消耗新序号。
 * @param config 阈值配置，见 [UndoStackConfig]。
 */
data class UndoStackModel(
    val undo: List<UndoStackEntry>,
    val redo: List<UndoStackEntry>,
    val nextSeq: Long,
    val config: UndoStackConfig,
) {

    /** 游标：当前撤销栈深度。 */
    val cursor: Int get() = undo.size

    /** 总深度：撤销栈与重做栈条目数之和。 */
    val depth: Int get() = undo.size + redo.size

    /**
     * 取当前栈位快照的只读副本；供上层观察与单测核对，外部改不动内部栈。
     *
     * @return 含双栈副本、游标与总深度的快照。
     */
    fun snapshot(): UndoStackSnapshot =
        UndoStackSnapshot(undo = undo.toList(), redo = redo.toList(), cursor = cursor, depth = depth)
}

/**
 * 撤销 / 重做结论（sealed 六分支；每个边界态都带非空原因码或条目，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽六分支，不允许把任一结论读成默认空栈或空占位。每一分支都回带流转后的
 * [model]；拒绝态回带拒绝前的原样模型。
 */
sealed class UndoStackState {

    /** 流转后的不可变模型；拒绝态与拒绝前一致。 */
    abstract val model: UndoStackModel

    /**
     * 空闲态：撤销栈与重做栈皆空，尚无任何可流转记录。
     *
     * @param model 空模型。
     */
    data class Idle(override val model: UndoStackModel) : UndoStackState()

    /**
     * 已入栈态：新条目压入撤销栈，未并入既有条目；重做栈已清空。
     *
     * @param model 入栈后的模型。
     * @param entry 本次新入栈条目。
     */
    data class Pushed(
        override val model: UndoStackModel,
        val entry: UndoStackEntry,
    ) : UndoStackState()

    /**
     * 已合并态：与栈顶同笔画、时间差在合并窗口内，并入栈顶；栈深不变，重做栈已清空。
     *
     * @param model 合并后的模型。
     * @param mergedSeq 被并入条目的序号（合并沿用，不消耗新序号）。
     * @param entry 合并后的栈顶条目（时间戳更新为最新一次）。
     */
    data class Merged(
        override val model: UndoStackModel,
        val mergedSeq: Long,
        val entry: UndoStackEntry,
    ) : UndoStackState()

    /**
     * 已撤销态：撤销栈顶搬到重做栈；游标后退一步。
     *
     * @param model 撤销后的模型。
     * @param movedToRedo 本次搬到重做栈顶的条目。
     */
    data class Undone(
        override val model: UndoStackModel,
        val movedToRedo: UndoStackEntry,
    ) : UndoStackState()

    /**
     * 已重做态：重做栈顶搬回撤销栈；游标前进一步。
     *
     * @param model 重做后的模型。
     * @param movedToUndo 本次搬回撤销栈顶的条目。
     */
    data class Redone(
        override val model: UndoStackModel,
        val movedToUndo: UndoStackEntry,
    ) : UndoStackState()

    /**
     * 拒绝态：容量为零 / 标识空 / 窗口非法 / 无可用撤销 / 无可用重做；[detail] 非空带定位说明，
     * 模型保持不变，不静默降级。
     *
     * @param model 拒绝前的原样模型。
     * @param reason 拒绝原因码，见 [UndoRejectReason]。
     * @param detail 非空定位说明，带当前深度或非法入参内容。
     */
    data class Rejected(
        override val model: UndoStackModel,
        val reason: UndoRejectReason,
        val detail: String,
    ) : UndoStackState()
}
