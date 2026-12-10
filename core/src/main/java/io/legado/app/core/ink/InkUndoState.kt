package io.legado.app.core.ink

/**
 * 墨迹操作「撤销 / 重做」状态机冻结纯 JVM 内核（core 侧只落不可变模型、封闭事件与显式结论）。
 *
 * 〔干什么〕把画板上的落笔 / 擦除 / 清空三类操作记成双栈：新操作压入撤销栈并清空重做栈；
 * 撤销把撤销栈顶移到重做栈，重做把重做栈顶移回撤销栈；两侧为空时撤销 / 重做落显式拒绝态且
 * 栈不变；撤销栈深超上限时丢弃最旧记录并显式标 `dropped`。本件只做操作记录与栈位流转，
 * 不碰 `Canvas`、不建 `Path`、不读时钟、不接平台随机源，笔迹几何与绘制接线另单。
 *
 * 〔分工划界〕单笔轨迹采样归 `InkStrokeState.kt` / [InkStrokeSampler]；压感笔宽归
 * [PressureCurveState] / [PressureCurveMapper]；几何抽稀归 [StrokeSmoother]（既有件只读禁改）。
 * 本件只承担「操作批次 → 撤销 / 重做双栈 → 深度与丢弃留痕」的纯函数流转，不判断笔迹本身是否合格。
 *
 * 〔纯 JVM 口径〕不可变数据 + sealed 封闭分支；无可撤销、无可重做、操作非法各落显式分支并带原因码，
 * 禁 `null` 兜底、禁裸抛、禁静默降级；栈深阈值集中在 [InkUndoConfig]，改口径只动这一处。
 * core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */

/**
 * 墨迹操作类型：落笔、擦除、清空三类；清空作为单体可撤销记录，不拆成逐笔。
 */
enum class InkOpType {

    /** 落笔：一条或一批新笔迹入栈，撤销时整批回退。 */
    STROKE,

    /** 擦除：被擦除的笔迹 id 列表入栈，撤销时整批恢复。 */
    ERASE,

    /** 清空：整板擦除作为一条单体记录；撤销一步即恢复整板。 */
    CLEAR,
}

/**
 * 一条可撤销操作记录；同一批落笔（多笔迹）合并为一条记录，一次撤销只回退这一批。
 *
 * @param type 操作类型，见 [InkOpType]。
 * @param strokeIds 本条涉及的笔迹 id 列表；[InkOpType.CLEAR] 允许为空（整板清空无逐笔 id 可记），
 * 其余类型须非空、无空白串、无重复。列表只读，构造后不再被外部改写。
 */
data class InkOperation(
    val type: InkOpType,
    val strokeIds: List<String>,
) {

    /** 本记录是否为清空操作；上层按类型分派恢复口径。 */
    val isClear: Boolean get() = type == InkOpType.CLEAR

    companion object {

        /** 构造落笔记录：[ids] 为本次同批落墨的笔迹 id 列表。 */
        fun stroke(ids: List<String>): InkOperation =
            InkOperation(InkOpType.STROKE, ids.toList())

        /** 构造擦除记录：[ids] 为本次被擦除的笔迹 id 列表。 */
        fun erase(ids: List<String>): InkOperation =
            InkOperation(InkOpType.ERASE, ids.toList())

        /** 构造清空记录：[ids] 为清空前在册的笔迹 id（可空，留痕供恢复口径核对）。 */
        fun clear(ids: List<String> = emptyList()): InkOperation =
            InkOperation(InkOpType.CLEAR, ids.toList())
    }
}

/**
 * 撤销 / 重做阈值集中配置；上层只引用本对象，函数体内不散落魔法数。
 *
 * 〔回源〕栈深上限规格未给步数（`docs/落文-规格切片/切片-12-画板InkSlate.md:9` 仅列
 * 「撤销/重做」功能，未给步数上限；同件 `:11` 的 50KB 是 JS bundle 体积，与栈深无关），
 * 取兜底值并在配套报告 §交付 记明理由。
 */
