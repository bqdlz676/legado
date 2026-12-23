package io.legado.app.core.host.bookdetail.action

/**
 * 详情页可用动作档位。
 *
 * 顺序即动作在界面上的原始枚举顺序；主动作 / 次动作分组由 [ActionOrder] 收口，
 * 不在本枚举上挂 UI 层级。
 */
enum class ActionKind {
    /** 加入书架。 */
    ADD_TO_SHELF,

    /** 移出书架。 */
    REMOVE_FROM_SHELF,

    /** 开始阅读（无进度）。 */
    START_READ,

    /** 继续阅读（有进度）。 */
    CONTINUE_READ,

    /** 更换书源。 */
    SWITCH_SOURCE,

    /** 删除书籍。 */
    DELETE,
}

/**
 * 单个动作的可用性快照（不可变）。
 *
 * @property kind 动作档位。
 * @property enabled 是否可用；false 时 [reason] 必给原因码，可回溯排查。
 * @property reason 不可用原因码；可用时为 null。
 */
data class DetailAction(
    val kind: ActionKind,
    val enabled: Boolean,
    val reason: ReasonCode?,
)
