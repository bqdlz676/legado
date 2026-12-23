package io.legado.app.core.dispatch

/**
 * 运行时优先级调度器（纯 JVM：零线程、零时钟、零 Android 依赖，确定性状态迁移）。
 *
 * 为什么归 core：阅读/首帧、可见 3D、后台预下载三档让路规则与后台串行化都是纯状态规则，
 * 可在纯 JVM 下单测；真正的协程派发 / 线程池归接线层，本件只产出「下一步该跑谁 / 让路」的决策。
 *
 * 〔优先级口径〕[WorkPriority.READING] 阅读与首帧最高 → [WorkPriority.SCENE_3D] 可见 3D 次之 →
 * [WorkPriority.BACKGROUND] 后台预下载最低；转场让路是附加语义，不新增第四档，只在决策时压后台一档。
 *
 * 〔串行化口径〕后台同一时刻只跑一个任务，[BackgroundKind.DOWNLOAD] 与 [BackgroundKind.EXTRACT]
 * 两类天然互斥；在跑后台任务由 [activeBackgroundId] 占槽，跑完调用 [completeBackground] 释放。
 */
class WorkPriorityScheduler {

    private val queues: Map<WorkPriority, MutableList<WorkTask>> =
        WorkPriority.entries.associateWith { mutableListOf() }

    private val pausedIds: MutableSet<String> = mutableSetOf()

    private var activeBackgroundId: String? = null

    /** 在跑后台任务对象；冻结退回队首与异常释放槽时按 id 对账，避免工作丢失。 */
    private var activeBackgroundTask: WorkTask? = null

    /** fail-safe 冻结标志：冻结期间后台一律让路，阅读 / 首帧 / 可见 3D 照常执行。 */
    private var frozen: Boolean = false

    private val internalCounters: Map<WorkPriority, Counters> =
        WorkPriority.entries.associateWith { Counters() }

    /** 最近一次让路原因（最近一次为执行决策时为 null）。 */
    var lastYieldReason: YieldReason? = null
        private set

    /** 最近一次被执行任务的优先级（从未执行过为 null）。 */
    var lastExecutedPriority: WorkPriority? = null
        private set

    /** 当前在跑后台任务 id（无在跑后台为 null）；供观测与接线层对账。 */
    fun activeBackground(): String? = activeBackgroundId

    /** 每档优先级的执行 / 让路计数（返回只读快照，计数在决策时由本件自增）。 */
    fun counters(): Map<WorkPriority, Counters> =
        internalCounters.mapValues { it.value.copy() }

    /**
     * 入队；同 id 重复入队先移出旧条目再追加（去重覆盖，不堆叠）。
     * 非后台档位的 [WorkTask.backgroundKind] 归一为 null，避免语义串档。
     */
    fun enqueue(task: WorkTask) {
        cancel(task.id)
        val normalized = if (task.priority == WorkPriority.BACKGROUND) {
            task
        } else {
            task.copy(backgroundKind = null)
        }
        queues.getValue(normalized.priority).add(normalized)
    }

    /** 暂停：任务保留在队列中、不被选中；恢复后回到原序。id 不存在时幂等。 */
    fun pause(id: String) {
        pausedIds.add(id)
    }

    /** 恢复：解除暂停标记；列表位置不变，原序保留。id 不存在时幂等。 */
    fun resume(id: String) {
        pausedIds.remove(id)
    }

    /** 取消：按 id 移出队列，并解除暂停标记与在跑后台槽标记。 */
    fun cancel(id: String) {
        pausedIds.remove(id)
        if (activeBackgroundId == id) {
            activeBackgroundId = null
            activeBackgroundTask = null
        }
        queues.values.forEach { list -> list.removeAll { it.id == id } }
    }

    /** 后台任务跑完：释放串行槽；id 与当前在跑不符时幂等，不改槽。 */
    fun completeBackground(id: String) {
        if (activeBackgroundId == id) {
            activeBackgroundId = null
            activeBackgroundTask = null
        }
    }

    /**
     * fail-safe：调度异常时立即冻结后台（保前台）。
     *
     * 做三件事：置冻结标志；在跑后台任务退回队首（保留在队列、不丢工作）并释放串行槽；
     * 队列条目与既有暂停标记一律不动。冻结期间 [decide] 只服务阅读 / 首帧 / 可见 3D，
     * 后台一律 Yield [YieldReason.BACKGROUND_FROZEN]。
     *
     * 为什么：调度器自身异常时先切断后台对前台资源的挤占，而不是继续派发可能失序的后台任务；
     * 冻结不阻塞阅读与 3D，故「保前台」。重复调用幂等。
     */
    fun freezeBackgroundOnSchedulerFault() {
        frozen = true
        activeBackgroundTask?.let { task ->
            queues.getValue(WorkPriority.BACKGROUND).add(0, task)
        }
        activeBackgroundId = null
        activeBackgroundTask = null
    }

