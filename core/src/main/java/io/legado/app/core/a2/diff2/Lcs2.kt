package io.legado.app.core.a2.diff2

/**
 * 公共前后缀裁剪与最长公共子序列辅助内核（纯算：只吃 CharSequence / String）。
 *
 * 为什么单列辅助件：前后缀裁剪是 O(n) 形态收口，LCS 是 O(n·m) 动态规划；
 * 差异内核只消费裁剪结果与 DP 表，表结构与口径收口在本件便于单测对账。
 */
object Lcs2 {

    /** 公共前缀字数；逐字比对到首个分歧点。 */
    fun commonPrefix(a: CharSequence, b: CharSequence): Int {
        val n = minOf(a.length, b.length)
        var k = 0
        while (k < n && a[k] == b[k]) k++
        return k
    }

    /** 公共后缀字数；从末位反向比对到首个分歧点。 */
    fun commonSuffix(a: CharSequence, b: CharSequence): Int {
        val n = minOf(a.length, b.length)
        var k = 0
        while (k < n && a[a.length - 1 - k] == b[b.length - 1 - k]) k++
        return k
    }

    /** LCS 长度；空串返 0。 */
    fun lcsLength(a: String, b: String): Int = lcsTable(a, b)[a.length][b.length]

    /**
     * LCS 动态规划表；`dp[i][j]` 为 a 前 i 字与 b 前 j 字的 LCS 长度。
     * 表宽高为 (a.length+1) × (b.length+1)，首行首列恒 0。
     */
    fun lcsTable(a: String, b: String): Array<IntArray> {
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                dp[i][j] = if (a[i - 1] == b[j - 1]) {
                    dp[i - 1][j - 1] + 1
                } else {
                    maxOf(dp[i - 1][j], dp[i][j - 1])
                }
            }
        }
        return dp
    }
}
