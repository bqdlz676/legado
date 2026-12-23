package io.legado.app.ui2.importpage.state

/**
 * 导入选项：文本编码、txt 文件名正则、是否替换封面、是否按同名同大小判重。
 * 纯 Kotlin 数据契约，零 Compose 依赖；选项本身不做正则合法性校验，非法模式归解析层兜底。
 *
 * @property encoding 文本编码标识（UTF-8 / GBK / 自动等），空串由解析层回落默认。
 * @property txtPattern 文件名匹配正则；空串表示不按正则二次过滤。
 * @property coverReplace 已存在同名书时是否用新条目封面替换旧封面。
 * @property dedupe 是否对同名同大小条目判重跳过。
 */
data class ImportOptionsUi(
    val encoding: String,
    val txtPattern: String,
    val coverReplace: Boolean,
    val dedupe: Boolean,
) {

    /**
     * 单行汇总文案：编码、正则、封面与去重四项拼成一行，供选项面板副标题回显。
     * 不含换行符；空编码 / 空正则仍出占位词，保证文案不为空白。
     */
    fun summary(): String {
        val encodingText = encoding.ifBlank { "默认编码" }
        val patternText = txtPattern.ifBlank { "不限" }
        val coverText = if (coverReplace) "替换封面" else "保留封面"
        val dedupeText = if (dedupe) "判重跳过" else "不判重"
        return "编码 $encodingText；匹配 $patternText；$coverText；$dedupeText"
    }
}