    /**
     * 解除冻结：恢复后台调度。
     *
     * 冻结只影响放行，不改动任务暂停态：被冻结前已暂停的任务解冻后仍处暂停，待逐条 [resume]。
     * 重复调用幂等；解冻不自动恢复在跑槽，下一拍由 [decide] 按规则重新选中。
     */
    fun unfreezeBackground() {
        frozen = false
    }

    /** 某档当前队列快照（id 序，含暂停条目）；供观测与断言。 */
    fun snapshot(priority: WorkPriority): List<String> =
        queues.getValue(priority).map { it.id }

    /**
     * 决策：依据运行时状态快照返回下一步执行任务，或「让路无动作」。
     *
     * 规则顺序：阅读 / 首帧未有结论 → 3D 与后台一律让路；3D 不可见停绘（不产出绘制帧动作）；
     * 转场 / 翻页期间后台让路；fail-safe 冻结期间后台一律让路；后台闸口（WiFi / 充电 / 空闲）
     * 未全满足时让路；后台串行槽被占则新后台让路；其余按优先级取队首未暂停任务。
     * 闸口与冻结只压后台，阅读 / 首帧 / 可见 3D 不受影响。
     */
    fun decide(state: RuntimeState): Decision {
        // 1. 阅读 / 首帧未有结论：最高档未消化前，3D 与后台一律让路。
        if (state.inReading || state.firstFramePending) {
            val reading = firstEligible(WorkPriority.READING)
            return if (reading != null) {
                execute(reading)
            } else {
                yield(YieldReason.READING_OCCUPIED, tierWithPendingBehind(WorkPriority.READING))
            }
        }

        // 2. 阅读队列残留：阅读档仍优先于 3D 与后台。
        firstEligible(WorkPriority.READING)?.let { return execute(it) }

        // 3. 3D：可见则绘制优先于后台；不可见停绘——不产出绘制帧动作，场景任务留队，
        //    本拍只继续评估后台（不可见不把后台一并压住）。
        val scenePending = queues.getValue(WorkPriority.SCENE_3D).isNotEmpty()
        if (state.scene3dVisible) {
            firstEligible(WorkPriority.SCENE_3D)?.let { return execute(it) }
        }

        // 4. 后台：冻结期间一律让路；转场 / 翻页期间让路；三闸未全满足让路；串行槽占用让路；
        //    否则取队首未暂停任务。闸口与冻结只压后台，不影响前台。
        val backgroundQueue = queues.getValue(WorkPriority.BACKGROUND)
        if (frozen && backgroundQueue.isNotEmpty()) {
            return yield(YieldReason.BACKGROUND_FROZEN, WorkPriority.BACKGROUND)
        }
        if (state.transitionActive && backgroundQueue.isNotEmpty()) {
            return yield(YieldReason.TRANSITION_YIELD, WorkPriority.BACKGROUND)
        }
        if ((!state.onWifi || !state.charging || !state.idle) && backgroundQueue.isNotEmpty()) {
            return yield(YieldReason.BACKGROUND_GATED, WorkPriority.BACKGROUND)
        }
        if (activeBackgroundId != null) {
            return yield(YieldReason.BACKGROUND_BUSY, WorkPriority.BACKGROUND)
        }
        val background = firstEligible(WorkPriority.BACKGROUND)
        if (background != null) {
            activeBackgroundId = background.id
            activeBackgroundTask = background
            return execute(background)
        }
        // 无可执行后台：不可见且场景有积压记停绘；后台全暂停记暂停；其余记空队列。
        return when {
            !state.scene3dVisible && scenePending ->
                yield(YieldReason.SCENE_HIDDEN, WorkPriority.SCENE_3D)
            backgroundQueue.isNotEmpty() ->
                yield(YieldReason.PAUSED, WorkPriority.BACKGROUND)
            else ->
                yield(YieldReason.QUEUE_EMPTY, WorkPriority.BACKGROUND)
        }
    }

    /** 取某档队首未暂停任务；全暂停或队列为空时返回 null。 */
    private fun firstEligible(priority: WorkPriority): WorkTask? =
        queues.getValue(priority).firstOrNull { it.id !in pausedIds }

    /** 高于 [above] 的档位中，谁仍有排队任务；都没有时落到后台档计数。 */
    private fun tierWithPendingBehind(above: WorkPriority): WorkPriority {
        if (above == WorkPriority.READING &&
            queues.getValue(WorkPriority.SCENE_3D).isNotEmpty()
        ) {
            return WorkPriority.SCENE_3D
        }
        return WorkPriority.BACKGROUND
    }

