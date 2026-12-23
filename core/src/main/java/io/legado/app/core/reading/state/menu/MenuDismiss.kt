package io.legado.app.core.reading.state.menu

/** 菜单收尾来源：点击外部 / 返回键 / Esc。 */
enum class DismissSource {
    /** 点击菜单外部区域。 */
    OUTSIDE_TAP,

    /** 系统返回键。 */
    BACK_KEY,

    /** 键盘 Esc。 */
    ESC
}

/** 收尾结果：来源、时刻、当时是否菜单在显、是否本次首次收尾。 */
data class DismissResult(
    val source: DismissSource,
    val nowMs: Long,
    val wasShowing: Boolean,
    val first: Boolean,
)

/**
 * 菜单统一收尾：三来源走同一通道；重复收尾幂等，不抛异常。
 *
 * 〔口径〕nowMs 入参注入（纯 JVM 不读系统钟）；再次调用 first=false、wasShowing=false。
 */
class MenuDismiss {

    private var showing: Boolean = true
    private var last: DismissResult? = null

    /** 菜单是否仍在显。 */
    fun isShowing(): Boolean = showing

    /**
     * 收尾。
     * @param source 触发来源；[nowMs] 注入时刻。
     */
    fun dismiss(source: DismissSource, nowMs: Long): DismissResult {
        val wasShowing = showing
        val result = DismissResult(source, nowMs, wasShowing, showing)
        showing = false
        last = result
        return result
    }

    /** 最近一次收尾结果；未收尾返 null。 */
    fun last(): DismissResult? = last
}
