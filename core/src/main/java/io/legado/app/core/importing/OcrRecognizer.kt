package io.legado.app.core.importing

/**
 * 书封/图片 OCR 端口（纯 JVM 抽象）。
 *
 * 识别成功返回非空文本；识别失败返回 null，由管道切手动录入 kill switch。
 * 本层不绑相机与识别 SDK，真实识别实现由上层注入。
 */
interface OcrRecognizer {

    /** 识别一张分享图片；返回提取到的文本，失败返回 null。 */
    fun recognize(envelope: ImportEnvelope): String?
}
