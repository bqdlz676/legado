package io.legado.app.core.text.layout.importer

/**
 * 失败续跑状态：从断点块继续，原样保留已完成块清单。
 *
 * 为什么不许整本重来：已解析块丢弃等于用户白等一遍；中止时只交还已完成块，
 * 由上层决定重入入口，本层不回滚已完成进度。
 */
data class ResumeState(
    val nextBlock: Int,
    val completedBlocks: List<Int>,
    val retryCount: Int,
    val tags: Set<Tag> = emptySet(),
) {
    /** 同一块重试已超上限，等待上层改道或中止，不再原地打转。 */
    val isAborted: Boolean get() = Tag.ABORTED in tags

    enum class Tag { RETRIED, ABORTED, RESTART }

    companion object {
        /** 同一块失败重试上限：超过即中止，避免死循环吃满槽位。 */
        const val DEFAULT_MAX_RETRIES: Int = 3

        /**
         * 一次失败后的续跑裁决。
         *
         * @param breakpointBlock 失败时所在块号；越界判 invalid，从 0 重启标 [Tag.RESTART]。
         * @param completedBlocks 此前已完成块清单；中止时原样带回，不做回滚。
         * @param retryCount 进入本次裁决前已在同一块上重试的次数。
         * @param totalBlocks 全书块数，用于断点块号越界判定。
         */
        fun fail(
            breakpointBlock: Int,
            completedBlocks: List<Int>,
            retryCount: Int,
            totalBlocks: Int,
            maxRetries: Int = DEFAULT_MAX_RETRIES,
        ): ResumeState {
            if (totalBlocks <= 0 || breakpointBlock < 0 || breakpointBlock >= totalBlocks) {
                return ResumeState(0, emptyList(), 0, setOf(Tag.RESTART))
            }
            val nextRetry = retryCount + 1
            if (nextRetry > maxRetries) {
                return ResumeState(breakpointBlock, completedBlocks, retryCount, setOf(Tag.ABORTED))
            }
            return ResumeState(breakpointBlock, completedBlocks, nextRetry, setOf(Tag.RETRIED))
        }
    }
}
