package io.legado.app.core.text.layout.overlay

/**
 * 批语让位方式。
 *
 * 〔口径〕SHIFT 外移到正文盒外侧；INSET 缩进正文盒内侧留出内边距；CLIP 裁掉越出正文
 * 的部分。三式都不改批语归属层，只动几何。
 */
enum class YieldMode {

    /** 外移：贴正文盒外侧找不相交的边位。 */
    SHIFT,

    /** 内缩：缩进正文盒内部，留一圈内边距。 */
    INSET,

    /** 裁切：保留落在正文盒内的部分，越界部分裁掉。 */
    CLIP,
}

/**
 * 让位结果：落位盒 + 成败 / 裁切留痕。
 *
 * @property box 让位后盒；[failed] 或正文盒为空时保留原批语盒，不静默丢批语。
 * @property failed 让位未达成模式承诺：外移仍相交、内缩减不进正文、裁切后无留存。
 * @property clipped CLIP 模式下有越界部分被裁掉。
 * @property bodyInvalid 正文盒为空 / 坏盒；此时无法裁决，原盒直返。
 * @property succeeded 让位达成模式承诺。
 */
data class YieldResult(
    val box: Box,
    val failed: Boolean,
    val clipped: Boolean,
    val bodyInvalid: Boolean,
    val succeeded: Boolean,
) {

    companion object {

        /** 正文盒为空：原批语盒直返，不计成败。 */
        fun invalidBody(comment: Box): YieldResult =
            YieldResult(box = comment, failed = false, clipped = false, bodyInvalid = true, succeeded = false)

        /** 让位失败：保留原盒并留 failed 痕。 */
        fun failed(comment: Box): YieldResult =
            YieldResult(box = comment, failed = true, clipped = false, bodyInvalid = false, succeeded = false)
    }
}

/**
 * 让位器：批语与正文盒冲突时按模式挪位 / 内缩 / 裁切；纯几何，不绘制、不绑字身。
 *
 * 〔失败口径〕任何模式落位后仍违反模式承诺（外移仍相交、内缩减不进、裁切无留存），
 * 一律判 [YieldResult.failed] 并回挂原盒：宁可保留冲突交叠交上层处理，也不许把批语
 * 静默裁没 / 挪没。
 */
object Yield {

    /** 外移与内缩默认留缝（平方格）；上层可按字号注入。 */
    const val DEFAULT_GAP: Float = 2f

    /**
     * 执行让位。
     *
     * @param comment 批语盒（待让位方）。
     * @param body 正文盒（让位基准）。
     * @param mode 让位方式。
     * @param gap 外移缝 / 内缩进距。
     */
    fun yield(comment: Box, body: Box, mode: YieldMode, gap: Float = DEFAULT_GAP): YieldResult {
        if (body.isEmpty) return YieldResult.invalidBody(comment)
        if (comment.isEmpty) return YieldResult.failed(comment)

        return when (mode) {
            YieldMode.SHIFT -> shift(comment, body, gap)
            YieldMode.INSET -> inset(comment, body, gap)
            YieldMode.CLIP -> clip(comment, body)
        }
    }

    /** 外移：右 → 左 → 下 → 上 找第一个与正文不相交的边位；全堵则失败留原盒。 */
    private fun shift(comment: Box, body: Box, gap: Float): YieldResult {
        val candidates = listOf(
            comment.copy(x = body.right + gap, y = comment.y),
            comment.copy(x = body.x - gap - comment.w, y = comment.y),
            comment.copy(x = comment.x, y = body.bottom + gap),
            comment.copy(x = comment.x, y = body.y - gap - comment.h),
        )
        val free = candidates.firstOrNull { it.intersectArea(body) <= 0f }
            ?: return YieldResult.failed(comment)
        return YieldResult(box = free, failed = false, clipped = false, bodyInvalid = false, succeeded = true)
    }

    /** 内缩：正文内边距框装得下批语才落内侧；装不下判失败留原盒。 */
    private fun inset(comment: Box, body: Box, gap: Float): YieldResult {
        val innerW = body.w - gap * 2f
        val innerH = body.h - gap * 2f
        if (innerW <= 0f || innerH <= 0f || comment.w > innerW || comment.h > innerH) {
            return YieldResult.failed(comment)
        }
        val placed = comment.copy(x = body.x + gap, y = body.y + gap)
        return YieldResult(box = placed, failed = false, clipped = false, bodyInvalid = false, succeeded = true)
    }

    /** 裁切：保留与正文的交集；完全在外无留存判失败；有越界才标 clipped。 */
    private fun clip(comment: Box, body: Box): YieldResult {
        val kept = comment.intersection(body) ?: return YieldResult.failed(comment)
        val clipped = !body.contains(comment)
        return YieldResult(box = kept, failed = false, clipped = clipped, bodyInvalid = false, succeeded = true)
    }
}
