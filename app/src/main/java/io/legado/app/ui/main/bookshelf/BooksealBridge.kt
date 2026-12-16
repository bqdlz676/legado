package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.bookseal.BooksealEvent
import io.legado.app.core.host.bookseal.BooksealHost
import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.core.host.bookseal.BooksealState
import io.legado.app.core.host.bookseal.BooksealStats

/**
 * 藏书印 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher / 时钟依赖）。
 *
 * 职责：把书封绘制宿主的调用面翻译成 core [BooksealHost] 事件；印面钳制、残缺判定、
 * 落印拒入、锚点归位与四态迁移规则全部收口在 core，本桥不重复实现第二份。
 *
 * 持有方式：桥实例由宿主持有；Host 为桥内部私有字段，构造缝可在测试替换。事件单向流进
 * [host.dispatch]，快照经只读访问器回读，宿主不直接改 Host 内部表。
 *
 * 确定性口径：同一组入参经桥推进两次，快照与处置标记一致；桥内不取系统时钟、不建随机源。
 */
class BooksealBridge(
    private val host: BooksealHost = BooksealHost(),
) {

    /** 拖拽草稿 / 已落印落点：相对书架容器的归一化坐标（0..1）；不进 core 契约。 */
    private var draftPoint: SealDropPoint? = null

    /** 最近一次成功落印的落点；撤销时一并回退清空。 */
    private var lastDropPoint: SealDropPoint? = null

    /** 是否已武装「撤销一次」：仅 core 真实落印（STAMPED）后置位，拒入不武装。 */
    private var undoArmed: Boolean = false

    /** 上报印面边长（mm）；越界钳到 [8, 40]，<12mm 自动置残缺。 */
    fun setSize(mm: Float): BooksealState =
        host.dispatch(BooksealEvent.SetSize(mm))

    /** 上报泥色；白名单外回落「朱砂」并计 invalid。 */
    fun setInk(kind: String): BooksealState =
        host.dispatch(BooksealEvent.SetInk(kind))

    /** 落印；未设尺寸被拒，计 rejected。成功落印后武装一次撤销。 */
    fun stamp(): BooksealState {
        val next = host.dispatch(BooksealEvent.Stamp)
        if (host.lastMark == BooksealRole.STAMPED) armUndo(null)
        return next
    }

    /** 复位到未落印空态；累计统计不清零；同时解除撤销武装并清空落点草稿。 */
    fun reset(): BooksealState {
        undoArmed = false
        lastDropPoint = null
        draftPoint = null
        return host.dispatch(BooksealEvent.Reset)
    }

    /**
     * 长按起手：开拖拽草稿。只清草稿落点，不向 core 发事件。
     * 适用条件：手势按下后尚未抬手，印面处于跟手拖拽中。
     */
    fun beginDraft() {
        draftPoint = null
    }

    /** 拖动跟手：记录最新归一化落点；不向 core 发事件，不做钳制 / 去重。 */
    fun updateDraft(point: SealDropPoint) {
        draftPoint = point
    }

    /**
     * 抬手落印：界内才向 core 发 [BooksealEvent.Stamp]；界外＝取消，只清草稿，不发落印事件。
     * 为什么不在这里判越界丢弃：是否拒入 / 钳制 / 残缺最终归 core Host；本桥只如实把界内落点
     * 翻译成 Stamp，越界抬手直接丢弃草稿，不在 app 侧复制第二份 core 规则。
     */
    fun commitStamp(point: SealDropPoint): BooksealState {
        draftPoint = null
        if (!SealDropGeometry.isInside(point)) {
            return host.state
        }
        val next = host.dispatch(BooksealEvent.Stamp)
        if (host.lastMark == BooksealRole.STAMPED) armUndo(point)
        return next
    }

    /** 拖拽被中断（指针被父层抢走 / 来电打断）或拖出界外抬手：取消草稿，不向 core 发事件。 */
    fun cancelDraft() {
        draftPoint = null
    }

    /**
     * 撤销上一次落印：回退印面与锚点（core Reset 清印面、锚点归默认「右下」），
     * 落点草稿一并清；只武装一次，撤销后需重新落印才会再次武装。未武装时静默不发事件。
     */
    fun undo(): BooksealState {
        if (!undoArmed) return host.state
        undoArmed = false
        lastDropPoint = null
        draftPoint = null
        return host.dispatch(BooksealEvent.Reset)
    }

    private fun armUndo(point: SealDropPoint?) {
        undoArmed = true
        if (point != null) lastDropPoint = point
    }

    /** 当前印面只读快照。 */
    fun snapshot(): BooksealState = host.state

    /** 宿主显式状态枚举。 */
    fun stage(): BooksealStage = host.stage

    /** 最近一次事件处置标记。 */
    fun lastMark(): BooksealRole = host.lastMark

    /** 累计统计只读快照。 */
    fun stats(): BooksealStats = host.stats

    /** 当前拖拽草稿落点；无草稿为 null。 */
    fun draftPoint(): SealDropPoint? = draftPoint

    /** 最近一次成功落印的落点；未落印 / 已撤销为 null。 */
    fun lastDropPoint(): SealDropPoint? = lastDropPoint

    /** 是否可撤销一次。 */
    fun canUndo(): Boolean = undoArmed
}

/**
 * 落印落点：相对书架容器的归一化坐标（0..1）。
 * 为什么用比例而不是绝对像素：换设备 / 分屏 / 字号缩放后容器尺寸变了，存绝对 px 会错位；
 * 比例随容器自适配。越界或非有限值不钳到界内，交 [SealDropGeometry.isInside] 判。
 */
data class SealDropPoint(
    val x: Float,
    val y: Float,
)

/**
 * 落点几何换算（纯 JVM，无 Compose / 平台类型，普通单测直调）。
 * 只做「容器内归一 + 界内外判定」；印面钳制、残缺、去重等 core 规则不在此重复。
 */
object SealDropGeometry {

    /** 容器量测缺首帧（宽高 ≤0 / 非有限）时回落的界外锚点，保证首帧不会误判为落印区内。 */
    private val OUTSIDE = SealDropPoint(-1f, -1f)

    /**
     * 把指针相对容器左上角的像素位置换算成归一化比例。
     *
     * @param containerWidthPx 书架容器宽（px）；首帧未量出传 ≤0。
     * @param containerHeightPx 书架容器高（px）；首帧未量出传 ≤0。
     * @param rawX 指针相对容器左上角 x（px）。
     * @param rawY 指针相对容器左上角 y（px）。
     * @return 0..1 比例点；容器未量出或入参非有限时返回界外点（[isInside] 判 false）。
     */
    fun normalize(
        containerWidthPx: Float,
        containerHeightPx: Float,
        rawX: Float,
        rawY: Float,
    ): SealDropPoint {
        if (!containerWidthPx.isFinite() || !containerHeightPx.isFinite()) return OUTSIDE
        if (containerWidthPx <= 0f || containerHeightPx <= 0f) return OUTSIDE
        if (!rawX.isFinite() || !rawY.isFinite()) return OUTSIDE
        return SealDropPoint(rawX / containerWidthPx, rawY / containerHeightPx)
    }

    /** 仅判落点是否落在容器归一区间内 [0,1]；不钳制、不把越界点折回界内。 */
    fun isInside(point: SealDropPoint): Boolean =
        point.x.isFinite() && point.y.isFinite() &&
            point.x in 0f..1f && point.y in 0f..1f
}
