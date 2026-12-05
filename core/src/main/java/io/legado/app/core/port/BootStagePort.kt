package io.legado.app.core.port

/**
 * 启动阶段接缝端口（FU-207：任一步失败进 DEGRADED 但仍可用，禁卡启动页）。
 *
 * 为什么需要它：启动编排此前散在宿主 Activity / Application 的 `onCreate` 里直调平台
 * 句柄，纯 JVM 单测无法钉住「某一步失败后壳是否仍能进入可用态、是否被卡在启动动画」。
 * 本端口把「启动阶段推进 / 失败收敛」抽象出去：生产实现桥到启动编排件，测试实现落内存
 * 状态机，调用方只认本接口。
 *
 * 边界口径：
 * - 阶段四态封闭 [BootStage]：SPLASH → LOAD_SHELF → READY；任一步失败收敛到
 *   [BootStage.DEGRADED]，但端口仍可读、壳仍可进入可用态，不抛异常、不把启动页卡死。
 * - 本端口只记录阶段与一步结论，不画动画、不装配导航回调；动画收口 / 跳转归调用方。
 * - 失败是显式态：实现不得用 `null` 或默认成功掩盖失败；失败步的结论带回 [BootStepReport]。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包，不接触 Activity / Intent 标识）。
 */
interface BootStagePort {

    /**
     * 当前启动阶段；不可变快照。实现不得抛异常。
     *
     * @return 四态之一；失败收敛后返回 [BootStage.DEGRADED]。
     */
    fun currentStage(): BootStage

    /**
     * 登记一步启动进展。
     *
     * @param step 刚完成的启动步骤，必须是 [BootStep] 枚举常量，禁字符串裸传。
     * @param succeeded 该步是否成功；`false` 时实现把阶段收敛到 [BootStage.DEGRADED]，
     *   不外抛、不阻塞后续步骤登记。
     * @return 推进后的阶段（失败即 [BootStage.DEGRADED]）。
     */
    fun advance(step: BootStep, succeeded: Boolean): BootStage
}

/**
 * 启动阶段四态封闭枚举。
 *
 * 顺序口径：[SPLASH] 启动动画 → [LOAD_SHELF] 装载书架 → [READY] 可用；
 * [DEGRADED] 为失败收敛态：任一前置步失败后落此态，壳仍可用，禁卡在启动页。
 */
enum class BootStage {
    /** 启动动画 / 欢迎页阶段。 */
    SPLASH,

    /** 装载书架与首屏数据阶段。 */
    LOAD_SHELF,

    /** 全部关键步成功，进入可用态。 */
    READY,

    /** 任一步失败收敛态：功能降级但壳仍可进入，不卡启动页。 */
    DEGRADED,
}

/**
 * 启动步骤枚举；只收步骤名，不携平台句柄。
 */
enum class BootStep {
    /** 启动动画编排步。 */
    SPLASH_ANIM,

    /** 启动早期字体子集预载步。 */
    FONT_PRELOAD,

    /** 书架首帧装载步。 */
    SHELF_LOAD,

    /** 启动自检 / 后台数据兜底步。 */
    SELF_CHECK,
}

/**
 * 一步启动结论纯数据 DTO。
 *
 * @property step 结论所属步骤。
 * @property succeeded 该步是否成功；`false` 表示失败并已收敛到降级态。
 * @property stageAfter 推进后的阶段；失败必为 [BootStage.DEGRADED]。
 * @property note 一句中文备注；成功可留空串，失败带回可回源的失败说明。
 */
data class BootStepReport(
    val step: BootStep,
    val succeeded: Boolean,
    val stageAfter: BootStage,
    val note: String,
)
