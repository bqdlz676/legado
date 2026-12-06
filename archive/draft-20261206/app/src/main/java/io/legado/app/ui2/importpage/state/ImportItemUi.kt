package io.legado.app.ui2.importpage.state

/**
 * 单条待导入条目：路径、文件名、识别格式、字节大小与勾选态。
 * 纯 Kotlin 数据契约，零 Compose 依赖；大小为负由上层识别时夹取，本件不二次换算。
 *
 * @property path 条目绝对路径或链接；剪贴板条目可挂来源标识。
 * @property name 展示名（文件名 / 链接标题），非空展示。
 * @property format 识别出的格式（txt / epub / umd / 链接等），未知记 "unknown"。
 * @property sizeBytes 条目字节数；目录条目可记 0。
 * @property checked 是否勾选纳入本次导入。
 */
data class ImportItemUi(
    val path: String,
    val name: String,
    val format: String,
    val sizeBytes: Long,
    val checked: Boolean,
) {

    /** 翻转勾选态，返回新副本；本件不可变，不就地改值。 */
    fun toggle(): ImportItemUi = copy(checked = !checked)
}

/** 只保留已勾选项；空表 / 全未勾选返回空表，不抛异常。 */
fun List<ImportItemUi>.filterByCheck(): List<ImportItemUi> = filter { it.checked }
