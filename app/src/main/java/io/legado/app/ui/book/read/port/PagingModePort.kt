package io.legado.app.ui.book.read.port

import io.legado.app.ui.book.read.host.Mode

/**
 * FU-108 翻页模式内核端口（乙-2 阅读页依赖端口，供乙-1 分页宿主侧消费）。
 *
 * 换算口径：
 *  - 同模式内：字符偏移 ⇄ 页号 由本端口两个方法互算；
 *  - 跨模式：禁止页号互算（纵向页号与横向页号不等价），跨模式位置一律以字符偏移为唯一锚点；
 *  - 未就绪 / 失败态下换算方法回退安全基线（页号 0、偏移 0），不抛穿透、不入负。
 *
 * 三态落点：
 *  - 未就绪：[DefaultPagingModePort.isNotReady] —— 书未打开 / 版式未载入，容量双侧为 0；
 *  - 就绪：[DefaultPagingModePort.isReady] —— 版式容量已附着，换算可落地；
 *  - 失败：[DefaultPagingModePort.isFailed] —— 换算输入非法或版式丢失，登记明确原因。
 */
interface PagingModePort {

    /**
     * 字符偏移换算为当前模式下的页号（仅同模式内换算）。
     *
     * @param offset 章节内字符偏移（非负）
     * @param mode 目标分页模式
     * @return 页号；未就绪 / 失败态返回安全基线 0
     */
    fun pageIndexOf(offset: Int, mode: Mode): Int

    /**
     * 页号换算为当前模式下的字符偏移（仅同模式内换算）。
     *
     * @param page 页号（非负）
     * @param mode 目标分页模式
     * @return 字符偏移；未就绪 / 失败态返回安全基线 0
     */
    fun offsetOfPage(page: Int, mode: Mode): Int
}

/** 翻页端口三态标记。 */
enum class PagingPhase { NOT_READY, READY, FAILED }

/**
 * 端口默认实现：持有两种模式的每页字符容量（纯内核，不持 View、不触平台）。
 *
 * @param capacityVertical 纵向模式每页字符数；未附着为 0
 * @param capacityHorizontal 横向模式每页字符数；未附着为 0
 */
class DefaultPagingModePort(
    private var capacityVertical: Int = 0,
    private var capacityHorizontal: Int = 0
) : PagingModePort {

    /** 当前三态；外部只读。 */
    var phase: PagingPhase = PagingPhase.NOT_READY
        private set

    /** 失败原因；null 表示当前不处于失败态。 */
    var error: String? = null
        private set

    /** 版式附着：载入两种模式每页字符数，落地就绪态。 */
    fun attach(capacityVertical: Int, capacityHorizontal: Int) {
        this.capacityVertical = capacityVertical.coerceAtLeast(0)
        this.capacityHorizontal = capacityHorizontal.coerceAtLeast(0)
        phase = PagingPhase.READY
        error = null
    }

    /** 书关闭 / 版式卸载：回到未就绪态，容量清零。 */
    fun detach() {
        capacityVertical = 0
        capacityHorizontal = 0
        phase = PagingPhase.NOT_READY
        error = null
    }

    /** 换算失败：登记明确原因，进入失败态；后续换算走安全基线。 */
    fun markFailure(reason: String) {
        phase = PagingPhase.FAILED
        error = reason.ifBlank { "位置换算失败" }
    }

    fun isNotReady(): Boolean = phase == PagingPhase.NOT_READY

    fun isReady(): Boolean = phase == PagingPhase.READY

    fun isFailed(): Boolean = phase == PagingPhase.FAILED

    private fun capacityOf(mode: Mode): Int = when (mode) {
        Mode.Vertical -> capacityVertical
        Mode.Horizontal -> capacityHorizontal
    }

    override fun pageIndexOf(offset: Int, mode: Mode): Int {
        if (phase != PagingPhase.READY) return 0
        val capacity = capacityOf(mode)
        if (capacity <= 0) return 0
        if (offset <= 0) return 0
        return offset / capacity
    }

    override fun offsetOfPage(page: Int, mode: Mode): Int {
        if (phase != PagingPhase.READY) return 0
        val capacity = capacityOf(mode)
        if (capacity <= 0) return 0
        if (page <= 0) return 0
        return page * capacity
    }
}
