package io.legado.app.core.scrollletter.threadbind

/**
 * 装订分栏门面 · 栏数 + 栏距均分 + 奇偶镜像 → 栏槽决策（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出「版心多宽、单栏多宽、装订侧在哪、各栏槽位」决策数据；
 * 装订线绘制、栏线墨色、翻页动效归接线层另单。
 *
 * 校验顺序：页宽闸 → 边距 / 栏距闸 → 栏数闸 → 版心容量闸 → 均分落槽。任一非法维度落
 * [ThreadBindResult.InsufficientData]，禁 `null` 兜底、禁静默降级。
 */
object ThreadBindPlanner {

    /**
     * 对一页出装订分栏决策。
     * @param spec 页宽 / 装订边距 / 栏距 / 栏数 / 页别。
     * @return 落定 / 数据不足 两态互斥结果。
     */
    fun plan(spec: ThreadBindSpec): ThreadBindResult {
        // 页宽闸：页宽非正则版心与栏宽无从算起；不按 0 宽兜底。
        if (spec.pageWidthCells <= 0f) {
            return ThreadBindResult.InsufficientData(
                "页宽 ${spec.pageWidthCells} 格（≤ 0），几何非法；须上层回传正页宽",
            )
        }
        // 边距闸：装订边距只允许非负；负边距会把栏槽推到装订线外。
        if (spec.sideMarginCells < 0f) {
            return ThreadBindResult.InsufficientData(
                "装订边距 ${spec.sideMarginCells} 格（负），几何非法；边距只允许非负",
            )
        }
        // 栏距闸：栏距只允许非负；负栏距等于让栏槽互相侵入。
        if (spec.gutterCells < 0f) {
            return ThreadBindResult.InsufficientData(
                "栏距 ${spec.gutterCells} 格（负），几何非法；栏距只允许非负",
            )
        }
        // 栏数闸：至少一栏；0 栏或负栏数无版面意义。
        if (spec.columnCount < 1) {
            return ThreadBindResult.InsufficientData(
                "栏数 ${spec.columnCount}（< 1），规格非法；须上层回传正栏数",
            )
        }
        // 版心容量闸：装订边距吃掉整页宽则无栏槽可落；不硬挤成负栏宽。
        if (spec.sideMarginCells >= spec.pageWidthCells - ThreadBindConstants.EPSILON) {
            return ThreadBindResult.InsufficientData(
                "装订边距 ${spec.sideMarginCells} 格 ≥ 页宽 ${spec.pageWidthCells} 格，" +
                    "版心无可用位置；须上层收窄边距或放大页宽",
            )
        }

        val left = ThreadBindMirror.innerLeftEdge(spec.sideMarginCells, spec.side)
        val right = ThreadBindMirror.innerRightEdge(
            spec.pageWidthCells,
            spec.sideMarginCells,
            spec.side,
        )
        val innerWidth = right - left
        val columnWidth = ThreadBindColumns.columnWidth(
            innerWidth,
            spec.gutterCells,
            spec.columnCount,
        )
        // 单栏宽闸：均分后容不下一栏，回数据不足，不产零宽栏槽。
        if (columnWidth <= ThreadBindConstants.EPSILON) {
            return ThreadBindResult.InsufficientData(
                "均分后单栏宽 $columnWidth 格 ≤ 0，版心容不下 ${spec.columnCount} 栏；" +
                    "须上层放大页宽、收窄栏距或减少栏数",
            )
        }

        val slots = ThreadBindColumns.slots(innerWidth, spec.gutterCells, spec.columnCount, left)
        val snapshot = ThreadBindSnapshot(
            spec = spec,
            innerWidthCells = innerWidth,
            columnWidthCells = columnWidth,
            bindingSide = ThreadBindMirror.bindingSide(spec.side),
            mirrored = ThreadBindMirror.isMirrored(spec.side),
            slots = slots,
        )
        return ThreadBindResult.Laid(snapshot)
    }
}

/**
 * 装订分栏快照（不可变）。
 * @param spec 输入规格原值回传。
 * @param innerWidthCells 版心宽（格，扣装订边距后）。
 * @param columnWidthCells 单栏宽（格，各栏一致）。
 * @param bindingSide 装订侧方向。
 * @param mirrored 是否偶数页镜像。
 * @param slots 栏槽序列，序号与栏序对应。
 */
data class ThreadBindSnapshot(
    val spec: ThreadBindSpec,
    val innerWidthCells: Float,
    val columnWidthCells: Float,
    val bindingSide: BindingSide,
    val mirrored: Boolean,
    val slots: List<ThreadBindSlot>,
)

/** 装订分栏封闭结果：落定 / 数据不足 两态互斥，禁 `null`。 */
sealed class ThreadBindResult {

    /**
     * 已落定：规格合法，栏槽与镜像方向推演完成。
     * @param snapshot 落定的分栏决策。
     */
    data class Laid(
        val snapshot: ThreadBindSnapshot,
    ) : ThreadBindResult()

    /**
     * 数据不足 / 规格非法：页宽非正、边距 / 栏距负、栏数小于 1、边距吃掉版心、
     * 单栏宽非正等；上层须先补数据再分栏。
     */
    data class InsufficientData(
        val reason: String,
    ) : ThreadBindResult()
}
