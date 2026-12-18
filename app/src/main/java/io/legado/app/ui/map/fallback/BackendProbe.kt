package io.legado.app.ui.map.fallback

/** 后端探活结果封闭枚举；缺态显式落位，不返 null、不猜降级。 */
enum class BackendStatus {

    /** 后端在位，可承载 3D 主场景。 */
    AVAILABLE,

    /** 后端不可用，状态机切入 2D 水墨兜底。 */
    UNAVAILABLE,
}

/**
 * 后端探活端口（可注入）。
 *
 * 工程现实：当前渲染为 Compose Canvas 加软件光栅，无真实 GLES/EGL 链路；生产实现接真实后端
 * 可用性判断，测试实现返回固定值或抛错。状态机只消费 [BackendStatus]，不虚构 GL 链路、不直调平台渲染 API。
 *
 * 异常口径：实现抛错由控制器收口为 [BackendStatus.UNAVAILABLE]，并记日志，不向上抛。
 */
interface BackendProbe {

    /** 探一次后端可用性；实现可读设备能力 / 后端句柄 / 渲染帧状态。 */
    fun probe(): BackendStatus
}
