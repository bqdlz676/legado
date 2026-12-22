package io.legado.app.core.loading

/**
 * FEED-LOADING-01 生成 / 加载状态条内核（可取消 / 可收起 / 失败可重试）。
 *
 * 规格落点（§6.7 FEED-LOADING-01）：状态条可取消、可收起、失败可重试；加载动效不阻塞操作与阅读。
 * 断言：状态条任一步可取消；失败出重试。kill switch：状态条异常退化为静态 loading。
 *
 * 基线差距：骨架护栏 `RevealGuard` 有 4000ms 上限与淡出，阅读加载有重试入口，但缺「可取消 /
 * 可收起」状态控件与「加载不阻塞阅读」口径。本件把状态相位、取消/收起/重试规则收口为纯内核，
 * UI 层按相位渲染状态条。
 *
 * 二阶影响：
 *  - 取消后进入终态，不再回灌失败结果；重复取消安全；
 *  - 收起只折叠状态条，不取消后台任务；展开恢复显示；
 *  - 加载期间阅读操作不被阻塞：内核声明 `blocksReading=false`，宿主不得用状态条遮罩拦截翻页。
 */
enum class StatusPhase {

    /** 空闲（无状态条）。 */
    IDLE,

    /** 加载中。 */
    LOADING,

    /** 已取消（终态）。 */
    CANCELED,

    /** 失败：给重试入口。 */
    FAILED,

    /** 完成。 */
    DONE,
}

/**
 * 状态条模型。
 *
 * @param phase 当前相位。
 * @param cancellable 是否可取消。
 * @param collapsible 是否可收起。
 * @param collapsed 是否已收起。
 * @param message 状态文案。
 * @param retryLabel 重试按钮文案；null 表示无重试入口。
 * @param blocksReading 是否阻塞阅读操作；规格要求恒为 false。
 */
data class CancellableStatus(
    val phase: StatusPhase,
    val cancellable: Boolean,
    val collapsible: Boolean,
    val collapsed: Boolean,
    val message: String,
    val retryLabel: String?,
    val blocksReading: Boolean,
) {

    companion object {
        /** 空闲态：不渲染状态条。 */
        fun idle(): CancellableStatus = CancellableStatus(
            phase = StatusPhase.IDLE,
            cancellable = false,
            collapsible = false,
            collapsed = false,
            message = "",
            retryLabel = null,
            blocksReading = false,
        )

        /** 加载中态：可取消、可收起，不阻塞阅读。 */
        fun loading(message: String, cancellable: Boolean = true, collapsible: Boolean = true): CancellableStatus =
            CancellableStatus(
                phase = StatusPhase.LOADING,
                cancellable = cancellable,
                collapsible = collapsible,
                collapsed = false,
                message = message,
                retryLabel = null,
                blocksReading = false,
            )
    }
}

/**
 * 状态条裁决纯内核：取消 / 收起 / 重试 / 退化规则。
 */
object CancellableStatusPolicy {

    /** 失败态文案前缀；重试文案由调用方给。 */
    const val FAILED_MESSAGE = "加载失败，可重试"

    /** 状态条异常退化：静态 loading（不挂动画、不阻塞操作）。 */
    fun degraded(): CancellableStatus = CancellableStatus(
        phase = StatusPhase.LOADING,
        cancellable = false,
        collapsible = false,
        collapsed = false,
        message = "加载中",
        retryLabel = null,
        blocksReading = false,
    )

    /**
     * 取消请求：仅加载中且可取消时进入 [StatusPhase.CANCELED]；其余相位原样返回。
     * 重复取消安全（终态不再变）。
     */
    fun cancel(status: CancellableStatus): CancellableStatus = when (status.phase) {
        StatusPhase.LOADING -> if (status.cancellable) {
            status.copy(phase = StatusPhase.CANCELED, collapsed = false)
        } else {
            status
        }
        else -> status
    }

    /** 收起 / 展开切换：仅可收起时生效。 */
    fun toggleCollapse(status: CancellableStatus): CancellableStatus =
        if (!status.collapsible) status else status.copy(collapsed = !status.collapsed)

    /**
     * 失败转重试可用：失败态给重试入口；重试动作由宿主触发，回到加载中。
     */
    fun retryable(status: CancellableStatus): Boolean = status.phase == StatusPhase.FAILED

    /** 加载是否阻塞阅读：规格要求不阻塞；任何相位下此标识必须为 false。 */
    fun blocksReading(status: CancellableStatus): Boolean = status.blocksReading
}
