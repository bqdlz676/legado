package io.legado.app.core.text.layout.fold

/**
 * 折区可见判定结果。
 *
 * @property frontVisible 该区在正面露出
 * @property backVisible 该区在背面露出
 * @property backHidden 背面零可见（折角未过中线，折起面仍朝正面）
 * @property frontHidden 正面零可见（折角过中线，折起面已翻向背面）
 * @property crossedMidline 折边是否越过页纵向中线
 */
data class VisibilityResult(
    val frontVisible: Boolean,
    val backVisible: Boolean,
    val backHidden: Boolean,
    val frontHidden: Boolean,
    val crossedMidline: Boolean,
)

/**
 * 正反可见区判定：折区在正面还是背面露出。
 *
 * 〔中线口径〕页纵向中线 midX = pageW / 2。折边未过中线：折起面仍朝正面，背面零可见
 * 标 [VisibilityResult.backHidden]；折边过中线：折起面翻向背面，正面零可见标
 * [VisibilityResult.frontHidden]。未翻区始终贴在正面，背面不可见。
 *
 * 〔中间态口径〕过中线后折起区露背面、未翻区仍露正面，正反两面同时可见；本层只给
 * 可见性布尔与归属，不做透视投影与内容镜像贴图。
 */
object Visibility {

    /** 判某区在正面（isFront=true）还是背面是否可见。 */
    fun visible(region: FoldRegion, line: FoldLine, isFront: Boolean): Boolean {
        val result = assess(region, line)
        return if (isFront) result.frontVisible else result.backVisible
    }

    /** 出齐全量可见结论，供统计与上层折面分层取用。 */
    fun assess(region: FoldRegion, line: FoldLine): VisibilityResult {
        if (line.invalid) {
            return VisibilityResult(
                frontVisible = false,
                backVisible = false,
                backHidden = true,
                frontHidden = true,
                crossedMidline = false,
            )
        }
        val midX = line.pageW / 2.0
        val crossed = line.foldX > midX
        return when (region.kind) {
            FoldRegionKind.FOLDED -> if (crossed) {
                VisibilityResult(
                    frontVisible = false,
                    backVisible = true,
                    backHidden = false,
                    frontHidden = true,
                    crossedMidline = true,
                )
            } else {
                VisibilityResult(
                    frontVisible = true,
                    backVisible = false,
                    backHidden = true,
                    frontHidden = false,
                    crossedMidline = false,
                )
            }
            FoldRegionKind.UNFOLDED -> VisibilityResult(
                frontVisible = true,
                backVisible = false,
                backHidden = true,
                frontHidden = false,
                crossedMidline = crossed,
            )
        }
    }
}
