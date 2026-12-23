package io.legado.app.core.textsim.dup

object DupVerdict {

    const val EXACT: String = "EXACT" // 几乎逐字相同，可直接判重
    const val NEAR: String = "NEAR" // 改动后高度相似，建议人工确认
    const val WEAK: String = "WEAK" // 仅边缘相似，留档待复核

    // 三档判定：阈值 0.99 / 0.9；边界含等号，保证 score 恰好命中阈值时档位可预期
    fun classify(pair: DupPair): String = when {
        pair.score >= 0.99f -> EXACT
        pair.score >= 0.9f -> NEAR
        else -> WEAK
    }
}
