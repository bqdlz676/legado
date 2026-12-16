package io.legado.app.core.text.layout.fold

/**
 * 折叠几何记账：六类标记次数、正 / 背可见面积、折叠进度（0..1 实数）。
 *
 * 〔记账口径〕clamped 来自折边钳制，invalid 来自页尺寸非法，collapsed 来自退化折区，
 * outside 来自折线外侧点，backHidden / frontHidden 来自可见判定；计数器仅在本类内部，
 * 对外只暴露只读快照，回执不得就地改计数。
 *
 * 〔进度口径〕progress = 折起宽 / 书脊到页沿跨度，钳在 [0,1]；非法尺寸回 0，
 * 不猜默认进度。面积按各可见区 [FoldRegion.area] 累加，折区互不重叠。
 */
class FoldStats {

    private var _clamped = 0
    private var _invalid = 0
    private var _collapsed = 0
    private var _outside = 0
    private var _backHidden = 0
    private var _frontHidden = 0
    private var _frontArea = 0.0
    private var _backArea = 0.0
    private var _progress = 0.0

    /** 记录一条折线：非法尺寸记 invalid；否则折边钳制记 clamped，并回写进度。 */
    fun recordLine(line: FoldLine) {
        if (line.invalid) {
            _invalid += 1
            return
        }
        if (line.clamped) _clamped += 1
        _progress = progressOf(line)
    }

    /** 记录一个折区及其可见结论：退化记 collapsed，双向隐藏标记分别记账，可见面积累加。 */
    fun recordRegion(region: FoldRegion, visibility: VisibilityResult) {
        if (region.collapsed) _collapsed += 1
        if (visibility.backHidden) _backHidden += 1
        if (visibility.frontHidden) _frontHidden += 1
        if (visibility.frontVisible) _frontArea += region.area
        if (visibility.backVisible) _backArea += region.area
    }

    /** 记录一次镜像取用：外侧点记 outside。 */
    fun recordMirror(result: MirrorResult) {
        if (result.outside) _outside += 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): FoldStatsSnapshot =
        FoldStatsSnapshot(
            clamped = _clamped,
            invalid = _invalid,
            collapsed = _collapsed,
            outside = _outside,
            backHidden = _backHidden,
            frontHidden = _frontHidden,
            frontArea = _frontArea,
            backArea = _backArea,
            progress = _progress,
        )

    companion object {

        /** 折叠进度：折起宽占书脊到页沿跨度的比例，钳在 [0,1]。 */
        fun progressOf(line: FoldLine): Double {
            if (line.invalid) return 0.0
            val span = (line.pageW - line.spineX).coerceAtLeast(0.0)
            if (span <= 0.0) return 0.0
            val reach = (line.foldX - line.spineX).coerceAtLeast(0.0)
            return (reach / span).coerceIn(0.0, 1.0)
        }

        /** 空统计：六类次数归零，面积与进度为 0。 */
        val Empty: FoldStatsSnapshot =
            FoldStatsSnapshot(
                clamped = 0,
                invalid = 0,
                collapsed = 0,
                outside = 0,
                backHidden = 0,
                frontHidden = 0,
                frontArea = 0.0,
                backArea = 0.0,
                progress = 0.0,
            )
    }
}

/**
 * 只读统计快照：口径与 [FoldStats] 一一对应。
 *
 * @property clamped 折边被页沿钳制次数
 * @property invalid 页尺寸非法次数
 * @property collapsed 退化折区次数
 * @property outside 折线外侧镜像点次数
 * @property backHidden 背面零可见次数
 * @property frontHidden 正面零可见次数
 * @property frontArea 累计正面可见面积
 * @property backArea 累计背面可见面积
 * @property progress 末次折线的折叠进度（0..1）
 */
data class FoldStatsSnapshot(
    val clamped: Int,
    val invalid: Int,
    val collapsed: Int,
    val outside: Int,
    val backHidden: Int,
    val frontHidden: Int,
    val frontArea: Double,
    val backArea: Double,
    val progress: Double,
)
