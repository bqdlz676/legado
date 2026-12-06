package io.legado.app.core.shelf.spine.mound

/**
 * 地形隆起 · 结果模型（不可变纯数据）。
 * 为什么结果分三态：成丘 / 平坦 / 数据不足互斥，禁 `null` 兜底；坡面只出采样数值，不绘图。
 */

/**
 * 坡面采样点（不可变）。
 * @param x 横向位置（格），回传输入位置原值。
 * @param smoothedHeight 邻域平滑后的脊高（格）；供接线层画坡面，本件不做插值渲染。
 */
data class SpineRidgeSample(
    val x: Float,
    val smoothedHeight: Float,
)

/**
 * 丘峰标记（不可变）：成丘时坡面最高处对应的那本书。
 * @param bookId 峰值书标识；并列取 x 最小者，消除并列抖动。
 * @param peakHeight 峰值书原始脊高（格）；平滑只用于坡面采样，不改动峰高。
 * @param centerX 峰值书横向位置（格）。
 */
data class SpineMoundPeak(
    val bookId: String,
    val peakHeight: Float,
    val centerX: Float,
)

/** 封闭结果：成丘 / 平坦 / 数据不足 三态互斥，禁 `null`。 */
sealed class SpineMoundResult {

    /**
     * 成丘：坡面采样序列 + 丘峰 + 原始高差。
     * @param samples 平滑后坡面采样点，次序与输入一致。
     * @param peak 丘峰标记。
     * @param relief 原始脊高高差（max - min，格）；> [SpineMoundConstants.FLAT_DELTA] 才进本态。
     */
    data class Mounded(
        val samples: List<SpineRidgeSample>,
        val peak: SpineMoundPeak,
        val relief: Float,
    ) : SpineMoundResult()

    /** 平坦：全架高差在阈值内，不隆起伪丘；不带峰、不带采样壳，避免视觉侧凭空造坡。 */
    data class Flat(
        val reason: String,
    ) : SpineMoundResult()

    /** 数据不足 / 规格非法：空列表、脊高为负等；上层须先补数据，不得猜默认地形兜底。 */
    data class InsufficientData(
        val reason: String,
    ) : SpineMoundResult()
}
