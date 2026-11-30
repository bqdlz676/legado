package io.legado.app.core.port

/**
 * 纯函数缺字回退策略（core 功能侧，零平台依赖，纯 JVM 可测）。
 *
 * 职责：给定首选标识、回退候选顺序、当前可用集合，解析出一条「去重、保序、链尾必带
 * 系统兜底」的字体链，并把输入侧冲突（首选为空 / 首选缺失 / 候选重复声明 / 回退空缺）
 * 以只读告警列出；全程不抛异常。
 *
 * 与老实现对应关系（见实现报告 §零丢失证明）：
 *  - 链解析对应 `ui/font/contract/FontFallbackParams.kt` 的 `resolveFontChain`；
 *  - 缺字判定对应同文件 `shouldFallback`；
 *  - 系统兜底标识沿用 `system-serif`，由视觉侧映射到平台系统字体族。
 *
 * 边界：本策略不构造平台句柄、不下载字体、不持有颜色 / 字号等外观类型；
 * 候选文件名目录、体积红线、字号 sp 归视觉侧装配层。
 */
object FontResolvePolicy {

    /** 系统兜底标识：任何链解析结果末尾恒带此项；视觉侧负责把它映射到平台系统字体族。 */
    const val SYSTEM_FALLBACK: String = "system-serif"

    /** 输入侧冲突告警（纯枚举，不携带平台类型）。 */
    enum class Conflict {
        /** 首选标识为空白：未指定首字体，直接从回退链解析。 */
        PREFERRED_BLANK,

        /** 首选标识非空但不在当前可用集合：首字体未就位，按缺失处理。 */
        PREFERRED_MISSING,

        /** 回退候选在输入列表里重复声明：去重保序，保留首次出现位置。 */
        DUPLICATE_DECLARATION,

        /** 回退候选在可用集合里全部未命中：链首之后只能直落系统兜底。 */
        CHAIN_EMPTY_BEFORE_FALLBACK,
    }

    /**
     * 解析结果：[ordered] 为最终链（保序去重，链尾恒为 [SYSTEM_FALLBACK]）；
     * [conflicts] 为本轮输入检出的告警，空表表示无冲突。
     */
    data class ResolvedChain(
        val ordered: List<String>,
        val conflicts: List<Conflict>,
    ) {
        /** 链首取用项；系统兜底恒在，链不可能为空，取链首供上层先行尝试。 */
        val chosen: String get() = ordered.first()
    }

    /**
     * 解析最终字体链。
     *
     * @param preferred 首选字体标识；空白表示未指定。
     * @param fallbackOrder 回退候选顺序（优先级从高到低）。
     * @param available 当前来源真实可用的标识集合；为空表示可用集未知 / 不可读，
     *        此时不过滤回退候选（沿用老 `resolveFontChain` 的空集口径）。
     */
    fun resolve(
        preferred: String,
        fallbackOrder: List<String>,
        available: Set<String>,
    ): ResolvedChain {
        val conflicts = mutableListOf<Conflict>()
        val chain = LinkedHashSet<String>()

        val preferredId = preferred.trim()
        if (preferredId.isEmpty()) {
            conflicts += Conflict.PREFERRED_BLANK
        } else {
            chain.add(preferredId)
            if (available.isNotEmpty() && preferredId !in available) {
                conflicts += Conflict.PREFERRED_MISSING
            }
        }

        val seen = mutableSetOf<String>()
        var anyFallbackHit = false
        fallbackOrder.forEach { raw ->
            val candidate = raw.trim()
            if (candidate.isEmpty()) return@forEach
            if (!seen.add(candidate)) {
                conflicts += Conflict.DUPLICATE_DECLARATION
                return@forEach
            }
            val match = available.isEmpty() || candidate in available
            if (match) {
                chain.add(candidate)
                anyFallbackHit = true
            }
        }

        if (!anyFallbackHit && fallbackOrder.isNotEmpty()) {
            conflicts += Conflict.CHAIN_EMPTY_BEFORE_FALLBACK
        }

        if (chain.lastOrNull() != SYSTEM_FALLBACK) {
            chain.add(SYSTEM_FALLBACK)
        }
        return ResolvedChain(ordered = chain.toList(), conflicts = conflicts)
    }

    /**
     * 是否触发缺字回退（沿用老 `shouldFallback` 口径）：
     *  - [missingGlyphCount] <= 0：无缺字，不回退；
     *  - 字体标识为空且缺字不为 0：首字体未命中，回退；
     *  - 其余缺字即回退（缺字率门槛需总字数方可计算；本函数不持有总字数，按缺字即回退兜底）。
     */
    fun shouldFallback(loadedIdentity: String, missingGlyphCount: Int): Boolean {
        if (missingGlyphCount <= 0) return false
        if (loadedIdentity.isBlank()) return true
        return true
    }
}
