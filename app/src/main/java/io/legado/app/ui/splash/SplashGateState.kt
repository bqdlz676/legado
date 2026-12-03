package io.legado.app.ui.splash

import io.legado.app.ui.components.ComponentPalette

/**
 * 启动阶段门控 · 状态模型、sealed 结论与集中阈值（纯 Kotlin，零 android / 零 androidx 依赖）。
 *
 * 〔为什么存在〕启动进入书架前，若干初始化阶段存在先后依赖：必需阶段未完成必须阻塞进入，
 * 可选阶段失败不阻塞整体进入；整体耗时达到兜底阈值后，无论未决阶段如何都放行进书架。
 * 若把「必需 / 可选分类、依赖次序、超时兜底」散落在宿主 Activity 的可空布尔里，空阶段名、
 * 依赖成环、依赖缺失、阈值非正、重复上报、序号越界都会被静默夹成默认路径；本件把每个出口
 * 钉成 sealed 分支，消费方按态穷尽，禁 `null` 兜底、禁默认值兜底、禁静默降级、禁空白态。
 *
 * 〔本单边界〕本件只定义模型、状态、结论与阈值；拓扑守卫、上报迁移与只读判定见
 * [SplashGateJudger]。视觉编排（粒子 / 金点 / 淡入淡出）归 `ui/welcome` 与
 * `ui/splash/contract/SplashParams.kt`；Application 内逐条 `runCatching` 的后台初始化归
 * `App.onCreate`，本件不持有协程、不持有线程、不读取系统时钟。
 *
 * 〔六类边界 · 各走 sealed 拒绝态或确定序〕
 * 1. 阶段名为空 / 纯空白：[SplashGateRejectReason.STAGE_NAME_BLANK]；
 * 2. 阶段依赖成环：[SplashGateRejectReason.DEPENDENCY_CYCLE]；
 * 3. 必需阶段缺失（被依赖 / 被上报的阶段未登记）：[SplashGateRejectReason.REQUIRED_STAGE_MISSING]；
 * 4. 超时时长非正：[SplashGateRejectReason.TIMEOUT_NON_POSITIVE]；
 * 5. 同一阶段重复上报：[SplashGateRejectReason.DUPLICATE_REPORT]；
 * 6. 阶段序号越界：[SplashGateRejectReason.STAGE_INDEX_OUT_OF_BOUNDS]。
 * 另加一条额外守卫：已耗时为负（[SplashGateRejectReason.ELAPSED_NEGATIVE]），时基由入参注入，
 * 负时基属上游错配，不夹取为零。
 *
 * 〔纯度承诺〕本件只声明类型与数据，无 IO、无时钟、无随机、无可变全局；不 import
 * `android.*` / `androidx.*`。
 */

/** 阶段角色：[REQUIRED] 未完成即阻塞进入；[OPTIONAL] 失败不阻塞。 */
enum class SplashStageRole {
    /** 必需阶段：未完成 / 失败都阻塞正常放行。 */
    REQUIRED,

    /** 可选阶段：成败均不阻塞放行，失败仅留痕。 */
    OPTIONAL,
}

/**
 * 单条启动阶段登记项。
 *
 * @param id 阶段唯一标识，非空白；同一份配置内不可重复
 * @param role 必需 / 可选分类
 * @param dependsOn 前置阶段 id 列表：被依赖阶段先于本阶段进入拓扑序
 */
data class SplashStageDef(
    val id: String,
    val role: SplashStageRole,
    val dependsOn: List<String> = emptyList(),
)

/** 单次上报结果：完成或失败。 */
enum class SplashReportOutcome {
    /** 阶段完成。 */
    COMPLETED,

    /** 阶段失败。 */
    FAILED,
}

/** 阶段在台账中的当前状态（初始均为 [PENDING]）。 */
enum class SplashStageReport {
    /** 尚未上报。 */
    PENDING,

    /** 已上报完成。 */
    COMPLETED,

    /** 已上报失败。 */
    FAILED,
}

/** 拒绝原因封闭集：六类边界 + 负时基额外守卫，不抛异常、不留未知态。 */
enum class SplashGateRejectReason {
    /** 阶段名为空 / 纯空白。 */
    STAGE_NAME_BLANK,

    /** 阶段依赖成环（含自环）。 */
    DEPENDENCY_CYCLE,

    /** 必需阶段缺失：被依赖或被上报的阶段未登记。 */
    REQUIRED_STAGE_MISSING,

