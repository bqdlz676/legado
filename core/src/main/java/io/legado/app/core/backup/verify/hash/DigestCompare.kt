package io.legado.app.core.backup.verify.hash

/**
 * 摘要恒定时间比较：防计时侧信道；长度不等直接 false。
 *
 * 为什么不短路：普通逐字节比对遇首个不同即返回，耗时随前缀命中长度变化，可被计时
 * 观测反推摘要前缀；本件无论是否一致都扫完整个数组，差值累计到最后才裁决。长度
 * 不等直接 false：宽度不同的摘要不可能相等，短摘要不参与逐字节扫描。
 */
object DigestCompare {

    /**
     * 恒定时间比较两段摘要。
     *
     * @return 长度相等且逐字节全同才 true；任一为 null 或长度不等均 false。
     */
    fun constantTimeEquals(a: ByteArray?, b: ByteArray?): Boolean {
        if (a == null || b == null) return false
        if (a.size != b.size) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].toInt() xor b[i].toInt())
        }
        return diff == 0
    }
}
