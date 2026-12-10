package io.legado.app.core.fontfallback.chain

// 空链兜底：链为空时回退到系统默认占位候选，保证下游路由与渲染永远拿得到非空列表，不出现空白态。
object FontChainFallback {

    // 占位候选：常规字重 400、优先级最低、覆盖为空集合；仅为语义占位，不代表真实安装的系统字体。
    private val SYSTEM_DEFAULT = FontCandidate(
        name = "system-default",
        weight = 400,
        priority = Int.MAX_VALUE,
        coverage = emptySet()
    )

    fun ensureNonEmpty(chain: List<FontCandidate>): List<FontCandidate> {
        // 只判空：空列表即兜底，不猜测调用方缺失的字体；非空链原样返回。
        return if (chain.isEmpty()) listOf(SYSTEM_DEFAULT) else chain
    }
}
