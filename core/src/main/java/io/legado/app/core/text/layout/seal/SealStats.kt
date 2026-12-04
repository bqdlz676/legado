package io.legado.app.core.text.layout.seal

/**
 * 印章版式记账：四类标记次数、末次字数与字格边长、末次磨损格数与填墨格数。
 *
 * 〔记账口径〕clamped 来自规格钳制；invalid 来自内空塌陷；truncated 来自印文超四字；
 * empty 来自空文 / 空字格。计数器只在本类内部累加，对外只暴露只读快照，回执不得就地改计数。
 * 〔末次口径〕字数、字格边长、磨损格数、填墨格数取末次记录值，多次记录以最后一次为准。
 */
class SealStats {

    private var _charCount = 0
    private var _clamped = 0
    private var _invalid = 0
    private var _truncated = 0
    private var _empty = 0
    private var _cellSizePx = 0
    private var _wornCount = 0
    private var _inkCount = 0

    /** 记录一笔规格：钳制记 clamped，内空塌陷记 invalid。 */
    fun record(spec: SealSpec) {
        if (spec.clamped) _clamped += 1
        if (spec.invalid) _invalid += 1
    }

    /** 记录一次排版：截断记 truncated，空文记 empty；回写字数与字格边长。 */
    fun record(layout: SealLayoutResult) {
        if (layout.truncated) _truncated += 1
        if (layout.empty) _empty += 1
        _charCount = layout.cells.size
        _cellSizePx = layout.cellSizePx
    }

    /** 记录一份磨损遮罩：回写被磨损（缺墨）格数。 */
    fun record(mask: SealMaskResult) {
        _wornCount = mask.entries.count { it.missing }
    }

    /** 记录一次刻法反相：回写字口填墨格数。 */
    fun record(invert: SealInvertResult) {
        _inkCount = invert.inkFilled.count { it }
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): SealStatsSnapshot =
        SealStatsSnapshot(
            charCount = _charCount,
            clamped = _clamped,
            invalid = _invalid,
            truncated = _truncated,
            empty = _empty,
            cellSizePx = _cellSizePx,
            wornCount = _wornCount,
            inkCount = _inkCount,
        )

    companion object {

        /** 空统计：四类次数归零，尺寸与格数为 0。 */
        val Empty: SealStatsSnapshot =
            SealStatsSnapshot(
                charCount = 0,
                clamped = 0,
                invalid = 0,
                truncated = 0,
                empty = 0,
                cellSizePx = 0,
                wornCount = 0,
                inkCount = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [SealStats] 一一对应。
 *
 * @property charCount 末次排版字数（字格数）。
 * @property clamped 规格参数被钳制次数。
 * @property invalid 内空塌陷次数。
 * @property truncated 印文超四字截断次数。
 * @property empty 空文 / 空字格次数。
 * @property cellSizePx 末次字格边长（px）。
 * @property wornCount 末次被磨损格数。
 * @property inkCount 末次字口填墨格数。
 */
data class SealStatsSnapshot(
    val charCount: Int,
    val clamped: Int,
    val invalid: Int,
    val truncated: Int,
    val empty: Int,
    val cellSizePx: Int,
    val wornCount: Int,
    val inkCount: Int,
)
