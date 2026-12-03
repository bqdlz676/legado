package io.legado.app.ui.dict

/**
 * 词条复制格式拼装纯函数拼装器（无状态、无平台依赖；同输入两次调用结论逐字段一致）。
 *
 * 为什么存在：把 [DictCopyState] 两出口的拼装与裁剪规则从展示层抽成可单测的纯规则：不联网、不读
 * 系统时钟、不就地改入参；拼装结果幂等，释义 / 例句按输入原序，不依赖 hash 序。
 *
 * 〔拼装管线，顺序固定便于回源〕
 * 1. 受理闸：档位未知 → [DictCopyRejectReason.UNKNOWN_TIER]；词头空白 → [DictCopyRejectReason.BLANK_HEADWORD]；
 *    释义全空 → [DictCopyRejectReason.EMPTY_SENSES]。
 * 2. 字段闸：词头 / 音标 / 词性 / 每条释义 / 每条例句长度超 [DictCopyLimits.MAX_FIELD_LENGTH] →
 *    [DictCopyRejectReason.FIELD_TOO_LONG]，不静默截断单字段。
 * 3. 省略：音标 / 词性为空白段时省略该段，并记入 `omittedFields`，顺序固定。
 * 4. 例句裁剪：例句超 [DictCopyLimits.MAX_EXAMPLE_COUNT] 保留前段，`truncated` 置 `true`，被裁例句不静默丢弃。
 * 5. 分档拼装：纯文本用全角分隔符；Markdown 用加粗 / 斜体 / 项目列表 / 引用块。
 * 6. 总长闸：拼装文本超 [DictCopyLimits.MAX_TOTAL_LENGTH] → [DictCopyRejectReason.TOTAL_TOO_LONG]。
 *
 * 〔分工边界〕本件只把已选定词条的字段拼成文本；查词命中定位归 [DictHitLocator]，候选匹配归
 * [DictLookupState]，互链跳转归 [LinkJumpMachine]，分组归 [DictGroupMachine]。本件不查词、不比版本、
 * 不做互链，也不接剪贴板写入（宿主取 [DictCopyState.Assembled.text] 后自行调剪贴板工具）。
 */
object DictCopyComposer {

    /**
     * 拼装主入口：纯函数，把「词条字段 + 档位」裁决成 [DictCopyState] 两态之一；不修改入参集合与字符串。
     *
     * @param entry 词条字段集合，未裁剪
     * @param tier 输出档位；`null` 落档位未知拒绝
     * @return [DictCopyState.Assembled] / [DictCopyState.Rejected]
     */
    fun compose(entry: DictCopyEntry, tier: DictCopyTier?): DictCopyState {
        if (tier == null) {
            return DictCopyState.Rejected(
                headword = entry.headword,
                reasonCode = DictCopyRejectReason.UNKNOWN_TIER,
                reason = "复制档位未知：未指定纯文本 / Markdown 档，不猜测默认档",
            )
        }
        if (entry.headword.isBlank()) {
            return DictCopyState.Rejected(
                headword = entry.headword,
                reasonCode = DictCopyRejectReason.BLANK_HEADWORD,
                reason = "词头为空白，不发起复制拼装",
            )
        }

        val senses = entry.senses.map { it.trim() }.filter { it.isNotEmpty() }
        if (senses.isEmpty()) {
            return DictCopyState.Rejected(
                headword = entry.headword,
                reasonCode = DictCopyRejectReason.EMPTY_SENSES,
                reason = "释义为空：无可拼装的义项",
            )
        }
        val examples = entry.examples.map { it.trim() }.filter { it.isNotEmpty() }

        fieldCheck(entry, senses, examples)?.let { return it }

        val omitted = mutableListOf<DictCopyField>()
        val phonetic = entry.phonetic?.trim().orEmpty()
        val partOfSpeech = entry.partOfSpeech?.trim().orEmpty()
        if (phonetic.isEmpty()) omitted += DictCopyField.PHONETIC
        if (partOfSpeech.isEmpty()) omitted += DictCopyField.PART_OF_SPEECH

        val truncated = examples.size > DictCopyLimits.MAX_EXAMPLE_COUNT
        val keptExamples = if (truncated) {
            examples.take(DictCopyLimits.MAX_EXAMPLE_COUNT)
        } else {
            examples
        }

        val text = render(
            tier = tier,
            headword = entry.headword.trim(),
            phonetic = phonetic,
            partOfSpeech = partOfSpeech,
            senses = senses,
            examples = keptExamples,
        )
        if (text.length > DictCopyLimits.MAX_TOTAL_LENGTH) {
            return DictCopyState.Rejected(
                headword = entry.headword,
                reasonCode = DictCopyRejectReason.TOTAL_TOO_LONG,
                reason = "拼装文本 ${text.length} 字符，超上限 ${DictCopyLimits.MAX_TOTAL_LENGTH}；整段拒绝，不静默截断总长",
            )
        }

        return DictCopyState.Assembled(
            headword = entry.headword,
            text = text,
            actualLength = text.length,
            truncated = truncated,
            omittedFields = omitted.toList(),
        )
    }

