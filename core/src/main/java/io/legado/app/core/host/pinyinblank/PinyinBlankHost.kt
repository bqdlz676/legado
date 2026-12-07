package io.legado.app.core.host.pinyinblank

/**
 * 空态判定 Host：条目为空 / 输入为空 / 无命中三种空态 -> 文案键 + 建议。
 * 判定优先级：条目为空 > 查询为空 > 无命中 > 命中正常分支。
 * 纯 JVM 字符串处理，不用正则，不取系统时间，不依赖其他包。
 */
class PinyinBlankHost {

    /**
     * 按场景解析空态。
     * @param entry   待检索条目（书名/作者索引源）
     * @param query   用户查询输入
     * @param matched 上一匹配层给出的命中标记
     * @param nowMs   调用时刻毫秒戳，由外层传入
     */
    fun resolve(entry: String, query: String, matched: Boolean, nowMs: Long): PinyinBlankState {
        if (entry.isBlank()) {
            return PinyinBlankState.Empty(
                kind = BlankKind.EntryEmpty,
                copyKey = KEY_ENTRY_EMPTY,
                suggestion = COPY_BOOK.getValue(KEY_ENTRY_EMPTY),
                nowMs = nowMs
            )
        }
        if (query.isBlank()) {
            return PinyinBlankState.Empty(
                kind = BlankKind.QueryEmpty,
                copyKey = KEY_QUERY_EMPTY,
                suggestion = COPY_BOOK.getValue(KEY_QUERY_EMPTY),
                nowMs = nowMs
            )
        }
        if (!matched) {
            return PinyinBlankState.Empty(
                kind = BlankKind.NoHit,
                copyKey = KEY_NO_HIT,
                suggestion = COPY_BOOK.getValue(KEY_NO_HIT),
                nowMs = nowMs
            )
        }
        return PinyinBlankState.Ready(
            copyKey = KEY_OK,
            suggestion = COPY_BOOK.getValue(KEY_OK),
            nowMs = nowMs
        )
    }

    /**
     * 仅凭文案键查表：登记命中返回 Ready，未登记返回 Degraded 并给通用回退建议。
     */
    fun byKey(copyKey: String, nowMs: Long): PinyinBlankState {
        val suggestion = COPY_BOOK[copyKey]
        return if (suggestion == null) {
            PinyinBlankState.Degraded(
                copyKey = copyKey,
                fallback = FALLBACK_SUGGESTION,
                nowMs = nowMs
            )
        } else {
            PinyinBlankState.Ready(copyKey = copyKey, suggestion = suggestion, nowMs = nowMs)
        }
    }

    private companion object {
        const val KEY_ENTRY_EMPTY = "pinyin.blank.entry_empty"
        const val KEY_QUERY_EMPTY = "pinyin.blank.query_empty"
        const val KEY_NO_HIT = "pinyin.blank.no_hit"
        const val KEY_OK = "pinyin.match.ok"
        const val FALLBACK_SUGGESTION = "暂无可用建议，请稍后再试"

        /** 文案键 -> 建议文案内置表（离线可用，不读资源文件） */
        val COPY_BOOK: Map<String, String> = mapOf(
            KEY_ENTRY_EMPTY to "条目为空，请先导入书籍或作者",
            KEY_QUERY_EMPTY to "输入首字母或汉字开始检索",
            KEY_NO_HIT to "未找到匹配结果，换个关键词试试",
            KEY_OK to "已为你命中对应条目"
        )
    }
}
