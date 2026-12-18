package io.legado.app.core.scheduler

/**
 * PERF-SCHED-01 单一调度器 · 类型与快照（纯 JVM 内核，零 Android 依赖）。
 *
 * 规格回源：落文3.0-总规格 §6.0 PERF-SCHED-01——阅读首帧 > 当前可见 3D > 后台预下载；
 * 不可见页面停绘；后台下载/解压串行化且只在 WiFi/充电/空闲跑，翻页/转场暂停；
 * 调度异常时 kill switch 暂停后台任务保前台。
 *
 * 本件只定义类型与不可变快照；放行/暂停判定归 [SchedPolicy]，任务状态机归 [SchedTask]，
 * 串行槽与一轮评估归 [SchedKernel]。
 */

/** 任务类型；[priority] 大者先占资源，枚举顺序即规格优先级链。 */
enum class TaskKind(
    val priority: Int,
    val label: String,
) {
    /** 阅读首帧：前台最关键，任何阶段都不让路。 */
    READER_FIRST_FRAME(100, "阅读首帧"),

    /** 当前可见 3D：仅在 3D 可见阶段绘，优先级次于首帧、高于后台。 */
    VISIBLE_3D(80, "当前可见3D"),

    /** 后台预下载：后台重活，受网络/充电/空闲与前台阶段约束。 */
    BG_PRELOAD(50, "后台预下载"),

    /** 后台解压：下载落地后的收尾重活，后台最低档。 */
    BG_UNZIP(30, "后台解压"),
    ;

    /** 是否后台重活：仅后台两类受串行槽与环境门禁约束。 */
    val isBackground: Boolean
        get() = this == BG_PRELOAD || this == BG_UNZIP
}

/** 前台所处阶段（调度决策的第一输入）。 */
enum class ForegroundPhase {
    /** 启动首帧：后台全部让路。 */
    LAUNCH_FIRST_FRAME,

    /** 翻页过程中：后台下载/解压暂停。 */
    PAGE_TURN,

    /** 页面/视图转场过程中：后台下载/解压暂停。 */
    TRANSITION,

    /** 阅读稳态：后台在环境满足时可跑。 */
    READ_STEADY,

    /** 3D 可见：3D 绘，后台次之。 */
    THREE_D_VISIBLE,

    /** 3D 不可见：停绘，后台亦不借此时机抢资源。 */
    THREE_D_INVISIBLE,
}

/** 网络档；NONE = 断网。 */
enum class NetworkState { WIFI, CELLULAR, NONE }

/** 调度结论。 */
enum class Verdict {
    /** 允许运行。 */
    ALLOW,

    /** 暂停（保留进度，具备恢复资格）。 */
    PAUSE,

    /** 降级运行（预留：低端机降效档；默认规则不主动产出）。 */
    DEGRADE,
}

/** 暂停/放行原因码（可回源断言，测试按 reason 判红）。 */
enum class SchedReason {
    /** 前台最关键任务，直接放行。 */
    FOREGROUND_CRITICAL,

    /** 当前可见，允许绘制/运行。 */
    VISIBLE,

    /** 后台环境齐备，放行。 */
    READY,

    /** 页面/3D 不可见，停绘。 */
    HIDDEN_STOP_DRAW,

    /** 启动/翻页/转场阶段，后台让路。 */
    PHASE_YIELD,

    /** 非 WiFi，拦后台流量。 */
    NETWORK_NOT_WIFI,

    /** 未接充电，拦后台重活。 */
    NOT_CHARGING,

    /** 设备非空闲，拦后台重活。 */
    NOT_IDLE,

    /** 输入缺失/未知，kill switch 口径拦后台。 */
    MISSING_INPUT,

    /** 后台串行槽被占，排队。 */
    SERIAL_BUSY,

    /** kill switch 触发：后台一律暂停保前台。 */
    KILL_SWITCH,
}

/**
 * 设备 + 前台快照（不可变；字段可空表示输入缺失，走 kill switch 口径，不抛异常）。
 *
 * @param phase 前台阶段；null = 未知/缺失。
 * @param network 网络档；null = 未知。
 * @param charging 是否接充电；null = 未知。
 * @param idle 是否空闲（无用户输入、无高负载）；null = 未知。
 */
data class SchedContext(
    val phase: ForegroundPhase?,
    val network: NetworkState?,
    val charging: Boolean?,
    val idle: Boolean?,
) {
    /** 输入是否完整：四类关键字段缺一即视为缺失，后台按最保守口径拦。 */
    val inputsComplete: Boolean
        get() = phase != null && network != null && charging != null && idle != null
}

/**
 * 单任务调度结论（不可变）。
 *
 * @param verdict 放行/暂停/降级。
 * @param reason 原因码。
 * @param preempts 本结论会抢占的任务类型（高优让低优让路时登记）。
 */
data class SchedDecision(
    val verdict: Verdict,
    val reason: SchedReason,
    val preempts: Set<TaskKind> = emptySet(),
) {
    val allowed: Boolean
        get() = verdict == Verdict.ALLOW
}
