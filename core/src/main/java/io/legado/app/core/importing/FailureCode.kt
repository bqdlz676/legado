package io.legado.app.core.importing

/**
 * 失败原因编码。
 *
 * 文案三要素由 [ImportFailureNotice] 承载；编码只供上层做分支接线与埋点，
 * 不在本层拼平台跳转。
 */
enum class FailureCode {
    /** 空输入：未携带任何可导入内容。 */
    EMPTY_INPUT,

    /** 格式不支持：MIME 类型缺失或不在受理范围。 */
    UNSUPPORTED_FORMAT,

    /** OCR/书封识别失败：未提取到可入库内容。 */
    OCR_FAILED,

    /** 写入本地书架失败：落库端口抛错。 */
    STORAGE_WRITE_FAILED,

    /** 深链/落地页失效或为空。 */
    INVALID_LINK,

    /** 未知协议：深链 scheme 不在受理范围。 */
    UNKNOWN_SCHEME,
}
