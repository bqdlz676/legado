package io.legado.app.core.source.rulecheck.field

/**
 * 规则字段目标类型口径；纯字符串形态判定，不做赋值转换、不抛异常。
 *
 * 〔纯函数承诺〕matches 同入参同输出，不读时钟、不打日志、不调随机数。
 */
enum class FieldType {
    /** 任意非空白文本；空白串判负，缺失与否交由必填规则单独报告。 */
    STRING,

    /** 十进制整数，可带前导负号；小数、空白、字母判负，避免上层按 Long 解析时歧义。 */
    INT,

    /** 布尔字面量，仅小写 true / false；大小写混写判负，口径收紧便于稳定落库。 */
    BOOLEAN,

    /** 可编译正则：Regex 构造不抛异常即视为合法形态；不校验分组引用语义。 */
    REGEX,

    /** 选择器串：此处只判非空白形态，前缀归约交 selector 包负责。 */
    SELECTOR,

    /** JSON 片段：只做花括号/方括号配平粗检，不引入 JSON 解析器。 */
    JSON;

    /** 判定原始串是否符合本类型；raw 为 null 时按空白处理。 */
    fun matches(raw: String): Boolean = when (this) {
        STRING -> raw.isNotBlank()
        INT -> INT_RE.matches(raw)
        BOOLEAN -> raw == "true" || raw == "false"
        REGEX -> runCatching { Regex(raw) }.isSuccess
        SELECTOR -> raw.isNotBlank()
        JSON -> isBalancedJson(raw)
    }

    private companion object {
        /** 整数口径：可选负号 + 纯数字；不接受千分位、小数与正负号混杂。 */
        val INT_RE = Regex("-?[0-9]+")

        /** 括号配平粗检：闭括号先于开括号，或终值计数不为零，均判为配平失败。 */
        fun isBalancedJson(raw: String): Boolean {
            var braces = 0
            var brackets = 0
            raw.forEach { ch ->
                when (ch) {
                    '{' -> braces++
                    '}' -> braces--
                    '[' -> brackets++
                    ']' -> brackets--
                }
                if (braces < 0 || brackets < 0) return false
            }
            return braces == 0 && brackets == 0
        }
    }
}
