package io.legado.app.core.shelf.spine.mound

/**
 * 地形隆起 · 常量档（纯 JVM，零 Android / ui / 时间依赖）。
 * 为什么集中在本件：平滑窗口、平坦阈值都是可调口径，集中一处便于单测反例回源；
 * 本件只载不可变数值，不做采样计算。
 */
object SpineMoundConstants {

    /** 平滑窗口半径：左右各取 R 本书参与邻域平均；R=1 即三点滑动平均，压住单本尖刺。 */
    const val SMOOTH_RADIUS: Int = 1

    /** 平坦高差阈值（格）：全架脊高最大最小差 ≤ 此值判为平坦区，不隆起伪丘。 */
    const val FLAT_DELTA: Float = 2f
}
