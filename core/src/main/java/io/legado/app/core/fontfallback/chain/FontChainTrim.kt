package io.legado.app.core.fontfallback.chain

// 链裁剪：限制候选数量；max<=0 视为不裁，原样保留，防止非法上限把整链清空。
object FontChainTrim {

    fun limit(chain: List<FontCandidate>, max: Int): List<FontCandidate> {
        // max<=0（含负数）属于未设置上限的语义，不做截断，避免零宽误裁。
        if (max <= 0) return chain
        // take(max) 在链长不足时自动截断到链长，不会越界。
        return chain.take(max)
    }
}
