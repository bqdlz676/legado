// VolumeRange：一卷对应的章节区间；startIndex/endIndex 为闭区间章节序号，chars 为区间内总字数。
package io.legado.app.core.volumeplan.plan

data class VolumeRange(
    val startIndex: Int,
    val endIndex: Int,
    val chars: Int
)