    /** 超时时长非正（≤ 0）。 */
    TIMEOUT_NON_POSITIVE,

    /** 同一阶段重复上报（含配置内 id 重复登记）。 */
    DUPLICATE_REPORT,

    /** 阶段序号越界（< 0 或 ≥ 阶段总数）。 */
    STAGE_INDEX_OUT_OF_BOUNDS,

    /** 已耗时为负：时基必须由入参注入且 ≥ 0。 */
    ELAPSED_NEGATIVE,
}

/** 门控集中阈值：魔法数只在此处出现一次，改口径只改本对象。 */
object SplashGateLimits {

    /**
     * 整体超时兜底阈值 ms。
     *
     * 〔W21 锚点〕`app/src/main/java/io/legado/app/ui/components/ComponentPalette.kt:99`
     * `DURATION_BOOT = 2800`（启动页粒子编排 2800ms）；规格
     * `docs/落文-规格切片/切片-01-启动动画.md:89`「总时长：固定 2.8s，不做任何加载等待——
     * 2.8s 结束必须进书架，哪怕后台还在初始化」。本闸的超时兜底放行口径与该 2.8s 红线对齐，
     * 不另造新时长档位。
     */
    val DEFAULT_TIMEOUT_MILLIS: Long = ComponentPalette.DURATION_BOOT.toLong()
}

/**
 * 门控状态封闭集：调用方按分支穷尽，禁 `null` 兜底、禁静默降级。
 */
sealed interface SplashGateState {

    /**
     * 配置通过态：注册表、拓扑序与上报台账齐备，可继续接收上报与判定。
     *
     * @param registry 阶段登记清单（登记序）
     * @param order 依赖拓扑序：前置阶段在前
     * @param timeoutMillis 整体超时兜底阈值 ms（> 0，由配置守卫保证）
     * @param reports 阶段 id → 当前上报状态，初始全为 [SplashStageReport.PENDING]
     */
    data class Active(
        val registry: List<SplashStageDef>,
        val order: List<String>,
        val timeoutMillis: Long,
        val reports: Map<String, SplashStageReport>,
    ) : SplashGateState

    /**
     * 拒绝态：任一守卫未过即收口，携带原因与明细；后续上报 / 判定不再改写本态。
     *
     * @param reason 拒绝原因
     * @param detail 人读明细（含命中的阶段名 / 序号 / 数值，供宿主与单测留痕）
     * @param previous 被拒前一态（配置态为 null；运行态拒绝保留被拒前台账）
     */
    data class Rejected(
        val reason: SplashGateRejectReason,
        val detail: String,
        val previous: SplashGateState? = null,
    ) : SplashGateState
}

/**
 * 只读判定结论封闭集：判定不迁移台账，结论由当前态与入参时参派生。
 */
sealed interface SplashGateDecision {

    /**
     * 正常放行：全部必需阶段完成；可选阶段失败不阻塞，仅列入 [ignoredOptionalFailures] 留痕。
     *
     * @param completedRequired 已完成的必需阶段 id
     * @param ignoredOptionalFailures 失败但不阻塞的可选阶段 id
     */
    data class Released(
        val completedRequired: List<String>,
        val ignoredOptionalFailures: List<String>,
    ) : SplashGateDecision

    /**
     * 超时兜底放行：已耗时达到 / 超过阈值，未决阶段不再等待，直接放行进书架。
     *
     * @param pending 放行时仍未完成的阶段 id（含必需与可选）
     * @param elapsedMillis 判定时已耗时 ms（入参注入）
     * @param timeoutMillis 兜底阈值 ms
     */
    data class ReleasedByTimeout(
        val pending: List<String>,
        val elapsedMillis: Long,
        val timeoutMillis: Long,
    ) : SplashGateDecision

    /**
     * 阻塞：仍有必需阶段未完成或失败，不可放行。
     *
     * @param pendingRequired 未上报 / 未完成的必需阶段 id
     * @param failedRequired 已上报失败的必需阶段 id
     * @param elapsedMillis 判定时已耗时 ms（入参注入）
     */
    data class Blocked(
        val pendingRequired: List<String>,
        val failedRequired: List<String>,
        val elapsedMillis: Long,
    ) : SplashGateDecision

    /**
     * 状态本身已被拒绝（或时基非法），不可出放行 / 阻塞结论。
     *
     * @param reason 拒绝原因
     * @param detail 人读明细
     */
    data class Unavailable(
        val reason: SplashGateRejectReason,
        val detail: String,
    ) : SplashGateDecision
}
