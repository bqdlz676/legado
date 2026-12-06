package io.legado.app.core.i18n.text

/**
 * 文案键规范化纯计算件：点分键（如 `book.chapter.title`）的分隔符归一、空白折叠、首尾点剥离。
 *
 * 为什么归 core/i18n/text：外层只传原始键串进来，本件按固定口径产出可回源的规范键；
 * 不读资源文件、不碰平台 Locale、不持全局状态（纯度闸：禁 android/androidx/java.io/
 * java.time/协程/日志/随机/系统钟）。同输入两次调用结果逐字一致。
 *
 * 口径：先 trim 首尾空白；内部连续空白 / 下划线 / 斜杠 / 反斜杠 / 连字符 / 冒号 / 点
 * 统一归为单点；连续点折叠为单点；剥离首尾点；归一后为空串落 [Mark.INVALID]，
 * 不猜默认键名、不返回空白态。
 */
object TextKeyNormalizer {

    /** 规范化标记：PLAIN 归一后仍有有效键；INVALID 归一成空串，不可作键用。 */
    enum class Mark { PLAIN, INVALID }

    /**
     * 归一中间结构：[canonical] 规范点分键；[segments] 点分段（空段已滤除）；
     * [mark] 合法性标记，调用方须先看标记再拿 canonical 入表。
     */
    data class NormalizedKey(
        val canonical: String,
        val segments: List<String>,
        val mark: Mark,
    )

    /** 分隔符探针：空白、下划线、斜杠、反斜杠、连字符、冒号、点都视作层级分隔，统一归点。 */
    private val SEPARATOR_REGEX: Regex = Regex("[\\s_/\\\\:.-]+")

    /**
     * 规范入口：纯函数。空串 / 纯空白 / 全由分隔符构成的串落 [Mark.INVALID]，
     * 返回空 canonical 与空 segments，不抛异常给上层。
     */
    fun normalize(raw: String): NormalizedKey {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return NormalizedKey(canonical = "", segments = emptyList(), mark = Mark.INVALID)
        }
        val collapsed = SEPARATOR_REGEX.replace(trimmed, ".")
        val stripped = collapsed.trim('.')
        if (stripped.isEmpty()) {
            return NormalizedKey(canonical = "", segments = emptyList(), mark = Mark.INVALID)
        }
        val segments = stripped.split('.').filter { it.isNotEmpty() }
        return NormalizedKey(canonical = stripped, segments = segments, mark = Mark.PLAIN)
    }
}
