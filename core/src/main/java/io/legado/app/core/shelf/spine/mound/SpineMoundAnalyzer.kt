package io.legado.app.core.shelf.spine.mound

import kotlin.math.max
import kotlin.math.min

/**
 * 地形隆起门面 · 多书成丘的坡面采样、邻域平滑与峰值指认（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出平滑采样点、丘峰与高差数值；坡面绘制、3D 隆起归接线层另单。
 *
 * 口径顺序：空列表闸 → 脊高负值闸 → 平坦判定（高差 ≤ 阈值不产伪丘）→ 邻域滑动平均 →
 * 采样序列 → 峰值取最高书（并列按 x 最小兜底）。任一非法维度落 [SpineMoundResult.InsufficientData]。
 */
object SpineMoundAnalyzer {

    /**
     * 对一架子书脊做隆起分析。
     * @param books 书脊序列；调用方应已按横向位置排好，本件保持输入次序。
     * @return 三态互斥结果：成丘 / 平坦 / 数据不足。
     */
    fun analyze(books: List<SpineMoundBook>): SpineMoundResult {
        // 空列表闸：无书不成丘；不留空采样壳，交回数据不足分支由上层兜空态。
        if (books.isEmpty()) {
            return SpineMoundResult.InsufficientData(
                "书脊序列为空，无坡面可采样；须上层先回传书架书籍",
            )
        }
        // 负值闸：脊高为负说明高度口径错乱；不按 0 高静默兜底。
        books.forEach { book ->
            if (book.height < 0f) {
                return SpineMoundResult.InsufficientData(
                    "书 ${book.id} 脊高 ${book.height}（负），地形口径非法；须上层回传非负脊高",
                )
            }
        }

        // 原始高差：平坦判定只看原始脊高离散度，平滑会抹平小起伏，不能拿平滑后值判平坦。
        var rawMax = books.first().height
        var rawMin = books.first().height
        books.forEach { book ->
            rawMax = max(rawMax, book.height)
            rawMin = min(rawMin, book.height)
        }
        val relief = rawMax - rawMin

        // 平坦闸：高差在阈值内视为平地，不隆起伪丘；本态不出峰、不出采样序列。
        if (relief <= SpineMoundConstants.FLAT_DELTA) {
            return SpineMoundResult.Flat(
                "全架脊高高差 $relief 格 ≤ 平坦阈值 ${SpineMoundConstants.FLAT_DELTA} 格，" +
                    "按平坦区处理，不产生伪丘",
            )
        }

        // 邻域滑动平均：窗口半径 R，边界按可用邻域平均，不补零；
        // 补零会让架缘脊高被拉低成假谷，故越界只收窄窗口。
        val radius = SpineMoundConstants.SMOOTH_RADIUS
        val smoothed = books.mapIndexed { index, _ ->
            val lo = max(0, index - radius)
            val hi = min(books.size - 1, index + radius)
            var sum = 0f
            var count = 0
            for (j in lo..hi) {
                sum += books[j].height
                count++
            }
            sum / count
        }

        // 坡面采样：每本书一个采样点，位置回传原值，高度取平滑值。
        val samples = books.mapIndexed { index, book ->
            SpineRidgeSample(x = book.x, smoothedHeight = smoothed[index])
        }

        // 峰值指认：按原始脊高取最高书（平滑只用于坡面采样，不挪峰位）；并列时取 x 最小者
        // 兜底，同一份输入两次推演不换峰。
        var peakIndex = 0
        books.forEachIndexed { index, book ->
            val current = book.height
            val best = books[peakIndex].height
            when {
                current > best -> peakIndex = index
                current == best && book.x < books[peakIndex].x -> peakIndex = index
            }
        }
        val peakBook = books[peakIndex]
        val peak = SpineMoundPeak(
            bookId = peakBook.id,
            peakHeight = peakBook.height,
            centerX = peakBook.x,
        )

        return SpineMoundResult.Mounded(
            samples = samples,
            peak = peak,
            relief = relief,
        )
    }
}
