package io.legado.app.core.host.detailstage

/**
 * 阅读详情页阶段机契约：纯 JVM ViewState，不碰 Compose、不碰文件、不取系统钟。
 * 时间一律由事件入参 `nowMs: Long` 带入；本包与其他 host 子目录互不 import。
 *
 * 迁移主线：Idle → Loading → Ready / Degraded / Empty / Failed，
 * Failed 之后按退避毫秒等待，到点才可 Retry 回到 Loading。
 */

/** 宿主显式四态：Ready / Degraded / Empty / Failed；Failed 自带原因，不使用 null 兜底。 */
sealed interface DetailstageStage {

    /** 数据完整、无降级标记，可正常渲染详情页。 */
    data object Ready : DetailstageStage

    /** 数据可用但带降级痕迹（曾被钳制 / 弱网补全），渲染时给出弱化提示。 */
    data object Degraded : DetailstageStage

    /** 尚无任何可渲染内容（初始态或空结果）。 */
    data object Empty : DetailstageStage

    /** 不可恢复的失败态；[reason] 为非空失败描述。 */
    data class Failed(val reason: String) : DetailstageStage
}

/** 内部相位：尚未发起加载 Idle，请求在途 Loading；与四态正交。 */
enum class StagePhase {
    /** 未发起过加载，或加载已收口。 */
    Idle,

    /** 请求在途，等待收口事件。 */
    Loading,
}

/**
 * 阶段机快照（不可变，外部只读）。
 *
 * @property phase 当前内部相位。
 * @property stage 当前显式四态。
 * @property retryCount 已累计失败重试次数（判据①）。
 * @property backoffMs 最近一次失败对应的退避毫秒（判据②）。
 * @property nextRetryAtMs 最早允许重试的时间戳；未处于失败态时为 0。
 */
data class StageSnapshot(
    val phase: StagePhase,
    val stage: DetailstageStage,
    val retryCount: Int,
    val backoffMs: Long,
    val nextRetryAtMs: Long,
)

/** 事件封闭集合：发起加载、成功收口、空结果、失败、重试、复位；迁移收口在 [DetailstageHost]。 */
sealed interface DetailstageEvent {

    /** 发起一次加载；[nowMs] 为调用方时钟读数。 */
    data class StartLoad(val nowMs: Long) : DetailstageEvent

    /** 加载成功收口；[degraded] 为 true 时进入 Degraded（判据⑥）。 */
    data class Succeed(val nowMs: Long, val degraded: Boolean) : DetailstageEvent

    /** 加载收口为空结果，进入 Empty。 */
    data class SucceedEmpty(val nowMs: Long) : DetailstageEvent

    /** 加载失败；[reason] 非空描述，[nowMs] 用于计算退避截止时刻。 */
    data class Fail(val nowMs: Long, val reason: String) : DetailstageEvent

    /** 到点重试；未到退避截止时刻则事件被挡回。 */
    data class Retry(val nowMs: Long) : DetailstageEvent

    /** 复位到初始 Idle / Empty。 */
    data object Reset : DetailstageEvent
}

/** 处置标记：常规 / 降级 / 拒入 / 重试 / 非法输入。 */
enum class DetailstageMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 成功收口但带降级痕迹。 */
    DEGRADED,

    /** 事件被挡回（退避未到 / Failed 态拒绝加载）。 */
    REJECTED,

    /** 一次到点重试被接受。 */
    RETRIED,

    /** 内部不变量失守，进 Failed。 */
    INVALID,
}
