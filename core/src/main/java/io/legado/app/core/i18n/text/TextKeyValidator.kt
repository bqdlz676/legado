package io.legado.app.core.i18n.text

/**
 * 文案键字符合法性校验与兜底件：非法字符替换留痕，产出可入表的规范键。
 *
 * 为什么独立成件：规范化只折叠分隔符，本件负责字符集口径；两件职责分开，
 * 后续调字符集只改本件。纯 JVM 纯函数，不读资源、不碰平台 API。
 *
 * 合法字符口径：ASCII 字母 `A-Za-z`、数字 `0-9`、层级点 `.`；其余字符（空格、
 * 中文、符号等）替换为连字符 `-`，非法字符按首现序去重留在 [illegalChars] 留痕；
 * 替换剥净后为空串落 [Status.INVALID]，不凭空造键名。
 */
object TextKeyValidator {

    /** 校验状态：VALID 原串全合法；SANITIZED 有非法字符已兜底替换；INVALID 兜底后为空。 */
    enum class Status { VALID, SANITIZED, INVALID }

    /**
     * 校验回执：[canonical] 兜底后键名；[status] 三态互斥；[illegalChars] 检出的
     * 非法字符（去重、首现序）；[reason] 人读留痕，供上层解释为何走兜底。
     */
    data class ValidationResult(
        val canonical: String,
        val status: Status,
        val illegalChars: List<String>,
        val reason: String,
    )

    /**
     * 合法字符集探针：逐字符匹配。点是层级分隔符；下划线与连字符是资源键的常规词内连接符
     * （`book_chapter_1`、`skin-ink-gold` 这类既有命名遍地都是），一并保留，避免把正常键洗成别的名字。
     */
    private val LEGAL_CHAR_REGEX: Regex = Regex("[A-Za-z0-9._-]")

    /** 校验入口：空白串直接 INVALID；逐字符扫描，非法字符替换为 `-` 并留痕。 */
    fun validate(raw: String): ValidationResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return ValidationResult(
                canonical = "",
                status = Status.INVALID,
                illegalChars = emptyList(),
                reason = "键为空或全空白，无可校验字符",
            )
        }

        val illegal = linkedSetOf<String>()
        val builder = StringBuilder(trimmed.length)
        for (ch in trimmed) {
            if (LEGAL_CHAR_REGEX.matches(ch.toString())) {
                builder.append(ch)
            } else {
                illegal.add(ch.toString())
                builder.append('-')
            }
        }

        val canonical = builder.toString().trim('-', '.')
        if (canonical.isEmpty()) {
            return ValidationResult(
                canonical = "",
                status = Status.INVALID,
                illegalChars = illegal.toList(),
                reason = "去掉非法字符后键名为空串",
            )
        }

        val status = if (illegal.isEmpty()) Status.VALID else Status.SANITIZED
        val reason = if (status == Status.VALID) {
            "键字符全部合法"
        } else {
            "非法字符已替换为连字符：${illegal.joinToString(", ")}"
        }
        return ValidationResult(canonical, status, illegal.toList(), reason)
    }
}