    private fun execute(task: WorkTask): Decision {
        // 执行即出队（按 id 移除）：同一任务不会在下一拍被重复放行，后台任务跑完才能轮到下一条。
        queues.getValue(task.priority).removeAll { it.id == task.id }
        internalCounters.getValue(task.priority).executed++
        lastYieldReason = null
        lastExecutedPriority = task.priority
        return Decision.Execute(task, reasonFor(task.priority))
    }

    private fun yield(reason: YieldReason, tier: WorkPriority): Decision {
        internalCounters.getValue(tier).yielded++
        lastYieldReason = reason
        lastExecutedPriority = null
        return Decision.Yield(reason)
    }

    private fun reasonFor(priority: WorkPriority): DecisionReason = when (priority) {
        WorkPriority.READING -> DecisionReason.EXECUTE_READING
        WorkPriority.SCENE_3D -> DecisionReason.EXECUTE_SCENE
        WorkPriority.BACKGROUND -> DecisionReason.EXECUTE_BACKGROUND
    }
}

/**
 * 任务优先级三档（转场让路为附加语义，不单列档位）。
 */
enum class WorkPriority {
    /** 阅读界面 / 首帧阶段，最高。 */
    READING,

    /** 当前可见 3D 页面，次之。 */
    SCENE_3D,

    /** 后台预下载 / 解压，最低。 */
    BACKGROUND,
}

/**
 * 后台任务两类；两类在后台串行槽内天然互斥，不得并行。
 */
enum class BackgroundKind {
    /** 预下载。 */
    DOWNLOAD,

    /** 后台解压。 */
    EXTRACT,
}

/**
 * 一条待调度任务（不可变）。
 *
 * @param id 稳定标识；取消 / 暂停 / 恢复 / 完成均按 id 关联。
 * @param priority 优先级档位。
 * @param backgroundKind 后台任务类型；非后台档位由调度器归一为 null。
 * @param payload 透传负载（语义归接线层，core 不解析）。
 */
data class WorkTask(
    val id: String,
    val priority: WorkPriority,
    val backgroundKind: BackgroundKind? = null,
    val payload: String = "",
)

/**
 * 运行时状态快照（不可变；由调用方按节拍传入，本件不读时钟）。
 *
 * @param inReading 是否处于阅读态。
 * @param firstFramePending 首帧是否未有结论（未结论前最高档持续占位）。
 * @param transitionActive 是否处于转场 / 翻页期间。
 * @param scene3dVisible 当前 3D 页面是否可见；不可见时停绘，不产出绘制帧动作。
 * @param onWifi 是否处于 WiFi 环境；后台闸口之一，仅压后台，默认 true 兼容既有状态。
 * @param charging 是否处于充电态；后台闸口之一，仅压后台，默认 true 兼容既有状态。
 * @param idle 设备是否处于空闲；后台闸口之一，仅压后台，默认 true 兼容既有状态。
 */
data class RuntimeState(
    val inReading: Boolean = false,
    val firstFramePending: Boolean = false,
    val transitionActive: Boolean = false,
    val scene3dVisible: Boolean = false,
    val onWifi: Boolean = true,
    val charging: Boolean = true,
    val idle: Boolean = true,
)

/**
 * 调度决策（不可变）：要么放行一条任务，要么让路无动作。
 */
sealed class Decision {

    /** 放行：执行 [task]，[reason] 标注执行所属档位。 */
    data class Execute(
        val task: WorkTask,
        val reason: DecisionReason,
    ) : Decision()

    /** 让路：本拍无动作，[reason] 标注让路原因。 */
    data class Yield(
        val reason: YieldReason,
    ) : Decision()
}

/** 执行决策原因（与三档一一对应）。 */
enum class DecisionReason {
    EXECUTE_READING,
    EXECUTE_SCENE,
    EXECUTE_BACKGROUND,
}

/** 让路决策原因。 */
enum class YieldReason {
    /** 阅读 / 首帧未结论，3D 与后台让路。 */
    READING_OCCUPIED,

    /** 3D 页面不可见，停绘不产出帧。 */
    SCENE_HIDDEN,

    /** 转场 / 翻页期间后台让路。 */
    TRANSITION_YIELD,

    /** 后台串行槽被占，新后台任务让路。 */
    BACKGROUND_BUSY,

    /** 队列无可执行任务。 */
    QUEUE_EMPTY,

    /** 队首任务处于暂停状态，本拍不执行。 */
    PAUSED,

    /** 后台闸口未全满足（非 WiFi / 未充电 / 非空闲），后台让路；前台阅读与 3D 不受影响。 */
    BACKGROUND_GATED,

    /** fail-safe 冻结期间后台一律让路；阅读 / 首帧 / 可见 3D 照常执行，保前台。 */
    BACKGROUND_FROZEN,
}

/**
 * 单档优先级计数（执行 / 让路次数）。
 */
data class Counters(
    var executed: Int = 0,
    var yielded: Int = 0,
)
