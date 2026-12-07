package io.legado.app.core.host.bmkgap

/**
 * 拖拽让位几何输入：fingerY 为手指在视口内的纵坐标，itemHeight 为单行高，
 * gap 为项间距，scrollTop 为列表已滚动量，viewportHeight 为视口高。
 * 为什么把滚动量也带进来：手指坐标是视口坐标，插槽是内容坐标，两者差一个 scrollTop。
 */
data class BmkgapInput(
    val fingerY: Int,
    val itemHeight: Int,
    val gap: Int,
    val scrollTop: Int,
    val viewportHeight: Int
)

/**
 * 让位结果四态，禁 null。
 * Ready 给出插槽序号、指示线、撑开区间的上下边；
 * Degraded 内容不足以滚动或视口过小；Empty 无项可让位；Failed 参数非法。
 */
sealed class BmkgapResult {
    data class Ready(
        val gapIndex: Int,
        val lineY: Int,
        val openTop: Int,
        val openBottom: Int,
        val needScroll: Boolean,
        val scrollBy: Int
    ) : BmkgapResult()

    data class Degraded(
        val gapIndex: Int,
        val lineY: Int,
        val reasonKey: String
    ) : BmkgapResult()

    data class Empty(
        val reasonKey: String
    ) : BmkgapResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BmkgapResult()
}

/** 自动滚动策略：手指进入边缘热区后每帧滚多少，热区宽度由调用方给。 */
data class BmkgapEdge(
    val inHotZone: Boolean,
    val atTop: Boolean,
    val atBottom: Boolean,
    val scrollPerFrame: Int
)
