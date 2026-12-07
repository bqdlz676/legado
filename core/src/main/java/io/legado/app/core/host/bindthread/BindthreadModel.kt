package io.legado.app.core.host.bindthread

/**
 * 锁线装订线量几何输入。
 * quires 帖数（一折为一帖）；pagesPerSig 每帖页数；threadDiameter 线径（纯整数长度单位）。
 * 为什么线径进几何：每帖穿绕长度与单道可承载帖数都随线径缩放，缺了它只能粗估。
 */
data class BindthreadInput(
    val quires: Int,
    val pagesPerSig: Int,
    val threadDiameter: Int
)

/**
 * 锁线耗线结果四态，禁 null。
 * Ready 给出每帖线长、总耗线、锁线道数、折层数与单道承载帖数；
 * Degraded 帖过薄仍给数但提示易散；Empty 无帖或无页；Failed 入参非法。
 */
sealed class BindthreadResult {
    data class Ready(
        val perSigThread: Int,
        val totalThread: Int,
        val lockPasses: Int,
        val foldLayers: Int,
        val capacityPerPass: Int
    ) : BindthreadResult()

    data class Degraded(
        val perSigThread: Int,
        val totalThread: Int,
        val lockPasses: Int,
        val reasonKey: String
    ) : BindthreadResult()

    data class Empty(
        val reasonKey: String
    ) : BindthreadResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BindthreadResult()
}

/** 锁线档位：线径落在哪个常用区间，供壳层选线材标签，取值固定不许扩成自由串。 */
object BindthreadGauge {
    const val FINE = "fine"
    const val REGULAR = "regular"
    const val ROUGH = "rough"
    const val NONE = "none"
}
