package io.legado.app.core.importing

/**
 * 落库管道结果。
 *
 * - [Success]：成功落库，带回记录；重复分享回挂既有记录并标 duplicated。
 * - [Failure]：失败，带回三要素提示；[fallback] 非空表示提供手动录入入口（kill switch）。
 */
sealed interface ImportResult {

    /** 成功落库（含重复标记）。 */
    data class Success(val record: IngestRecord) : ImportResult

    /**
     * 失败。
     *
     * @param notice 三要素可行动提示。
     * @param fallback 手动录入入口；OCR/识别失败时非空，其余失败为 null。
     */
    data class Failure(
        val notice: ImportFailureNotice,
        val fallback: ManualEntryFallback? = null,
    ) : ImportResult
}
