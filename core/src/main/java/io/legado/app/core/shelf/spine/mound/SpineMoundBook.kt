package io.legado.app.core.shelf.spine.mound

/**
 * 地形隆起输入快照（不可变纯数据；脊高由 height 包算成后传入，本包不重算高度）。
 *
 * @param id 稳定标识；峰值回传时用它指认丘顶那本书。
 * @param x 书架横向位置（格）；同列并列时按 x 小者兜底取峰，保证确定性。
 * @param height 脊高（格），来自 height 包结果；负数属非法输入。
 */
data class SpineMoundBook(
    val id: String,
    val x: Float,
    val height: Float,
)
