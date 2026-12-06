package io.legado.app.core.host.progressmerge.record

/**
 * 跨设备同步用的一条阅读进度记录（纯 JVM 纯数据；本包独立声明字段，
 * 不引用 progressguard 既有件，避免跨层耦合）。
 *
 * @property bookId 书籍唯一标识；trim 后为空由 [RecordFilter] 判非法。
 * @property chapter 章序（0 起全量下标）。
 * @property charOffset 章内字符下标（半开位置）。
 * @property updatedAtMs 记录时刻（毫秒，调用方注入；本层不读系统钟）。
 * @property deviceId 来源设备标识；同时刻定序的兜底键。
 * @property manualJump 是否由用户手动跳转产生（与自动滚动上报区分，裁决时优先）。
 */
data class ProgressRecord(
    val bookId: String,
    val chapter: Int,
    val charOffset: Int,
    val updatedAtMs: Long,
    val deviceId: String,
    val manualJump: Boolean,
) {
    /** 归一化书 id；比对与查表统一走 trim，避免首尾空白造成伪不同书。 */
    val normalizedBookId: String get() = bookId.trim()

    /** 位置是否与另一记录同章同下标（时刻 / 设备 / 跳转来源不参与位置比对）。 */
    fun samePositionAs(other: ProgressRecord): Boolean =
        chapter == other.chapter && charOffset == other.charOffset
}
