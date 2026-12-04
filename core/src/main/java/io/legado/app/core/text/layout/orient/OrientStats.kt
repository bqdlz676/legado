package io.legado.app.core.text.layout.orient

import kotlin.math.abs

/**
 * 横竖映射一趟使用的计数回放：映射次数、模式回落次数、钳制次数、最大页序差。
 *
 * 只计数不裁决；快照口径与输入逐项对账，便于验收层回放操作序列独立复算核对。
 * 计数器由调用方喂值：纯映射件自身不持有统计句柄，保持内核可纯 JVM 复用。
 */
class OrientStats {

    private var mappings: Int = 0
    private var fallbacks: Int = 0
    private var clamped: Int = 0
    private var maxPageOrdinalDelta: Int = 0

    /** 记录一次坐标 ↔ 序号 / 模式翻转映射。 */
    fun recordMapping() {
        mappings += 1
    }

    /** 记录一次非法模式回落（fallback）。 */
    fun recordFallback() {
        fallbacks += 1
    }

    /** 记录一次越界钳制（clamped）。 */
    fun recordClamped() {
        clamped += 1
    }

    /** 记录一次切换页序差；最大页序差按绝对值留存，正负方向不互抵。 */
    fun recordPageDelta(delta: Int) {
        val mag = abs(delta)
        if (mag > maxPageOrdinalDelta) maxPageOrdinalDelta = mag
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): Snapshot = Snapshot(mappings, fallbacks, clamped, maxPageOrdinalDelta)

    /** 计数快照：四口径与喂入序列一一对应。 */
    data class Snapshot(
        val mappings: Int,
        val fallbacks: Int,
        val clamped: Int,
        val maxPageOrdinalDelta: Int,
    )
}
