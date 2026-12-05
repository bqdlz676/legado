package io.legado.app.core.a2.diff2

/**
 * 文本差异内核（纯算：只吃 String，无 IO / 流 / 线程 / 可变全局）。
 *
 * 流程：先裁公共前缀 / 后缀，中段跑 LCS 回溯出 KEEP / DELETE / INSERT 片段，
 * 相邻同操作块合并；任一串超出 [maxLcs] 预算时降级为整段替换，不跑完整 DP。
 */
object Diff2 {

    /** LCS 默认预算：串长超过即降级，避免长文 DP 占住排版线程。 */
    private const val DEFAULT_MAX_LCS = 64

    /**
     * 计算新旧串差异。
     * @param maxLcs LCS 长度预算；非正判 INVALID 并兜底整段替换
     */
    fun diff(old: String, new: String, maxLcs: Int = DEFAULT_MAX_LCS): DiffResult2 {
        if (old.isEmpty() && new.isEmpty()) {
            return DiffResult2(emptyList(), 0, 0, 0, false, DiffMark2.ASSUMED)
        }
        if (maxLcs <= 0) {
            return DiffResult2(wholeReplace(old, new), 0, 0, 0, true, DiffMark2.INVALID)
        }

        val prefix = Lcs2.commonPrefix(old, new)
        val suffix = minOf(Lcs2.commonSuffix(old, new), minOf(old.length, new.length) - prefix)
        val oldMid = old.substring(prefix, old.length - suffix)
        val newMid = new.substring(prefix, new.length - suffix)

        if (old.length > maxLcs || new.length > maxLcs) {
            // 阈值降级：预算内不追求细粒度片段，整段删旧插新，标 CLAMPED。
            return DiffResult2(wholeReplace(old, new), prefix, suffix, 0, true, DiffMark2.CLAMPED)
        }

        val blocks = mergeBlocks(backtrack(oldMid, newMid, prefix))
        return DiffResult2(
            blocks = blocks,
            commonPrefix = prefix,
            commonSuffix = suffix,
            lcsLength = Lcs2.lcsLength(oldMid, newMid) + prefix + suffix,
            degraded = false,
            mark = DiffMark2.PLAIN,
        )
    }

    /** 合并相邻同操作块：文本拼接、区间外延；跨操作块保持独立。 */
    fun mergeBlocks(blocks: List<DiffBlock2>): List<DiffBlock2> {
        val out = ArrayList<DiffBlock2>()
        for (block in blocks) {
            val last = out.lastOrNull()
            if (last != null && last.op == block.op) {
                out[out.size - 1] = last.copy(
                    oldEnd = block.oldEnd,
                    newEnd = block.newEnd,
                    text = last.text + block.text,
                )
            } else {
                out.add(block)
            }
        }
        return out
    }

    /** LCS 回溯：从 DP 表末端倒推，产出未合并的差异块；下标回贴前缀偏移。 */
    private fun backtrack(oldMid: String, newMid: String, prefix: Int): List<DiffBlock2> {
        val table = Lcs2.lcsTable(oldMid, newMid)
        val reversed = ArrayList<DiffBlock2>()
        var i = oldMid.length
        var j = newMid.length
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && oldMid[i - 1] == newMid[j - 1] -> {
                    reversed.add(
                        DiffBlock2(DiffOp2.KEEP, prefix + i - 1, prefix + i, prefix + j - 1, prefix + j, oldMid[i - 1].toString())
                    )
                    i--; j--
                }
                i > 0 && (j == 0 || table[i - 1][j] >= table[i][j - 1]) -> {
                    reversed.add(
                        DiffBlock2(DiffOp2.DELETE, prefix + i - 1, prefix + i, prefix + j, prefix + j, oldMid[i - 1].toString())
                    )
                    i--
                }
                else -> {
                    reversed.add(
                        DiffBlock2(DiffOp2.INSERT, prefix + i, prefix + i, prefix + j - 1, prefix + j, newMid[j - 1].toString())
                    )
                    j--
                }
            }
        }
        return reversed.reversed()
    }

    /** 整段替换回执：旧串整块 DELETE，新串整块 INSERT。 */
    private fun wholeReplace(old: String, new: String): List<DiffBlock2> {
        val blocks = ArrayList<DiffBlock2>()
        if (old.isNotEmpty()) {
            blocks.add(DiffBlock2(DiffOp2.DELETE, 0, old.length, 0, 0, old))
        }
        if (new.isNotEmpty()) {
            blocks.add(DiffBlock2(DiffOp2.INSERT, old.length, old.length, 0, new.length, new))
        }
        return blocks
    }
}