data class InkUndoConfig(
    /** 撤销栈深上限；超出后丢弃最旧记录并标 `dropped`，新记录照常入栈。 */
    val maxDepth: Int = DEFAULT_MAX_DEPTH,
) {

    companion object {

        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkUndoConfig = InkUndoConfig()

        /**
         * 兜底撤销栈深 50：规格未给步数；取常见画板连续修改可回退量级，压住旧记录内存占用，
         * 又覆盖一次批注会话内的连续落笔 / 擦除 / 清空序列。B 段接线若有产品口径，只改本常量。
         */
        const val DEFAULT_MAX_DEPTH: Int = 50
    }
}

/** 拒绝态原因码；每一条对应一条独立校验分支，不共用一条笼统失败。 */
enum class InkUndoRejectReason {

    /** 撤销栈为空：当前没有可撤销的操作；拒绝后栈保持不变。 */
    NO_UNDO,

    /** 重做栈为空：当前没有可重做的操作；拒绝后栈保持不变。 */
    NO_REDO,

    /** 操作非法：笔迹 id 列表为空 / 含空白串 / 重复，或记录本身不被接受；拒绝后栈不变。 */
    ILLEGAL_OPERATION,
}

/**
 * 撤销 / 重做事件；封闭分支，上层事件驱动栈推进。
 */
sealed class InkUndoEvent {

    /**
     * 记录新操作事件：压入撤销栈并清空重做栈；超栈深时丢最旧并标 `dropped`。
     *
     * @param op 待入栈的操作记录。
     */
    data class Record(val op: InkOperation) : InkUndoEvent()

    /** 撤销事件：撤销栈顶移到重做栈；撤销栈为空时落 [InkUndoState.Rejected]。 */
    object Undo : InkUndoEvent()

    /** 重做事件：重做栈顶移回撤销栈；重做栈为空时落 [InkUndoState.Rejected]。 */
    object Redo : InkUndoEvent()
}

/**
 * 撤销 / 重做结论（sealed 五分支；每个边界态都带非空原因码或深度值，禁 `null` 兜底）。
 *
 * 上层 `when(state)` 须穷尽五分支，不允许把任一结论读成默认空栈或空占位。
 */
sealed class InkUndoState {

    /**
     * 空栈态：撤销栈与重做栈皆空，尚无任何可流转记录。
     */
    object Empty : InkUndoState()

    /**
     * 可撤销态：撤销栈非空，栈顶为 [last]；携带撤销深度 [undoDepth] 与重做深度 [redoDepth]。
     * 刚记录新操作时 [redoDepth] 为 0；撤销过若干步后重做深度可大于 0，两侧深度随流转显式回显。
     *
     * @param undoDepth 撤销栈现存记录数（≥ 1）。
     * @param redoDepth 重做栈现存记录数（≥ 0）。
     * @param last 撤销栈顶记录，供上层取最近一步操作。
     */
    data class Undoable(
        val undoDepth: Int,
        val redoDepth: Int,
        val last: InkOperation,
    ) : InkUndoState()

    /**
     * 可重做态：撤销栈已空、重做栈非空；携带重做深度 [redoDepth]，撤销深度为 0。
     *
     * @param undoDepth 撤销栈现存记录数（本态恒为 0）。
     * @param redoDepth 重做栈现存记录数（≥ 1）。
     */
    data class Redoable(
        val undoDepth: Int,
        val redoDepth: Int,
    ) : InkUndoState()

    /**
     * 栈满丢弃最旧态：新记录入栈后撤销栈超 [InkUndoConfig.maxDepth]，最旧 [dropped] 条被挤出；
     * 丢弃必须显式留痕，上层可据此判断早期操作已不可回退。丢弃后栈仍可正常撤销。
     *
     * @param undoDepth 裁剪后撤销栈现存记录数（等于栈深上限）。
     * @param redoDepth 重做栈现存记录数；新记录入栈时恒为 0。
     * @param dropped 本次入栈被丢弃的最旧记录条数（≥ 1）。
     * @param last 裁剪后撤销栈顶记录。
     */
    data class DroppedOldest(
        val undoDepth: Int,
        val redoDepth: Int,
        val dropped: Int,
        val last: InkOperation,
    ) : InkUndoState()

    /**
     * 拒绝态：无可撤销 / 无可重做 / 操作非法；[detail] 非空带定位说明，栈保持不变，不静默降级。
     *
     * @param reason 拒绝原因码。
     * @param detail 非空定位说明，带当前深度或非法记录内容。
     */
    data class Rejected(
        val reason: InkUndoRejectReason,
        val detail: String,
    ) : InkUndoState()
}
