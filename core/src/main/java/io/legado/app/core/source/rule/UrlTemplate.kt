package io.legado.app.core.source.rule

/**
 * URL 模板：把 `{key}` 占位符按变量表展开为最终地址（纯字符串替换，纯 JVM）。
 *
 * 〔分工边界〕本件只做占位符替换与绝对地址判定，**不实现 HTML / JSON 解析器，
 * 不做 URL 编码、不发请求、不读网络**；变量缺失时替换为空串而不是抛异常，
 * 缺哪些键由 [missingVars] 另行列出，供上层在摘要里提示。抓取与编码归接线层。
 *
 * 〔纯函数承诺〕同入参同输出：不持有可变状态、不读时钟、不打日志、不调随机数；
 * 入参 [raw] 与 [vars] 均不被修改。
 *
 * @param raw 模板原文，占位符写法为单层花括号 `{key}`；不支持嵌套花括号与默认值语法
 */
data class UrlTemplate(val raw: String) {

    /**
     * 按变量表展开模板：`{key}` 命中表内键则替换为对应值；表内缺失的键替换为空串，
     * 不抛异常、不保留花括号原样。
     *
     * @param vars 键值表；键存在但值为空串视为已提供，不计入缺失
     * @return 展开后的字符串
     */
    fun render(vars: Map<String, String>): String =
        PLACEHOLDER.replace(raw) { match ->
            vars[match.groupValues[1]] ?: ""
        }

    /**
     * 列出模板中出现、但变量表未提供的键；按首次出现顺序去重。
     *
     * 判定口径：表中 `containsKey` 为假才算缺失；值为空串的键不算缺失。
     */
    fun missingVars(vars: Map<String, String>): List<String> =
        placeholders().filter { !vars.containsKey(it) }.distinct()

    /**
     * 是否为绝对地址：原文以 `http://` 或 `https://` 开头（大小写按协议小写口径判定）。
     * 相对路径、协议相对地址 `//host/...`、空白前缀均返回 false。
     */
    fun isAbsolute(): Boolean =
        raw.startsWith("http://") || raw.startsWith("https://")

    /** 模板中全部占位键，按出现顺序；重复出现的键保留重复，交由 [missingVars] 去重。 */
    private fun placeholders(): List<String> =
        PLACEHOLDER.findAll(raw).map { it.groupValues[1] }.toList()

    private companion object {
        /** 单层花括号占位符：键内不允许再出现花括号；正则只做字面扫描，不做嵌套展开。 */
        val PLACEHOLDER: Regex = Regex("\\{([^{}]+)}")
    }
}