    /**
     * 字段闸：任一可受理字段超长即返回拒绝态；`null` 表示全部字段在限内。
     *
     * @param entry 原始词条（词头 / 音标 / 词性取原值裁剪判定）
     * @param senses 已去空白、剔空的释义
     * @param examples 已去空白、剔空的例句
     */
    private fun fieldCheck(
        entry: DictCopyEntry,
        senses: List<String>,
        examples: List<String>,
    ): DictCopyState.Rejected? {
        if (entry.headword.trim().length > DictCopyLimits.MAX_FIELD_LENGTH) {
            return rejectField(entry.headword, "词头")
        }
        entry.phonetic?.trim()?.let {
            if (it.length > DictCopyLimits.MAX_FIELD_LENGTH) return rejectField(entry.headword, "音标")
        }
        entry.partOfSpeech?.trim()?.let {
            if (it.length > DictCopyLimits.MAX_FIELD_LENGTH) return rejectField(entry.headword, "词性")
        }
        senses.forEach { sense ->
            if (sense.length > DictCopyLimits.MAX_FIELD_LENGTH) return rejectField(entry.headword, "释义")
        }
        examples.forEach { example ->
            if (example.length > DictCopyLimits.MAX_FIELD_LENGTH) return rejectField(entry.headword, "例句")
        }
        return null
    }

    /** 单字段超长拒绝：原因说明带上限数值与字段标签，供上层提示定位。 */
    private fun rejectField(headword: String, label: String): DictCopyState.Rejected =
        DictCopyState.Rejected(
            headword = headword,
            reasonCode = DictCopyRejectReason.FIELD_TOO_LONG,
            reason = "${label}超单字段上限 ${DictCopyLimits.MAX_FIELD_LENGTH}；整段拒绝，不静默截断单字段",
        )

    /** 分档拼装：两档共用释义 / 例句输入顺序，分隔符与标记按档显式切换。 */
    private fun render(
        tier: DictCopyTier,
        headword: String,
        phonetic: String,
        partOfSpeech: String,
        senses: List<String>,
        examples: List<String>,
    ): String = when (tier) {
        DictCopyTier.PLAIN_TEXT -> renderPlain(headword, phonetic, partOfSpeech, senses, examples)
        DictCopyTier.MARKDOWN -> renderMarkdown(headword, phonetic, partOfSpeech, senses, examples)
    }

    /** 纯文本档：词头行全角「／」分隔，释义「· 」前缀，例句「例：」前缀，无 Markdown 符号。 */
    private fun renderPlain(
        headword: String,
        phonetic: String,
        partOfSpeech: String,
        senses: List<String>,
        examples: List<String>,
    ): String {
        val header = buildList {
            add(headword)
            if (phonetic.isNotEmpty()) add(phonetic)
            if (partOfSpeech.isNotEmpty()) add(partOfSpeech)
        }.joinToString(" ／ ")
        val body = buildList {
            add(header)
            senses.forEach { add("· $it") }
            examples.forEach { add("例：$it") }
        }
        return body.joinToString("\n")
    }

    /** Markdown 档：词头加粗，音标 / 词性斜体，释义项目列表，例句引用块。 */
    private fun renderMarkdown(
        headword: String,
        phonetic: String,
        partOfSpeech: String,
        senses: List<String>,
        examples: List<String>,
    ): String {
        val header = buildList {
            add("**$headword**")
            if (phonetic.isNotEmpty()) add("*$phonetic*")
            if (partOfSpeech.isNotEmpty()) add("*$partOfSpeech*")
        }.joinToString(" ")
        val body = buildList {
            add(header)
            senses.forEach { add("- $it") }
            examples.forEach { add("> $it") }
        }
        return body.joinToString("\n")
    }
}
