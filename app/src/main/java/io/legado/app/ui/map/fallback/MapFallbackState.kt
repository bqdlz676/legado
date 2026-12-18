package io.legado.app.ui.map.fallback

/**
 * 地图兜底状态机三态（规格 MAP-FALLBACK-01 / MAP-INK-01）。
 *
 * 状态只描述后端可用性与重试进度，不持有渲染实例；渲染层按快照回填 UI。
 */
enum class MapFallbackState {

    /** 正常：3D 后端在位，渲染主场景。 */
    NORMAL,

    /** 水墨兜底：后端不可用，2D 水墨层托底可读，后台按退避排队重试。 */
    INK_FALLBACK,

    /** 重试中：退避窗口已到，正在探活后端；界面仍由水墨层托底，不闪空白。 */
    RETRYING,
}

/**
 * 兜底来源：自动回退不许伪装成用户主动选择，与用户手动切「水墨图」正式模式分开记账。
 *
 * 为什么要分两个枚举值：自动兜底带「正在重试 3D」的临时语义，用户主动选的水墨图是常驻正式模式，
 * 二者被同一套 2D 水墨层承载，但探活恢复时只踢回自动段，不把用户手动选择踢掉。
 */
enum class MapFallbackSource {

    /** 后端探活失败自动切入；界面轻提示「已切水墨图，正在重试 3D」。 */
    AUTO,

    /** 用户在图层模式里主动选的水墨图；与自动兜底同享 2D 水墨层，语义独立。 */
    USER_SELECTED,
}

/**
 * 控制器对外只读快照；渲染层按它回填 UI，不反向写状态机。
 *
 * [message] 是兜底层的提示文案：NORMAL 态为空串，其余态恒非空（空白屏守卫口径）。
 */
data class MapFallbackSnapshot(
    val state: MapFallbackState,
    val source: MapFallbackSource,
    val retryAttempt: Int,
    val exhausted: Boolean,
    val enteredAtMillis: Long,
    val message: String,
)
