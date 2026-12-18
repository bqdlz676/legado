package io.legado.app.core.search.defaults

/**
 * kill switch 占位输入框模型：内置默认数据缺失 / 损坏时回落到此模型。
 *
 * 口径冻结：placeholder 非空、enabled=true、可输入；此态下不白屏、不抛异常，
 * 用户仍可直接输入检索词，由上层搜索链路接管。
 */
data class PlaceholderInputModel(
    val placeholder: String,
    val enabled: Boolean = true,
    val readonly: Boolean = false,
) {
    companion object {
        /** 缺省兜底占位框；placeholder 为通用检索引导，永不返回空串。 */
        fun fallback(): PlaceholderInputModel = PlaceholderInputModel(
            placeholder = "输入书名或关键词",
            enabled = true,
            readonly = false,
        )
    }
}
