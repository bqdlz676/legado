package io.legado.app.core.a2.trie2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 插入 / 查询 / 删除正常，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：重复插入已在表内的词，按已存在推定留痕，不重复计词。
 * - [CLAMPED] 越界钳制态：删除命中的只是一条非终端前缀（词不存在），钳制为
 *   仅留路径、不删子树。
 * - [INVALID] 非法输入态：空串 / 纯空白入参；删除路径在表内完全不存在。回执留痕不改表。
 */
enum class TrieMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 前缀查询回执。
 *
 * @param prefix 查询前缀原文
 * @param matched 前缀下全部完整词，按字典序升序
 * @param longest 最长前缀匹配结果（无匹配为 null）
 * @param mark 回执标记
 */
data class TrieQuery2(
    val prefix: String,
    val matched: List<String>,
    val longest: String?,
    val mark: TrieMark2,
)
