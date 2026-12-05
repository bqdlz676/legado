package io.legado.app.core.a2.isbn2

/**
 * 书号核验核心件：ISBN-10 / ISBN-13 / ISSN 校验位核验、失败定位、前缀归一挂接。
 *
 * 为什么定位到下标而不是只给“不合法”：著录整改时编辑需要直接跳到出错字符；
 * 整段判废会让录入者无从下手，逐字符留痕才能在复核表里逐条销号。
 */
object IsbnValidator2 {

    /** ISBN-13 已知 EAN 前缀段。 */
    private val KNOWN_EAN_PREFIX = setOf("978", "979")

    /**
     * 核验一条书号。
     * @param raw 待核验原文，可带 ISBN / ISSN 标号与连字符变体
     */
    fun validate(raw: String): IsbnRead2 {
        val label = IsbnNormalize2.detectLabel(raw)
        val norm = IsbnNormalize2.normalize(raw)
        val digits = norm.digits

        if (digits.isEmpty()) {
            return invalid(IsbnFormat2.UNKNOWN, "", -1, IsbnIssueKind2.EMPTY, "剥离标号与分隔符后为空")
        }

        // 字符级扫描：X 只能落在末位，其余位必须是数字。
        digits.forEachIndexed { i, ch ->
            if (ch == 'X' && i != digits.lastIndex) {
                return invalid(IsbnFormat2.UNKNOWN, digits, i, IsbnIssueKind2.BAD_X_POSITION, "X 只能出现在末位")
            }
            if (!ch.isDigit() && ch != 'X') {
                return invalid(IsbnFormat2.UNKNOWN, digits, i, IsbnIssueKind2.NON_DIGIT, "含非法字符")
            }
        }

        val format = when {
            label == IsbnLabelHint2.ISSN -> IsbnFormat2.ISSN
            digits.length == 13 -> IsbnFormat2.ISBN13
            digits.length == 10 -> IsbnFormat2.ISBN10
            digits.length == 8 -> IsbnFormat2.ISSN
            else -> IsbnFormat2.UNKNOWN
        }

        return when (format) {
            IsbnFormat2.ISBN13 -> verifyIsbn13(digits, norm.clamped)
            IsbnFormat2.ISBN10 -> verifyIsbn10(digits, norm.clamped)
            IsbnFormat2.ISSN -> verifyIssn(digits, norm.clamped)
            IsbnFormat2.UNKNOWN -> invalid(
                IsbnFormat2.UNKNOWN, digits, -1,
                IsbnIssueKind2.WRONG_LENGTH, "位数不符任何已知形态"
            )
        }
    }

    private fun verifyIsbn13(digits: String, clamped: Boolean): IsbnRead2 {
        if (digits.length == 12) {
            // 缺末位校验位：推定补全，标 ASSUMED，回执挂推定值。
            val check = IsbnNormalize2.checkDigitIsbn13(digits)
            val canonical = digits + check
            return IsbnRead2(
                format = IsbnFormat2.ISBN13,
                canonical = canonical,
                checkDigit = check,
                prefix = IsbnNormalize2.prefixOf(IsbnFormat2.ISBN13, digits),
                mark = IsbnMark2.ASSUMED,
                issue = null,
            )
        }
        if (digits.length != 13) {
            return invalid(IsbnFormat2.ISBN13, digits, -1, IsbnIssueKind2.WRONG_LENGTH, "ISBN-13 应为 13 位")
        }
        val prefix = digits.substring(0, 3)
        if (prefix !in KNOWN_EAN_PREFIX) {
            return invalid(IsbnFormat2.ISBN13, digits, 0, IsbnIssueKind2.BAD_PREFIX, "EAN 前缀不在已知段 978/979")
        }
        val sum = digits.foldIndexed(0) { i, acc, d ->
            acc + (d - '0') * (if (i % 2 == 0) 1 else 3)
        }
        if (sum % 10 != 0) {
            return invalid(IsbnFormat2.ISBN13, digits, digits.lastIndex, IsbnIssueKind2.BAD_CHECK_DIGIT, "ISBN-13 校验位不符")
        }
        return pass(IsbnFormat2.ISBN13, digits, digits.last(), prefix, clamped)
    }

    private fun verifyIsbn10(digits: String, clamped: Boolean): IsbnRead2 {
        if (digits.length == 9) {
            val check = IsbnNormalize2.checkDigitIsbn10(digits)
            val canonical = digits + check
            return IsbnRead2(
                format = IsbnFormat2.ISBN10,
                canonical = canonical,
                checkDigit = check,
                prefix = IsbnNormalize2.prefixOf(IsbnFormat2.ISBN10, digits),
                mark = IsbnMark2.ASSUMED,
                issue = null,
            )
        }
        if (digits.length != 10) {
            return invalid(IsbnFormat2.ISBN10, digits, -1, IsbnIssueKind2.WRONG_LENGTH, "ISBN-10 应为 10 位")
        }
        val sum = digits.foldIndexed(0) { i, acc, ch ->
            val v = if (ch == 'X') 10 else ch - '0'
            acc + v * (10 - i)
        }
        if (sum % 11 != 0) {
            return invalid(IsbnFormat2.ISBN10, digits, digits.lastIndex, IsbnIssueKind2.BAD_CHECK_DIGIT, "ISBN-10 校验位不符")
        }
        return pass(IsbnFormat2.ISBN10, digits, digits.last(), IsbnNormalize2.prefixOf(IsbnFormat2.ISBN10, digits), clamped)
    }

    private fun verifyIssn(digits: String, clamped: Boolean): IsbnRead2 {
        if (digits.length == 7) {
            val check = IsbnNormalize2.checkDigitIssn(digits)
            val canonical = digits + check
            return IsbnRead2(
                format = IsbnFormat2.ISSN,
                canonical = canonical,
                checkDigit = check,
                prefix = IsbnNormalize2.prefixOf(IsbnFormat2.ISSN, digits),
                mark = IsbnMark2.ASSUMED,
                issue = null,
            )
        }
        if (digits.length != 8) {
            return invalid(IsbnFormat2.ISSN, digits, -1, IsbnIssueKind2.WRONG_LENGTH, "ISSN 应为 8 位")
        }
        val sum = digits.foldIndexed(0) { i, acc, ch ->
            val v = if (ch == 'X') 10 else ch - '0'
            acc + v * (8 - i)
        }
        if (sum % 11 != 0) {
            return invalid(IsbnFormat2.ISSN, digits, digits.lastIndex, IsbnIssueKind2.BAD_CHECK_DIGIT, "ISSN 校验位不符")
        }
        return pass(IsbnFormat2.ISSN, digits, digits.last(), IsbnNormalize2.prefixOf(IsbnFormat2.ISSN, digits), clamped)
    }

    private fun pass(
        format: IsbnFormat2,
        canonical: String,
        check: Char,
        prefix: String,
        clamped: Boolean,
    ): IsbnRead2 = IsbnRead2(
        format = format,
        canonical = canonical,
        checkDigit = check,
        prefix = prefix,
        mark = if (clamped) IsbnMark2.CLAMPED else IsbnMark2.PLAIN,
        issue = null,
    )

    private fun invalid(
        format: IsbnFormat2,
        canonical: String,
        at: Int,
        kind: IsbnIssueKind2,
        detail: String,
    ): IsbnRead2 = IsbnRead2(
        format = format,
        canonical = canonical,
        checkDigit = null,
        prefix = IsbnNormalize2.prefixOf(format, canonical),
        mark = IsbnMark2.INVALID,
        issue = IsbnIssue2(kind, at, detail),
    )
}
