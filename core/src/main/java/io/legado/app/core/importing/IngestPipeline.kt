package io.legado.app.core.importing

/**
 * 落库管道：纯 JVM 纯函数编排。
 *
 * 路径：路由归一 → 文本/图片提取 → 指纹去重 → 端口写入；写入失败回滚不崩。
 * OCR 失败切手动录入 kill switch（返回可用的 [ManualEntryFallback]）。
 * 本层不碰文件系统、相机、平台跳转，所有副作用经端口注入。
 */
object IngestPipeline {

    fun ingest(
        envelope: ImportEnvelope,
        storage: ImportStoragePort,
        ocr: OcrRecognizer? = null,
    ): ImportResult {
        val route = ImportRouter.classify(envelope)
        return when (route.kind) {
            ImportKind.EMPTY -> ImportResult.Failure(emptyInputNotice())
            ImportKind.UNSUPPORTED -> ImportResult.Failure(unsupportedNotice(route.reason.orEmpty()))
            ImportKind.TEXT -> ingestText(envelope, storage)
            ImportKind.IMAGE -> ingestImage(envelope, storage, ocr)
        }
    }

    /** 文本落库：首行做标题，指纹去重；重复分享回挂既有记录。 */
    private fun ingestText(envelope: ImportEnvelope, storage: ImportStoragePort): ImportResult {
        val text = envelope.text?.trim().orEmpty()
        val title = text.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "外部文本"
        val fp = ImportFingerprint.of(ImportKind.TEXT, text, envelope.uri)
        storage.findByFingerprint(fp)?.let { existing ->
            return ImportResult.Success(existing.copy(duplicated = true))
        }
        val record = IngestRecord(
            id = "",
            kind = ImportKind.TEXT,
            title = title,
            bodyPreview = text.take(200),
            uri = envelope.uri?.ifBlank { null },
            sourceApp = envelope.sourceApp?.ifBlank { null },
            fingerprint = fp,
        )
        return writeSafely(storage, record)
    }

    /** 图片落库：先 OCR 提取文本；失败切手动录入；成功后按文本口径去重写入。 */
    private fun ingestImage(
        envelope: ImportEnvelope,
        storage: ImportStoragePort,
        ocr: OcrRecognizer?,
    ): ImportResult {
        val recognized = ocr?.recognize(envelope)?.trim().orEmpty()
        if (recognized.isBlank()) {
            return ImportResult.Failure(
                notice = ocrFailedNotice(),
                fallback = ManualEntryFallback.default(),
            )
        }
        val title = recognized.lineSequence().firstOrNull { it.isNotBlank() }?.take(60) ?: "书封识别"
        val fp = ImportFingerprint.of(ImportKind.IMAGE, recognized, envelope.uri)
        storage.findByFingerprint(fp)?.let { existing ->
            return ImportResult.Success(existing.copy(duplicated = true))
        }
        val record = IngestRecord(
            id = "",
            kind = ImportKind.IMAGE,
            title = title,
            bodyPreview = recognized.take(200),
            uri = envelope.uri?.ifBlank { null },
            sourceApp = envelope.sourceApp?.ifBlank { null },
            fingerprint = fp,
        )
        return writeSafely(storage, record)
    }

    /**
     * 写入兜底：端口抛错时 best-effort 回滚半成品，异常不外抛，
     * 上层得到可行动失败提示，不崩、不留半截记录。
     */
    private fun writeSafely(storage: ImportStoragePort, record: IngestRecord): ImportResult = try {
        val id = storage.save(record)
        ImportResult.Success(record.copy(id = id))
    } catch (t: Throwable) {
        runCatching { storage.remove(record.id) }
        ImportResult.Failure(writeFailedNotice())
    }

    private fun emptyInputNotice() = ImportFailureNotice(
        code = FailureCode.EMPTY_INPUT,
        reason = "分享内容为空，未携带任何可导入内容",
        nextAction = "请重新选择要导入的文本或图片",
        alternative = "可手动录入书名或粘贴文本",
    )

    private fun unsupportedNotice(reason: String) = ImportFailureNotice(
        code = FailureCode.UNSUPPORTED_FORMAT,
        reason = reason.ifBlank { "当前分享类型暂不支持导入" },
        nextAction = "请尝试以文本或图片形式重新分享",
        alternative = "可手动录入书名或粘贴文本",
    )

    private fun ocrFailedNotice() = ImportFailureNotice(
        code = FailureCode.OCR_FAILED,
        reason = "书封/图片识别失败，未提取到可入库内容",
        nextAction = "可重新拍照或选择更清晰的书封图片",
        alternative = "通过手动录入填写书名、作者或链接",
    )

    private fun writeFailedNotice() = ImportFailureNotice(
        code = FailureCode.STORAGE_WRITE_FAILED,
        reason = "写入本地书架失败，记录未能保存",
        nextAction = "请检查存储空间后重试",
        alternative = "内容可先复制到剪贴板，稍后手动录入",
    )
}
