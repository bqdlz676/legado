package io.legado.app.core.importing

/**
 * 分享/导入入口的归一类型。
 *
 * 口径：
 * - [TEXT] 走文本落库路径；
 * - [IMAGE] 走书封/OCR 识别路径；
 * - [EMPTY] 空输入，不进落库管道，给可行动提示；
 * - [UNSUPPORTED] 类型缺失或不支持，给可行动提示与替代方案。
 */
enum class ImportKind {
    TEXT,
    IMAGE,
    EMPTY,
    UNSUPPORTED,
}
