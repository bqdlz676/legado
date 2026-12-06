package io.legado.app.core.goal.progress.judge

import kotlin.math.min

/**
 * 达成判定纯计算内核：完成度 = 已读 / 目标，超额封顶 100%；缺记录按 0 计并标「未记录」。
 *
 * 纯函数、确定性：同入参两次调用结果一致；无 I/O、无线程、无随机、不读系统钟。
 * 目标清洗在上游 target 包完成，本件只做除零防御，不回写目标值。
 */
object JudgeAdvisor {

    /**
     * 判定单周期达成。
     *
     * 为什么未记录先短路：缺数据时完成度无意义，直接出 `NOT_RECORDED`，不参与达标/部分/未达成分支。
     *
     * @param reading 已读输入；[JudgeReading.recorded] = false → 状态 `NOT_RECORDED`、read = 0、ratio = 0。
     * @param target 生效目标值；≤0 防御性兜底为 1，保证除零安全。
     */
    fun evaluate(reading: JudgeReading, target: Long): JudgeCompletion {
        val safeTarget = if (target > 0) target else 1L

        if (!reading.recorded) {
            return JudgeCompletion(
                status = JudgeStatus.NOT_RECORDED,
                target = safeTarget,
                read = 0L,
                ratio = 0.0,
                capped = false,
            )
        }

        val read = if (reading.amount > 0L) reading.amount else 0L
        val rawRatio = read.toDouble() / safeTarget.toDouble()
        val capped = read > safeTarget
        // 超额封顶：完成度最高 100%；封顶标记单独留痕，调用侧可识别「超额完成」。
        val ratio = min(rawRatio, 1.0)
        val status = when {
            read >= safeTarget -> JudgeStatus.ACHIEVED
            read > 0L -> JudgeStatus.PARTIAL
            else -> JudgeStatus.NOT_ACHIEVED
        }
        return JudgeCompletion(
            status = status,
            target = safeTarget,
            read = read,
            ratio = ratio,
            capped = capped,
        )
    }
}
