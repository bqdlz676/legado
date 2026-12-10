package io.legado.app.ui.code

/**
 * 代码块语言别名归一器：纯函数、零平台依赖，把围栏信息串里的语言标识换算成规范名。
 *
 * 为什么存在：高亮引擎 / 分词器只认稳定规范名，而写作侧常写短别名（js、kt、py…）、
 * 大小写混用；本件在入口处把标识归一为规范名，并把未知、空标识、非法、超长四类边界
 * 显式落成 [LangAliasState] 分支，不抛异常、不猜语言、不把未知标识静默当纯文本高亮。
 *
 * 与 WB07 分工：`CodeSegmenter` 按规范名做词法分词，本件只做语言标识归一；
 * 与 WB24 分工：`CodeWrapper` 管折行排版，本件不碰行序列；两者互不引用、可独立单测。
 */
object LangAliasResolver {

    /** 允许出现在语言标识里的字符：ASCII 字母、数字、下划线、连字符、点、加号、井号。 */
    private val IDENTIFIER_PATTERN = Regex("^[A-Za-z0-9_.+#-]+\$")

    /** 别名表：规范名为键侧，别名集合含规范名自身；表序固定，输出不依赖 hash 遍历序。 */
    private val KNOWN_LANGUAGES: List<LangAliasEntry> = buildKnownLanguages()

    /** 小写别名 → 条目反查表；构造一次后只读，同输入恒得同输出。 */
    private val BY_ALIAS: Map<String, LangAliasEntry> = buildReverseTable()

    /**
     * 归一单个语言标识。
     *
     * @param raw 原始标识（可能为 null 或空白）。
     * @param config 阈值配置，缺省取 [AliasConfig.default]。
     * @return sealed 归一状态；空标识 / 未知 / 非法 / 超长各走对应分支并带原因。
     */
    fun resolve(raw: String?, config: AliasConfig = AliasConfig.default): LangAliasState {
        val trimmed = raw?.trim().orEmpty()

        if (trimmed.isEmpty()) {
            return LangAliasState.EmptyIdentifier(
                reason = "语言标识为空：按上下文（代码块位置 / 相邻语言）推断，本件不猜测具体语言",
            )
        }

        if (trimmed.length > config.maxIdentifierChars) {
            return LangAliasState.Rejected(
                reason = AliasRejectReason.TOO_LONG,
                detail = "标识长度 ${trimmed.length} 超过上限 ${config.maxIdentifierChars} 码元：「$trimmed」",
            )
        }

        if (!IDENTIFIER_PATTERN.matches(trimmed)) {
            val illegal = illegalChars(trimmed)
            return LangAliasState.Rejected(
                reason = AliasRejectReason.ILLEGAL_CHARACTER,
                detail = "标识含非法字符 $illegal（仅允许字母 / 数字 / _ - . + #）：「$trimmed」",
            )
        }

        val key = trimmed.lowercase()
        val entry = BY_ALIAS[key]
            ?: return LangAliasState.FallbackPlainText(
                raw = raw,
                reason = "语言标识「$trimmed」不在已知集（${knownCanonicals()}），整段按纯文本回落、不高亮",
            )

        return if (entry.canonical == key) {
            LangAliasState.Normalized(entry.canonical, entry.highlightable)
        } else {
            LangAliasState.AliasHit(trimmed, entry.canonical, entry.highlightable)
        }
    }

    /**
     * 批量归一：按输入顺序返回等长状态序列，逐条独立归一，不合并、不去重。
     *
     * @param ids 待归一标识序列（元素可为 null）。
     * @param config 阈值配置，缺省取 [AliasConfig.default]。
     * @return 与 `ids` 同序、等长的 [LangAliasState] 列表。
     */
    fun resolveAll(ids: List<String?>, config: AliasConfig = AliasConfig.default): List<LangAliasState> =
        ids.map { resolve(it, config) }

    /** 已知规范名清单（小写、表内固定序），用于回退原因里说明支持集口径。 */
    private fun knownCanonicals(): String =
        KNOWN_LANGUAGES.joinToString(" / ") { it.canonical }

    /** 挑出标识里落在允许集之外的字符，去重后按首次出现序列出。 */
    private fun illegalChars(raw: String): List<Char> =
        raw.toList().filter { it !in ALLOWED_CHARS }.distinct()

    /** 允许字符集合，与 [IDENTIFIER_PATTERN] 同一口径，供非法字符逐字对账。 */
    private val ALLOWED_CHARS: Set<Char> = buildSet {
        addAll('a'..'z')
        addAll('A'..'Z')
        addAll('0'..'9')
        addAll("_-.+#".toSet())
    }

    /** 构造别名表：每条规范名带别名集合与可高亮标记。 */
    private fun buildKnownLanguages(): List<LangAliasEntry> = listOf(
        LangAliasEntry("js", setOf("js", "javascript", "node", "nodejs", "mjs"), highlightable = true),
        LangAliasEntry("typescript", setOf("ts", "typescript", "tsx"), highlightable = true),
        LangAliasEntry("kotlin", setOf("kt", "kotlin", "kts"), highlightable = true),
        LangAliasEntry("python", setOf("py", "python", "py3", "python3"), highlightable = true),
        LangAliasEntry("bash", setOf("sh", "bash", "shell", "zsh", "shellscript"), highlightable = true),
        LangAliasEntry("yaml", setOf("yml", "yaml"), highlightable = true),
        LangAliasEntry("markdown", setOf("md", "markdown", "mdx"), highlightable = true),
        LangAliasEntry("java", setOf("java"), highlightable = true),
        LangAliasEntry("json", setOf("json"), highlightable = true),
        LangAliasEntry("c", setOf("c", "h"), highlightable = true),
        LangAliasEntry("cpp", setOf("cpp", "c++", "cc", "cxx", "hpp", "hh"), highlightable = true),
        LangAliasEntry("go", setOf("go", "golang"), highlightable = true),
        LangAliasEntry("rust", setOf("rs", "rust"), highlightable = true),
        LangAliasEntry("sql", setOf("sql"), highlightable = true),
        LangAliasEntry("xml", setOf("xml", "html", "htm"), highlightable = true),
        LangAliasEntry("plaintext", setOf("plaintext", "text", "txt", "plain"), highlightable = false),
    )

    /** 反查表：每个别名（小写）指向同一共享条目，避免条目被多 key 复制造成口径漂移。 */
    private fun buildReverseTable(): Map<String, LangAliasEntry> = buildMap {
        KNOWN_LANGUAGES.forEach { entry ->
            entry.aliases.forEach { alias ->
                put(alias.lowercase(), entry)
            }
        }
    }
}

/**
 * 归一状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道
 * 归一表细节；迁移规则固定为「复位 → 空标识」「归一请求 → [LangAliasResolver.resolve]」。
 */
object LangAliasMachine {

    /** 初始状态：空标识待推断态。 */
    fun initial(): LangAliasState =
        LangAliasState.EmptyIdentifier(reason = "初始态：尚未载入语言标识，按上下文推断")

    /**
     * 按事件迁移到下一状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[LangAliasEvent.Reset] 恒回到空标识空态。
     */
    fun reduce(state: LangAliasState, event: LangAliasEvent): LangAliasState = when (event) {
        is LangAliasEvent.Reset -> LangAliasState.EmptyIdentifier(
            reason = "复位：上一轮归一结果已清空",
        )
        is LangAliasEvent.Resolve -> LangAliasResolver.resolve(event.raw)
    }
}
