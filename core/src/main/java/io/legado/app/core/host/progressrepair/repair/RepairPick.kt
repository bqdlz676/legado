package io.legado.app.core.host.progressrepair.repair

import io.legado.app.core.host.progressrepair.detect.AnomalyKind
import io.legado.app.core.host.progressrepair.detect.AnomalyThreshold
import io.legado.app.core.host.progressrepair.detect.ProgressSnapshot

/**
 * 挑选结果。
 *
 * @property option 选定档位；[decided] 为 false 时该档仅表示"保持不动"的占位选择。
 * @property decided true 表示依据异常类型与阈值给出了明确修复档位；false 表示两侧均不可信，挑不出档位，保持不动。
 * @property reason 挑选理由；非空，报告层直接引用。
 */
data class PickResult(
    val option: RepairOption,
    val decided: Boolean,
    val reason: String,
)

/**
 * 按异常类型与阈值挑选修复档位。挑不出可信档位时保持不动（[PickResult.decided] = false）并说明原因。
 * 纯计算，不改写任何原记录。
 */
object RepairPick {

    fun pick(
        kind: AnomalyKind,
        previous: ProgressSnapshot?,
        current: ProgressSnapshot?,
        threshold: AnomalyThreshold,
    ): PickResult {
        if (previous == null) {
            return PickResult(RepairOption.ADOPT_NEW, true, "无旧进度可对照，采用新记录作为初始进度")
        }
        return when (kind) {
            AnomalyKind.CHAPTER_BACKWARD -> {
                val chapterDrop = previous.chapter - (current?.chapter ?: previous.chapter)
                return when {
                    chapterDrop > threshold.regressChapterLag ->
                        PickResult(
                            RepairOption.KEEP_OLD,
                            true,
                            "章序大幅回退 $chapterDrop 章（超过容差 ${threshold.regressChapterLag} 章），保留旧进度",
                        )
                    chapterDrop > 0 ->
                        PickResult(
                            RepairOption.MIDDLE,
                            true,
                            "章序小幅回退 $chapterDrop 章（容差内），取新旧章序与下标折中",
                        )
                    else ->
                        PickResult(
                            RepairOption.KEEP_OLD,
                            true,
                            "同章下标退步未构成章序回退，保留旧进度并复核下标位置",
                        )
                }
            }

            AnomalyKind.INDEX_OUT_OF_RANGE -> {
                val oldValid = RepairGuard.isValid(previous, maxChapter = previous.totalChapters)
                return if (oldValid) {
                    PickResult(RepairOption.KEEP_OLD, true, "新记录下标越界，旧进度仍有效，保留旧进度")
                } else {
                    PickResult(RepairOption.KEEP_OLD, false, "新旧两侧进度均不可信，挑不出修复档位，保持不动待人工核对")
                }
            }

            AnomalyKind.STALLED ->
                PickResult(
                    RepairOption.ADOPT_NEW,
                    true,
                    "位置长期未推进，采用更新时刻的记录刷新时间戳，位置保持不变",
                )

            AnomalyKind.CHAPTER_SHRINK ->
                PickResult(
                    RepairOption.KEEP_OLD,
                    true,
                    "目录章数缩水属目录异常，不按新目录回退已读位置，保留旧进度",
                )
        }
        return PickResult(RepairOption.KEEP_OLD, false, "异常类型未覆盖，保持不动待人工核对")
    }
}
