package io.legado.app.core.textsim.dup

// 疑似重复章节对：a/b 为条目下标，score 为相似度（0..1）；约定 a<b，便于排序与去重
data class DupPair(val a: Int, val b: Int, val score: Float)
