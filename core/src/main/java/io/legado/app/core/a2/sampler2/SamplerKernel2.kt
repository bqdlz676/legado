package io.legado.app.core.a2.sampler2

import kotlin.random.Random

/**
 * 采样分片内核：等距采样、分层采样、固定种子可复现、分片边界与余数分配。
 *
 * 纯算口径：入参不可变，出参只读回执；不读系统时钟、不联网、不做 IO、不持线程、
 * 无可变全局。随机源必须由调用方注入种子（[Random] 以种子构造），同种子同序列可复现。
 * 本层只做下标与边界规划；元素内容、权重抽样由上层带入。
 */
object SamplerKernel2 {

    /**
     * 等距采样：在 n 个源位置中等距取 k 个下标。
     *
     * - n ≤ 0 或 k ≤ 0：INVALID，空回执。
     * - k > n：钳制 k = n，标 CLAMPED（取全部源位置）。
     * - k = 1：取中点 n / 2 作为代表点。
     * - k > 1：第 i 个落点为 `(i * (n - 1)) / (k - 1)`，首尾固定落在 0 与 n - 1；
     *   当 `(n - 1)` 不能被 `(k - 1)` 整除时，相邻间距不均，标 ASSUMED（最近邻推定）。
     */
    fun equispace(n: Int, k: Int): SampleReport2 {
        if (n <= 0 || k <= 0) return SampleReport2(emptyList(), SampleMark2.INVALID, 0L)

        var count = k
        var mark = SampleMark2.PLAIN
        if (count > n) {
            count = n
            mark = SampleMark2.CLAMPED
        }

        val indices = ArrayList<Int>(count)
        if (count == 1) {
            indices.add(n / 2)
        } else {
            val uneven = (n - 1) % (count - 1) != 0
            for (i in 0 until count) {
                indices.add((i * (n - 1)) / (count - 1))
            }
            if (uneven && mark == SampleMark2.PLAIN) mark = SampleMark2.ASSUMED
        }

        val slots = indices.mapIndexed { i, idx -> SampleSlot2(i, idx, mark) }
        return SampleReport2(slots, mark, 0L)
    }

    /**
     * 分层采样：把 [0, n) 切成 k 个层，每层取一个代表点；层内偏移由注入种子的
     * [Random] 决定，种子相同、层数相同则落点逐位复现。
     *
     * - n ≤ 0 或 k ≤ 0：INVALID，空回执。
     * - k > n：钳制 k = n，标 CLAMPED，每层恰一名。
     * - 余数分配：base = n / k，rem = n % k；前 rem 层各多载一名，与分片口径一致。
     * - 层大小为 1 时偏移固定 0，不消耗随机源。
     */
    fun stratified(n: Int, k: Int, seed: Long): SampleReport2 {
        if (n <= 0 || k <= 0) return SampleReport2(emptyList(), SampleMark2.INVALID, seed)

        var count = k
        var mark = SampleMark2.PLAIN
        if (count > n) {
            count = n
            mark = SampleMark2.CLAMPED
        }

        val base = n / count
        val rem = n % count
        val slots = ArrayList<SampleSlot2>(count)
        var cursor = 0
        for (s in 0 until count) {
            val size = base + if (s < rem) 1 else 0
            val offset = if (size <= 1) 0 else Random(seed + s).nextInt(size)
            slots.add(SampleSlot2(s, cursor + offset, mark))
            cursor += size
        }
        return SampleReport2(slots, mark, seed)
    }

    /**
     * 分片规划：把 n 个位置切成 m 片，输出闭开区间边界。
     *
     * - n ≤ 0 或 m ≤ 0：INVALID，空回执。
     * - base = n / m，rem = n % m；余数 1 依次前置分给前 rem 片，
     *   本片 `size = base + (1 if i < rem else 0)`，首尾相接覆盖 [0, n)。
     * - 片数多于源长时尾部出现 size = 0 的空片，边界合法、不报错。
     */
    fun shardPlan(n: Int, m: Int): ShardReport2 {
        if (n <= 0 || m <= 0) return ShardReport2(emptyList(), n, SampleMark2.INVALID)

        val base = n / m
        val rem = n % m
        val shards = ArrayList<Shard2>(m)
        var cursor = 0
        for (i in 0 until m) {
            val size = base + if (i < rem) 1 else 0
            shards.add(Shard2(i, cursor, cursor + size, size, i < rem))
            cursor += size
        }
        return ShardReport2(shards, n, SampleMark2.PLAIN)
    }
}
