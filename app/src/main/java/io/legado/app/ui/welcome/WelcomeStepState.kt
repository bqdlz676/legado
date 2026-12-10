package io.legado.app.ui.welcome

/**
 * 首次启动引导步骤状态机模型（纯 Kotlin，不接 Compose、不碰平台类型、不做 IO）。
 *
 * 为什么存在：首次启动的引导按固定步骤逐屏推进——完成当前步进下一步，末步完成即整段
 * 收尾；用户可跳过某一步，跳过的步后置为已完成并继续推进。本件把「在途 / 已收尾 / 拒绝」
 * 三种出口与事件、留痕形状钉成 sealed 分支，消费方按态穷尽，禁 null 兜底、禁静默降级；
 * 分流规则与边界闸门见 [WelcomeStepResolver]。
 *
 * 〔分工〕本件只定义状态形状、事件与留痕口径；推进 / 跳过 / 收尾的归约规则归
 * [WelcomeStepResolver]。启动动画编排见 [SplashChoreography]，二者分域、互不引用。
 */

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/** 引导步骤状态机拒绝原因码：与拒绝闸门一一对应，供上层按码提示，不靠匹配字符串猜状态。 */
enum class WelcomeStepRejectReason {

    /** 步骤总数非正：总数 ≤0 时没有可推进的步，入口即拒，不静默钳成单步。 */
    STEP_COUNT_ZERO,

    /** 当前步骤索引为负：索引方向无定义，不回绕到末步。 */
    STEP_INDEX_NEGATIVE,

    /** 索引越过末步：当前索引 ≥ 步骤总数，没有对应步骤。 */
    STEP_INDEX_OUT_OF_RANGE,

    /** 事件指向的步与当前步不一致：只能对当前在途步提交完成 / 跳过，不能隔步操作。 */
    EVENT_INDEX_MISMATCH,

    /** 结课标记已存在：整段引导已收尾，后续事件不再归约，不重开流程。 */
    ALREADY_FINISHED,
}

// ─────────────────────────── 留痕动作 ───────────────────────────

/** 本轮归约留痕动作：记录这一步状态迁移做了什么，供调用方审计与回放，不读时钟、不用随机数。 */
enum class WelcomeStepAction {

    /** 初始态：流程刚起，尚未收到推进事件。 */
    INITIAL,

    /** 完成当前步后推进到下一步。 */
    ADVANCED,

    /** 跳过当前步，该步置为已完成后推进到下一步。 */
    SKIPPED,

    /** 末步完成 / 跳过，整段引导收尾。 */
    FINISHED,

    /** 重复提交同一批已完成步：幂等吸收，不重复计数、不改写既有留痕。 */
    DUPLICATE,

    /** 闸门拒绝：本轮事件未产出有效步骤快照。 */
    REJECTED,
}

/**
 * 单次迁移留痕：只记本轮这一次归约，不累积历史队列（累积态由调用方持有）。
 *
 * @property action 本轮动作码，见 [WelcomeStepAction]。
 * @property fromIndex 迁移前所在步骤索引。
 * @property toIndex 迁移后所在步骤索引；收尾态取哨兵值 [WelcomeStepState.Finished.currentIndex]。
 * @property note 可展示的留痕说明，带上本轮输入或拒绝原因。
 */
data class WelcomeStepTrace(
    val action: WelcomeStepAction,
    val fromIndex: Int,
    val toIndex: Int,
    val note: String,
)

// ─────────────────────────── 状态出口 ───────────────────────────

/** 引导步骤状态机三态（调用方按分支穷尽，禁 null 兜底、禁静默降级）。 */
sealed interface WelcomeStepState {

    /** 当前在途步骤索引；收尾态为哨兵值等于 [totalSteps]，拒绝态回带非法输入索引。 */
    val currentIndex: Int

    /** 引导步骤总数（非正输入走 [WelcomeStepRejectReason.STEP_COUNT_ZERO]）。 */
    val totalSteps: Int

    /** 本轮归约留痕。 */
    val trace: WelcomeStepTrace

    /**
     * 在途：流程尚未收尾，当前停在 [currentIndex]。
     *
     * @property completed 已完成（含被跳过）的步骤索引集合，按确定序追加。
     * @property skipped 被用户跳过的步骤索引集合；这些步同时记入 [completed]。
     */
    data class Active(
        override val currentIndex: Int,
        override val totalSteps: Int,
        val completed: List<Int>,
        val skipped: List<Int>,
        override val trace: WelcomeStepTrace,
    ) : WelcomeStepState

    /**
     * 已收尾：末步完成或跳过后整段引导结束；[currentIndex] 为哨兵值 = [totalSteps]，
     * 后续事件走 [WelcomeStepRejectReason.ALREADY_FINISHED]，不重开流程。
     *
     * @property completed 全部已完成（含被跳过）的步骤索引集合。
     * @property skipped 被用户跳过的步骤索引集合。
     */
    data class Finished(
        override val currentIndex: Int,
        override val totalSteps: Int,
        val completed: List<Int>,
        val skipped: List<Int>,
        override val trace: WelcomeStepTrace,
    ) : WelcomeStepState

    /**
     * 拒绝：总数非正 / 索引负 / 索引越界 / 隔步操作 / 已收尾，未产出有效步骤快照。
     *
     * @property reason 拒绝原因码。
     * @property detail 可展示的拒绝说明，带上非法输入或事件信息。
     */
    data class Rejected(
        override val currentIndex: Int,
        override val totalSteps: Int,
        val reason: WelcomeStepRejectReason,
        val detail: String,
        override val trace: WelcomeStepTrace,
    ) : WelcomeStepState
}

// ─────────────────────────── 事件 ───────────────────────────

/** 引导步骤状态机事件：提交一次对当前在途步的完成或跳过动作。 */
sealed interface WelcomeStepEvent {

    /**
     * 完成指定步：把 [stepIndex] 记入已完成，按序推进；末步完成即收尾。
     *
     * @property stepIndex 被完成的步骤索引；必须等于当前在途索引，越界 / 隔步走拒绝分支。
     */
    data class Complete(
        val stepIndex: Int,
    ) : WelcomeStepEvent

    /**
     * 跳过指定步：该步后置为已完成并记入跳过集合，继续推进；末步跳过即收尾。
     *
     * @property stepIndex 被跳过的步骤索引；必须等于当前在途索引，越界 / 隔步走拒绝分支。
     */
    data class Skip(
        val stepIndex: Int,
    ) : WelcomeStepEvent
}
