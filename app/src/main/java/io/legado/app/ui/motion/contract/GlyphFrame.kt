package io.legado.app.ui.motion.contract

/**
 * 单字帧变换（散字动效契约 · 平台无关层）：书名逐字归位时，记录某一字在某一帧上的
 * 位移 / 透明度 / 落定态 / 绕字心转角。
 *
 * 为什么是纯数据类：[io.legado.app.ui.main.bookshelf.ShelfUnionPolicy] 是不持有
 * Compose / Context / Dispatcher 的纯 JVM 裁决层，帧契约必须能在单测里直接构造与断言；
 * 渲染侧（Compose）只消费这些数值，不把平台类型漏进契约。
 *
 * 字段口径：
 * - [x] / [y]：相对终态原点的偏移 px；恒等帧为 0f。
 * - [alpha]：字透明度 0f..1f；恒等帧为 1f（不透明）。
 * - [settled]：该字是否已落定到终态；未落定的帧供拖尾 / 回弹段继续插值。
 * - [rotationZ]：绕字心旋转角度（度）；恒等帧为 0f。
 */
data class GlyphFrame(
    val x: Float = 0f,
    val y: Float = 0f,
    val alpha: Float = 1f,
    val settled: Boolean = true,
    val rotationZ: Float = 0f,
) {

    companion object {
        /**
         * 恒等帧：不位移 / 不旋转 / 不透明 / 已落定，与「不套帧」在视觉与语义上等价。
         * 帧表为空或越界时由策略层取它作默认值，不存在第二条「无帧」降级路径。
         */
        val Identity: GlyphFrame = GlyphFrame()
    }
}
