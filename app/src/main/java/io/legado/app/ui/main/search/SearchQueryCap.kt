package io.legado.app.ui.main.search

/**
 * 查询词长度收口（纯 JVM）：归一化之后、进 LIKE 与高亮之前，一律先过这里。
 *
 * 为什么单独抽：旧实现把截断写在 `InkSearchViewModel.capQuery` 私有方法里，
 * 纯 JVM 单测够不着，只能在仪器测试里验——而「输入 200 字会被截到 50」是本线
 * 明写的边界，必须可机器断言。抽出来后渲染层与编排层同一口径，不再各截一次。
 *
 * 口径：只截不裁语义——超出 [SearchTokens.QUERY_MAX_LEN] 取前缀，不报错、不拒绝输入；
 * 空白串原样返回，交由调用方判「空词不检索」。
 */
object SearchQueryCap {

    /**
     * @param normalized 已归一化（去首尾空白、压缩内部空白）的查询词
     * @return 长度不超过 [SearchTokens.QUERY_MAX_LEN] 的查询词
     */
    fun cap(normalized: String): String =
        if (normalized.length > SearchTokens.QUERY_MAX_LEN) {
            normalized.substring(0, SearchTokens.QUERY_MAX_LEN)
        } else {
            normalized
        }

    /**
     * 输入框层截断：允许用户往框里打超过上限的字吗？不允许。
     *
     * 为什么在输入层也截一次：只在检索前截，输入框里仍显示 200 字，用户会以为搜了整个长句，
     * 实际只搜了前 50 字——画面与检索口径错位。输入层按同一上限收口，超出的字符直接不落状态。
     */
    fun accepts(candidate: String): Boolean = candidate.length <= SearchTokens.QUERY_MAX_LEN
}
