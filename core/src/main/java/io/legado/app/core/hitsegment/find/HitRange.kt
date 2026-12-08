// 半开区间 [start, end)：end 取 exclusive，便于直接切 substring 且与查找偏移口径一致
package io.legado.app.core.hitsegment.find

data class HitRange(val start: Int, val end: Int)
