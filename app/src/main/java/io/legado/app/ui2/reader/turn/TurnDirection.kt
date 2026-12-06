package io.legado.app.ui2.reader.turn

/**
 * 翻页方向：相对当前页的前进 / 后退 / 不动。
 *
 * 方向由页号差推导，与具体手势解耦：手势层给意图，调度层落页号，方向只看页号差，
 * 这样目录跳章、书架回跳等非手势入口也能复用同一套方向语义。
 */
enum class TurnDirection {

    /** 页号减小：上一页 / 回退。 */
    Prev,

    /** 页号增大：下一页 / 前进。 */
    Next,

    /** 页号不变：原地不翻。 */
    None;

    companion object {

        /** 按页号差 [delta] 判方向；0 归 [None]，正负不依赖具体基数。 */
        fun of(delta: Int): TurnDirection = when {
            delta < 0 -> Prev
            delta > 0 -> Next
            else -> None
        }
    }
}
