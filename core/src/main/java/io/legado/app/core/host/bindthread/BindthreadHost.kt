package io.legado.app.core.host.bindthread

/**
 * 锁线装订线量几何宿主。
 * 为什么单独算：每帖线长、总耗线、锁线道数必须共用同一套线径与折层口径，
 * 分开算会出现"单帖够长、总线不够缝"的对不上。
 * 适用条件：纯整数内存几何，不做 IO，不取系统时钟。
 */
class BindthreadHost {

    fun resolve(input: BindthreadInput): BindthreadResult {
        if (input.threadDiameter <= 0) {
            return BindthreadResult.Failed(CODE_ILLEGAL_DIAMETER, KEY_ILLEGAL_DIAMETER)
        }
        if (input.pagesPerSig < 0) {
            return BindthreadResult.Failed(CODE_ILLEGAL_PAGES, KEY_ILLEGAL_PAGES)
        }
        if (input.quires < 0) {
            return BindthreadResult.Failed(CODE_ILLEGAL_QUIRES, KEY_ILLEGAL_QUIRES)
        }
        if (input.quires == 0) {
            return BindthreadResult.Empty(KEY_NO_QUIRE)
        }
        if (input.pagesPerSig == 0) {
            return BindthreadResult.Empty(KEY_NO_PAGE)
        }
        val layers = foldLayers(input.pagesPerSig)
        val perSig = perSignatureLength(input.pagesPerSig, input.threadDiameter)
        val total = totalThreadLength(input.quires, input.pagesPerSig, input.threadDiameter)
        val capacity = capacityPerPass(input.threadDiameter)
        val passes = lockPasses(input.quires, input.threadDiameter)
        if (input.pagesPerSig < THIN_SIG_PAGES) {
            return BindthreadResult.Degraded(perSig, total, passes, KEY_THIN_SIG)
        }
        return BindthreadResult.Ready(
            perSigThread = perSig,
            totalThread = total,
            lockPasses = passes,
            foldLayers = layers,
            capacityPerPass = capacity
        )
    }

    /** 折层数：一帖对折一次，页数对半成层；页数为奇数时向下取整，余页并入末层。 */
    fun foldLayers(pagesPerSig: Int): Int {
        if (pagesPerSig <= 0) return 0
        return pagesPerSig / 2
    }

    /**
     * 每帖线长：每层穿脊一次再回绕一次，故乘 2；以线径为长度单位。
     * 参数非法给 0，不抛异常，除法前先判零。
     */
    fun perSignatureLength(pagesPerSig: Int, threadDiameter: Int): Int {
        if (pagesPerSig <= 0 || threadDiameter <= 0) return 0
        val layers = pagesPerSig / 2
        return layers * 2 * threadDiameter
    }

    /** 总耗线：每帖线长乘帖数，另加起针结与收尾结各四径的余量。 */
    fun totalThreadLength(quires: Int, pagesPerSig: Int, threadDiameter: Int): Int {
        if (quires <= 0 || pagesPerSig <= 0 || threadDiameter <= 0) return 0
        val perSig = perSignatureLength(pagesPerSig, threadDiameter)
        val tail = threadDiameter * TAIL_DIAMETERS
        return perSig * quires + tail
    }

    /** 单道锁线可承载帖数：线径越粗单道承载越少；标定常数 2000，除前判零，兜底至少 1。 */
    fun capacityPerPass(threadDiameter: Int): Int {
        if (threadDiameter <= 0) return 0
        val raw = THREAD_CAPACITY_BASE / threadDiameter
        return if (raw < 1) 1 else raw
    }

    /** 锁线道数：按单道承载向上取整；无帖给 0，参数非法给 0。 */
    fun lockPasses(quires: Int, threadDiameter: Int): Int {
        if (quires <= 0 || threadDiameter <= 0) return 0
        val capacity = capacityPerPass(threadDiameter)
        return (quires + capacity - 1) / capacity
    }

    /** 线材档位：线径 ≤24 细线，≤48 常规，其余粗线；非法给 NONE。 */
    fun gaugeOf(threadDiameter: Int): String {
        if (threadDiameter <= 0) return BindthreadGauge.NONE
        return when {
            threadDiameter <= FINE_MAX -> BindthreadGauge.FINE
            threadDiameter <= REGULAR_MAX -> BindthreadGauge.REGULAR
            else -> BindthreadGauge.ROUGH
        }
    }

    /** 起结余量：供壳层单独展示备线缓冲，口径与 [totalThreadLength] 一致。 */
    fun tailAllowance(threadDiameter: Int): Int {
        if (threadDiameter <= 0) return 0
        return threadDiameter * TAIL_DIAMETERS
    }

    companion object {
        const val CODE_ILLEGAL_DIAMETER = 1
        const val CODE_ILLEGAL_PAGES = 2
        const val CODE_ILLEGAL_QUIRES = 3

        const val KEY_ILLEGAL_DIAMETER = "bind.thread.illegal_diameter"
        const val KEY_ILLEGAL_PAGES = "bind.thread.illegal_pages"
        const val KEY_ILLEGAL_QUIRES = "bind.thread.illegal_quires"
        const val KEY_NO_QUIRE = "bind.thread.no_quire"
        const val KEY_NO_PAGE = "bind.thread.no_page"
        const val KEY_THIN_SIG = "bind.thread.thin_sig"

        private const val THREAD_CAPACITY_BASE = 2000
        private const val TAIL_DIAMETERS = 8
        private const val THIN_SIG_PAGES = 4
        private const val FINE_MAX = 24
        private const val REGULAR_MAX = 48
    }
}
