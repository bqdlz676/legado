package io.legado.app.ui.book.read.port

import io.legado.app.ui.book.read.host.Mode

/**
 * FU-109 阅读位置保持端口（乙-2，供乙-1 分页宿主 / 视图层消费）。
 *
 * 跨模式保位置口径：切换分页模式时，章节序号与字符偏移原样保留；
 * 页号不参与跨模式换算（见 FU-108 [PagingModePort] 端口）。锚点失效时落未就绪 / 失败态，
 * 不抛穿透、不造演示位置。
 *
 * 三态落点：
 *  - 未就绪：[ReadingAnchorStore.isNotReady] —— 书未打开，空锚点基线；
 *  - 就绪：[ReadingAnchorStore.isReady] —— 有效锚点已附着，可随模式切换重绑；
 *  - 失败：[ReadingAnchorStore.isFailed] —— 锚点失效，清空到空锚点并登记原因。
 */

/**
 * 阅读位置锚点（纯数据，不可变）。
 *
 * @param chapterIndex 章节序号；未就绪为 0
 * @param charOffset 章节内字符偏移；未就绪为 0
 * @param valid 锚点是否有效；false 表示位置不可用于回填
 */
data class AnchorState(
    val chapterIndex: Int,
    val charOffset: Int,
    val valid: Boolean
) {
    companion object {
        /** 空锚点：未就绪基线，章节 0、偏移 0、无效。 */
        val EMPTY: AnchorState = AnchorState(0, 0, false)
    }
}

/** 阅读锚点端口。 */
interface ReadingAnchorPort {

    /**
     * 把锚点重绑到目标模式：有效锚点保留章节序号与字符偏移；无效锚点回退空锚点基线。
     *
     * 模式仅为目标上下文，不写入锚点；锚点以字符偏移作为跨模式唯一锚。
     *
     * @param state 待重绑的锚点
     * @param mode 目标分页模式
     * @return 重绑后的锚点；原锚点无效时返回 [AnchorState.EMPTY]
     */
    fun rebind(state: AnchorState, mode: Mode): AnchorState
}

/** 纯函数默认实现：同输入两次结果相等，不读时钟、不用随机数。 */
object ReadingAnchor : ReadingAnchorPort {

    override fun rebind(state: AnchorState, mode: Mode): AnchorState {
        if (!state.valid) return AnchorState.EMPTY
        return AnchorState(
            chapterIndex = state.chapterIndex.coerceAtLeast(0),
            charOffset = state.charOffset.coerceAtLeast(0),
            valid = true
        )
    }
}

/** 顶层便捷函数：与端口默认实现同一口径。 */
fun rebind(state: AnchorState, mode: Mode): AnchorState = ReadingAnchor.rebind(state, mode)

/** 锚点三态。 */
enum class AnchorPhase { NOT_READY, READY, FAILED }

/**
 * 锚点持有件：状态保存 + 三态落点；不持 View、不触存储。
 *
 * @param initial 初始锚点；默认为空锚点基线
 */
class ReadingAnchorStore(
    initial: AnchorState = AnchorState.EMPTY
) : ReadingAnchorPort by ReadingAnchor {

    /** 当前锚点，外部只读。 */
    var state: AnchorState = initial
        private set

    /** 当前三态；外部只读。 */
    var phase: AnchorPhase = if (initial.valid) AnchorPhase.READY else AnchorPhase.NOT_READY
        private set

    /** 失败原因；null 表示当前不处于失败态。 */
    var error: String? = null
        private set

    /** 章节位置附着：落地有效锚点，进入就绪态。 */
    fun open(chapterIndex: Int, charOffset: Int) {
        state = AnchorState(
            chapterIndex = chapterIndex.coerceAtLeast(0),
            charOffset = charOffset.coerceAtLeast(0),
            valid = true
        )
        phase = AnchorPhase.READY
        error = null
    }

    /** 重绑到目标模式：委托纯函数实现，保留章节与字符偏移。 */
    fun rebindTo(mode: Mode): AnchorState {
        state = ReadingAnchor.rebind(state, mode)
        if (!state.valid) phase = AnchorPhase.FAILED
        return state
    }

    /** 锚点失效：清空到空锚点，登记失败原因，进入失败态。 */
    fun markInvalid(reason: String) {
        state = AnchorState.EMPTY
        phase = AnchorPhase.FAILED
        error = reason.ifBlank { "阅读位置失效" }
    }

    /** 书关闭：回到未就绪基线。 */
    fun close() {
        state = AnchorState.EMPTY
        phase = AnchorPhase.NOT_READY
        error = null
    }

    fun isNotReady(): Boolean = phase == AnchorPhase.NOT_READY

    fun isReady(): Boolean = phase == AnchorPhase.READY

    fun isFailed(): Boolean = phase == AnchorPhase.FAILED
}
