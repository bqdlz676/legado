package io.legado.app.core.shelf

/**
 * 书架批量操作类型封闭枚举：多选集合上可发起的四类动作。
 *
 * 为什么归 core：动作词汇表是零平台依赖的纯口径，接入层把手势翻译成枚举值，内核只做状态迁移；
 * 与 `core/.../batch/BatchImpactEstimator.BatchOperation` 的词汇表归并裁决见交付报告冲突矩阵。
 */
enum class ShelfBatchOp {

    /** 移入指定分组；需携带目标分组键（见 [ShelfBatchState.AwaitingConfirm.targetGroup]）。 */
    MOVE_TO_GROUP,

    /** 移出当前分组；不携带目标分组。 */
    REMOVE_FROM_GROUP,

    /** 批量标记已读；不改分组归属。 */
    MARK_READ,

    /** 删除书籍及其批注 / 书签 / 阅读统计；必须二次确认，未确认不得进入执行。 */
    DELETE,
}

/**
 * 批量迁移显式拒绝原因码封闭集合：合法边界输入被挡回，记忆仍可信；文案细节进各状态 `detail`。
 *
 * 为什么用枚举码而不是自由文案：拒绝分支要被接入层逐字对账 / 埋点 / 单测断言，文案可改，
 * 原因码必须稳定；码本身不散落魔法字符串。
 */
enum class ShelfBatchRejectReason {

    /** 目标书 id 为空白串；入口即拒收，不进选择集。 */
    BLANK_BOOK_ID,

    /** 目标书不在当前书架书目内；显式拒收，不静默忽略。 */
    UNKNOWN_BOOK_ID,

    /** 空选择发起批量操作；空集不是可执行批次。 */
    EMPTY_SELECTION,

    /** 移入分组缺目标分组键；空白分组键拒收。 */
    BLANK_TARGET_GROUP,

    /** 待确认 / 执行 / 结果等锁定态上再改选择；选择在进入待确认后锁定。 */
    SELECTION_LOCKED,

    /** 未处于待确认态却收到确认；确认只对 [ShelfBatchState.AwaitingConfirm] 生效。 */
    CONFIRM_NOT_PENDING,

    /** 未处于待确认态却收到取消；取消只回退待确认态。 */
    CANCEL_NOT_PENDING,
}

/**
 * 批量迁移内部失败原因码：不变量被破坏、状态不可修复时落 [ShelfBatchState.Failed]，
 * 不允许用 null / 默认值兜底绕过。
 */
enum class ShelfBatchFailureReason {

    /** 选择集 / 回执与当前书目不一致，不变量失守；状态不可修复，需上层复位。 */
    STATE_CORRUPT,

    /** 同批次已结算后又回填不一致回执；幂等只放行逐位相同的重复回执。 */
    BATCH_ALREADY_SETTLED,

    /** reducer 收到无法识别的事件变体（sealed 穷尽性失守）。 */
    UNKNOWN_EVENT,
}

/**
 * 单条失败记录：书 id 与失败原因逐条成对；失败不许静默吞掉，也不许只给一个汇总原因。
 *
 * @param id 失败书籍的稳定标识（口径同 [ShelfBookEntry.id]）
 * @param reason 失败原因（不含平台异常类型，保持纯 JVM 可复述）
 */
data class ShelfBatchFailure(
    val id: String,
    val reason: String,
)

/**
 * 执行回执（接入层回填）：成功 id 清单 + 逐条失败清单；两清单互补覆盖整批选择。
 *
 * 为什么回执由事件带入而不是 reducer 内模拟：core 不做实际写入，执行结果来自接线层
 * （DAO / 端口），reducer 只负责把回执翻译成结果态；本类型不持有平台类型，纯 JVM 可测。
 *
 * @param successes 执行成功的书籍 id 清单（快照副本，顺序由 reducer 归一）
 * @param failures 逐条失败清单；空清单表示整批成功
 */
data class ShelfBatchReport(
    val successes: List<String>,
    val failures: List<ShelfBatchFailure>,
)

/**
 * 书架批量操作状态封闭集合（不可变快照；一切迁移只走 [ShelfBatchMachine.reduce]）。
 *
 * 〔分工〕本件只描述「多选 → 待确认 → 执行 → 回执」的批量操作生命周期；单本书籍的
 * 选中集合归 [ShelfState.selectedIds]，分组折叠归 [ShelfGroupFoldState]，预估计数归
 * `core/.../batch/BatchImpactEstimator`，互不引用私有符号。
 *
 * 〔不可变承诺〕各状态持有的集合一律为快照副本：外部改原始 Set / List 不影响状态内集合，
 * 也不允许在状态上就地增删；派生新态由 reducer 返回新实例。
 *
 * 〔边界口径〕空选择、未知条目、超量、回执覆盖不全等边界均显式成态并带原因；不返回 null、
 * 不造空白壳、不静默降级。
 */
sealed interface ShelfBatchState {

    /** 未选择：首帧空态，无选中集合；不造 null / 空白壳。 */
    data object Idle : ShelfBatchState

    /**
     * 选择中：用户正在多选，尚未发起操作。
     *
     * @param selectedIds 当前选中书籍 id 快照；必为非空集合，空集回落 [Idle]
     */
    data class Selecting(val selectedIds: Set<String>) : ShelfBatchState

    /**
     * 待确认：操作类型已选定，等待二次确认；删除未确认不得进入执行。
     *
     * @param selectedIds 本批选中书籍 id 快照
     * @param op 待确认的操作类型
     * @param targetGroup 移入分组的目标分组键；非移入动作为 null
     */
    data class AwaitingConfirm(
        val selectedIds: Set<String>,
        val op: ShelfBatchOp,
        val targetGroup: String?,
    ) : ShelfBatchState

