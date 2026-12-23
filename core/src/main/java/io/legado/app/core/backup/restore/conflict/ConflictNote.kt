package io.legado.app.core.backup.restore.conflict

/**
 * 给用户的冲突说明短句生成：恒非空，必指明哪一侧胜出。
 */
object ConflictNote {

    /**
     * 生成单字段说明。实体名 / 字段名空白时用兜底词，杜绝空串与空白句。
     *
     * @param entity 实体名；空白落兜底词「实体」。
     * @param field 字段名；空白落兜底词「字段」。
     * @param winner 胜出来源；说明中明确写出「本地」或「远端」。
     * @param kind 冲突性质，决定裁决依据措辞。
     */
    fun forField(entity: String, field: String, winner: PickSource, kind: ConflictKind): String {
        val entityName = entity.ifBlank { "实体" }
        val fieldName = field.ifBlank { "字段" }
        val side = when (winner) {
            PickSource.LOCAL -> "本地"
            PickSource.REMOTE -> "远端"
        }
        val basis = when (kind) {
            ConflictKind.LOCAL_UPDATED -> "本地较新"
            ConflictKind.REMOTE_UPDATED -> "远端较新"
            ConflictKind.BOTH_UPDATED -> "双边均有更新，按较新裁决"
            ConflictKind.ONE_SIDE_MISSING -> "一侧缺失，取在场记录"
        }
        val sentence = "$entityName · $fieldName：$basis，采用${side}记录"
        return sentence.ifBlank { "冲突已按默认规则裁决，保留本地记录" }
    }
}
