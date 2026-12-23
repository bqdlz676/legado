package io.legado.app.core.importer.model

/**
 * 待导入的外部来源描述（只读值对象）。
 *
 * 为什么是值对象：本编排层不直接碰文件系统，只搬运「从哪来、叫什么、多大、什么类型」
 * 的元数据；真实读取由上层实现注入执行器端口完成，便于纯 JVM 单测，同输入两次构造
 * 结果逐位一致。
 *
 * @param uri 来源定位串（上层解释为文件路径 / 内容 URI / 远程地址，本层不解析）。
 * @param displayName 展示名，用于判重比对与报告回显。
 * @param sizeBytes 字节大小；判重的第二口径，0 表示大小未知。
 * @param mimeHint 上层给的 MIME 提示，扩展名缺失时兜底识别格式。
 */
data class ImportSource(
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val mimeHint: String,
)