    /**
     * 执行中：已确认，等待接入层回填回执；选择集在此态锁定。
     *
     * @param selectedIds 本批选中书籍 id 快照
     * @param op 已确认的操作类型
     * @param targetGroup 移入分组的目标分组键；非移入动作为 null
     * @param batchKey 批次确定性键，用于重复回执幂等判定（口径见 [ShelfBatchMachine.batchKey]）
     */
    data class Executing(
        val selectedIds: Set<String>,
        val op: ShelfBatchOp,
        val targetGroup: String?,
        val batchKey: String,
    ) : ShelfBatchState

    /**
     * 部分失败：整批执行完毕，成功与失败并存；失败逐条带原因。
     *
     * @param successes 成功书籍 id 清单（快照，按 id 稳定序）
     * @param failures 逐条失败清单（快照，按 id 稳定序）
     * @param op 本批操作类型
     * @param batchKey 批次确定性键
     */
    data class PartiallyFailed(
        val successes: List<String>,
        val failures: List<ShelfBatchFailure>,
        val op: ShelfBatchOp,
        val batchKey: String,
    ) : ShelfBatchState

    /**
     * 全部完成：整批回执无失败条目；选择集在结果态不再保留（移动分组后选择清空）。
     *
     * @param successes 成功书籍 id 清单（快照，按 id 稳定序）
     * @param op 本批操作类型
     * @param batchKey 批次确定性键
     */
    data class Completed(
        val successes: List<String>,
        val op: ShelfBatchOp,
        val batchKey: String,
    ) : ShelfBatchState

    /**
     * 超量拒绝：拟选 / 拟执行条目超过 [ShelfBatchMachine.MAX_BATCH_SIZE]，整批拒收；
     * 不截断、不收编一部分，选择记忆回退到拒绝前快照。
     *
     * @param attemptedCount 被拒批次的拟选条目数
     * @param limit 当前允许的单批上限（锚定 reducer 常量）
     * @param reason 拒收细节，点名越界维度与数值
     * @param previous 拒绝前状态快照；拒绝发生在首帧前时为 null
     */
    data class OverLimitRejected(
        val attemptedCount: Int,
        val limit: Int,
        val reason: String,
        val previous: ShelfBatchState?,
    ) : ShelfBatchState

    /**
     * 显式拒绝：未知条目 / 空白 id / 空选择 / 锁定态误操作等合法边界输入被挡回；
     * 不静默忽略、不回退默认态。
     *
     * @param reason 拒绝原因码
     * @param detail 人类可读的拒收细节，供提示与单测逐字断言
     * @param previous 拒绝前状态快照；拒绝发生在首帧前时为 null
     */
    data class Rejected(
        val reason: ShelfBatchRejectReason,
        val detail: String,
        val previous: ShelfBatchState?,
    ) : ShelfBatchState

    /**
     * 失败态：内部不变量被破坏、状态不可修复；后续事件不得在本态上继续推结论，需上层复位。
     *
     * 为什么不与 [Rejected] 合并：拒绝是合法边界输入被挡回，记忆仍可信；失败是内核自校验
     * 失守，需要上层复位后重新选择，二者处置路径不同。
     *
     * @param reason 失败原因码
     * @param message 失败细节（不含平台异常类型，保持纯 JVM 可复述）
     */
    data class Failed(
        val reason: ShelfBatchFailureReason,
        val message: String,
    ) : ShelfBatchState
}

/**
 * 书架批量操作事件封闭集合；reducer 只认本集合，视觉 / 接入层不得就地改状态。
 *
 * 事件命名对齐既有 [ShelfAction] 体例（`core/.../shelf/ShelfReducer.kt:9-39`）：
 * 事件携带必要参数，不持有平台类型；书籍 id 为稳定字符串（口径同 [ShelfBookEntry.id]）。
 */
sealed interface ShelfBatchEvent {

    /** 逐项勾选 / 取消勾选一本书；未知 / 空白 id 落 [ShelfBatchState.Rejected]。 */
    data class ToggleSelect(val id: String) : ShelfBatchEvent

    /** 全选：候选书目整体进入选择集；候选超上限落 [ShelfBatchState.OverLimitRejected]。 */
    data class SelectAll(val availableIds: Set<String>) : ShelfBatchEvent

    /** 反选：当前候选书目里未选中的进入选择集、已选中的移出；跨组选择合法。 */
    data class InvertSelection(val availableIds: Set<String>) : ShelfBatchEvent

    /**
     * 发起批量操作：选择集进入待确认；删除须再经 [Confirm] 才进执行。
     *
     * @param op 操作类型
     * @param targetGroup 移入分组的目标分组键；非移入动作传 null
     */
    data class RequestOp(
        val op: ShelfBatchOp,
        val targetGroup: String? = null,
    ) : ShelfBatchEvent

    /** 二次确认：仅待确认态受理；确认后进入执行中。 */
    data object Confirm : ShelfBatchEvent

    /** 取消待确认：保留原选择集回到选择中；不在待确认态落 [ShelfBatchState.Rejected]。 */
    data object Cancel : ShelfBatchEvent

    /** 接入层回填执行回执；仅执行中态受理，重复同批次相同回执幂等。 */
    data class SubmitReport(val report: ShelfBatchReport) : ShelfBatchEvent

    /** 复位：任意状态回首帧未选择态。 */
    data object Reset : ShelfBatchEvent
}
