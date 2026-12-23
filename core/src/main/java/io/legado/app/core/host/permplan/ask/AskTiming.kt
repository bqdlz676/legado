package io.legado.app.core.host.permplan.ask

/**
 * 申请时机三档：什么节点向用户弹权限申请。
 *
 * 为什么分三档：进入页面就弹最打扰，用到才弹次之，用户主动点才弹最克制；不同权限
 * 敏感度不同，默认档由 [defaultTimingFor] 按种类给，接线层可覆盖。
 */
enum class AskTiming {

    /** 进入页面即问：页面一落地就评估申请。 */
    ON_PAGE_ENTER,

    /** 首次用到才问：功能第一次被触发时评估申请。 */
    FIRST_USE,

    /** 用户主动点才问：必须有明确的用户操作手势才评估申请。 */
    ON_USER_ACTION,
}

/**
 * 按权限种类给默认时机。
 *
 * 口径：存储 / 网络不是页面一落地就要（先给只读与缓存兜底），首次用到再问；通知 /
 * 定位 / 麦克风敏感度更高，一律等用户主动触发对应功能才问，避免进页面就索权。
 */
fun defaultTimingFor(kind: PermKind): AskTiming = when (kind) {
    PermKind.STORAGE -> AskTiming.FIRST_USE
    PermKind.NETWORK -> AskTiming.FIRST_USE
    PermKind.NOTIFICATION -> AskTiming.ON_USER_ACTION
    PermKind.LOCATION -> AskTiming.ON_USER_ACTION
    PermKind.MICROPHONE -> AskTiming.ON_USER_ACTION
}
