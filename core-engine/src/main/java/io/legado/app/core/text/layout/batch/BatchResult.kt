package io.legado.app.core.text.layout.batch

/**
 * 单批失败原因四类：空文本、排版溢出、排程超时、未知。
 * 分类归排障口径，上层据此决定跳过、重试还是挂起全书。
 */
enum class BatchReason {
    EMPTY_TEXT,
    OVERFLOW,
    TIMEOUT,
    UNKNOWN,
}

/**
 * 单批排版结果：成功记行数与页数，失败记原因；`lines` / `pages` 仅成功时非空。
 *
 * @property chapterIndex 本批代表章序号（批首章）；失败批同样回填便于记账定位。
 * @property ok 本批是否排成功。
 * @property reason 失败原因；成功为 null。
 * @property lines 本批总行数；失败为 null。
 * @property pages 本批总页数；失败为 null。
 */
data class BatchResult(
    val chapterIndex: Int,
    val ok: Boolean,
    val reason: BatchReason? = null,
    val lines: Int? = null,
    val pages: Int? = null,
) {
    /** 是否失败；与 [ok] 互补，供跳过清单直接判。 */
    val failed: Boolean get() = !ok

    companion object {
        /** 成功结果：行数 / 页数由上层排版层注入，本件不折算。 */
        fun success(chapterIndex: Int, lines: Int, pages: Int): BatchResult =
            BatchResult(chapterIndex, ok = true, lines = lines, pages = pages)

        /** 失败结果：原因必填，度量留空。 */
        fun failure(chapterIndex: Int, reason: BatchReason): BatchResult =
            BatchResult(chapterIndex, ok = false, reason = reason)

        /**
         * 按章文本分类：空白文本判 [BatchReason.EMPTY_TEXT]；非空按排出行数 / 页数给成功。
         * 超时 / 溢出 / 未知三类由上层在注入函数里另行判定，本件只兜空文本这一可纯算的边界。
         */
        fun classify(
            chapterIndex: Int,
            text: String?,
            lines: Int,
            pages: Int,
        ): BatchResult =
            if (text.isNullOrBlank()) {
                failure(chapterIndex, BatchReason.EMPTY_TEXT)
            } else {
                success(chapterIndex, lines, pages)
            }
    }
}
