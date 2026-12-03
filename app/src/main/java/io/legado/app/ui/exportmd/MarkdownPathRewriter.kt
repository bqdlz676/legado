package io.legado.app.ui.exportmd

/**
 * WB333 · Markdown 导出图片路径重写与缺图占位裁决器（纯函数，零平台依赖）。
 *
 * 为什么归 ui 侧纯内核：重写规则只吃「图片清单 + 目标目录 + 占位模板」三份入参，
 * 出「重写映射 + 占位裁决」；不碰落盘、不查文件系统、不读真图、不抛运行时异常，
 * 同一输入两次裁决逐字段一致（幂等）。接线层负责真图拷贝与 Markdown 回填，本器只出确定结论。
 *
 * 校验顺序：清单空闸 → 目标目录空白闸 → 目标目录穿越闸 → 条目畸形 / 穿越闸 → 逐条分类裁决。
 */
object MarkdownPathRewriter {

    /** 占位文案模板内的文件名令牌；替换为来源路径的末段文件名。 */
    const val PLACEHOLDER_TOKEN: String = "{name}"

    /** 落盘名同名避让序号后缀格式；首个同名不加后缀。 */
    private const val SUFFIX_FORMAT: String = "(%d)"

    /** 外链 URI 判定：`scheme://` 形态，scheme 字母开头，可含字母数字加号点减号。 */
    private val EXTERNAL_SCHEME_REGEX = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")

    /**
     * 主入口：按图片清单出重写映射与占位裁决（纯函数）。
     *
     * @param refs 待裁决图片引用清单；空清单落 [MarkdownPathVerdict.EmptyImageList]。
     * @param targetDir 导出 Markdown 相对图片目录的前缀；纯空白落 [MarkdownPathVerdict.BlankTargetDir]。
     * @param placeholderTemplate 缺图占位模板；含 [PLACEHOLDER_TOKEN] 令牌；存在缺图条目时不能为空。
     * @return [MarkdownPathVerdict.Rewritten] 或五类封闭失败分支；禁 null。
     */
    fun rewrite(
        refs: List<MarkdownImageRef>,
        targetDir: String,
        placeholderTemplate: String,
    ): MarkdownPathVerdict {
        if (refs.isEmpty()) {
            return MarkdownPathVerdict.EmptyImageList("图片清单为空，无可重写条目")
        }

        val dir = targetDir.trim()
        if (dir.isEmpty()) {
            return MarkdownPathVerdict.BlankTargetDir("目标目录为空或纯空白，无法拼相对前缀")
        }
        if (pathTraverses(dir)) {
            return MarkdownPathVerdict.TraversalPath("目标目录含上级穿越段 ..，整次裁决拒绝")
        }

        refs.forEach { ref ->
            if (ref.source.isBlank()) {
                return MarkdownPathVerdict.MalformedSource("清单条目地址为空白，整次裁决拒绝")
            }
            if (isAbsoluteLocal(ref.source)) {
                return MarkdownPathVerdict.MalformedSource(
                    "条目「${ref.source}」为本地绝对路径，越出相对引用范围，拒绝",
                )
            }
            if (pathTraverses(ref.source)) {
                return MarkdownPathVerdict.TraversalPath(
                    "条目「${ref.source}」含上级穿越段 ..，拒绝出映射",
                )
            }
        }

        val missing = refs.filter { !isExternal(it.source) && !it.present }
        if (missing.isNotEmpty() && placeholderTemplate.isBlank()) {
            return MarkdownPathVerdict.MissingWithoutPlaceholder(
                "存在 ${missing.size} 条缺图条目却未给占位模板，缺图去向无法裁决",
            )
        }

        val occurrences = refs.groupingBy { it.source }.eachCount()
        val usedStoredNames = mutableSetOf<String>()
        val mappings = mutableListOf<MarkdownImageMapping>()
        val notes = mutableListOf<String>()
        val seenSources = mutableSetOf<String>()

        refs.forEach { ref ->
            if (!seenSources.add(ref.source)) {
                return@forEach
            }
            val count = occurrences[ref.source] ?: 1
            when {
                isExternal(ref.source) -> {
                    mappings += MarkdownImageMapping.ExternalRetained(ref.source)
                }
                !ref.present -> {
                    mappings += MarkdownImageMapping.MissingPlaceholder(
                        source = ref.source,
                        placeholder = fillPlaceholder(placeholderTemplate, basename(ref.source)),
                        occurrences = count,
                    )
                    notes += "缺图占位：「${ref.source}」按模板落占位文案，不拷贝本地图"
                }
                else -> {
                    val storedName = uniqueStoredName(ref.source, usedStoredNames)
                    mappings += MarkdownImageMapping.LocalRewritten(
                        source = ref.source,
                        storedName = storedName,
                        rewrittenPath = joinPath(dir, storedName),
                        occurrences = count,
                    )
                    if (count > 1) {
                        notes += "重复引用：「${ref.source}」出现 $count 次，只重写一次"
                    }
                }
            }
        }

        return MarkdownPathVerdict.Rewritten(
            targetDir = dir,
            mappings = mappings.toList(),
            notes = notes.toList(),
        )
    }

    /** 外链判定：scheme:// 形态 URI；其余一律按本地相对路径处理。 */
    private fun isExternal(source: String): Boolean =
        EXTERNAL_SCHEME_REGEX.containsMatchIn(source.trim())

    /** 按分隔段识别上级穿越：任一段落等于 `..` 即命中。 */
    private fun pathTraverses(path: String): Boolean =
        path.split('/', '\\').any { it == ".." }

    /** 本地绝对路径判定：前导斜杠 / 反斜杠；越出相对引用范围，拒绝收纳。 */
    private fun isAbsoluteLocal(source: String): Boolean =
        source.startsWith('/') || source.startsWith('\\')

    /** 取末段文件名：先按正斜杠切，再按反斜杠切；空尾段继续回退到上一分隔。 */
    private fun basename(source: String): String {
        val trimmed = source.trimEnd('/').trimEnd('\\')
        val afterSlash = trimmed.substringAfterLast('/')
        return afterSlash.substringAfterLast('\\')
    }

    /** 落盘名避让：主干加序号后缀；扩展名保留在末段点之后，点文件不切扩展名。 */
    private fun uniqueStoredName(source: String, used: MutableSet<String>): String {
        val raw = basename(source)
        val dotIndex = raw.lastIndexOf('.')
        val stem = if (dotIndex <= 0) raw else raw.substring(0, dotIndex)
        val extension = if (dotIndex <= 0) "" else raw.substring(dotIndex)
        if (raw !in used) {
            used += raw
            return raw
        }
        var suffixNo = 2
        var candidate = composeName(stem, extension, suffixNo)
        while (candidate in used) {
            suffixNo += 1
            candidate = composeName(stem, extension, suffixNo)
        }
        used += candidate
        return candidate
    }

    /** 拼避让落盘名：主干 + 序号后缀 + 扩展名。 */
    private fun composeName(stem: String, extension: String, suffixNo: Int): String =
        stem + SUFFIX_FORMAT.format(suffixNo) + extension

    /** 拼相对引用路径：目录尾斜杠归一只留一个，再接落盘名。 */
    private fun joinPath(dir: String, name: String): String =
        dir.trimEnd('/') + "/" + name

    /** 模板令牌替换：令牌未出现时原样返回模板。 */
    private fun fillPlaceholder(template: String, name: String): String =
        template.replace(PLACEHOLDER_TOKEN, name)
}
