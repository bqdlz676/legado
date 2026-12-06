package io.legado.app.core.a11y.speech

/**
 * 朗读进度播报文本生成内核：给定当前单元序、单元总数与剩余字数，产出「第 X 段，共 Y 段，还剩 Z 分钟」播报句。
 *
 * 为什么需要它：朗读过程中读屏 / 语音需要周期性报进度，剩余时长必须按阅读速度折算成分钟；
 * 本件只做整数与字符串运算，速度缺失或非法时走内置兜底速度并留痕，不读时钟、不接 TTS、
 * 不引平台 API。剩余字数与速度只参与估算，不回溯真实朗读历史。
 *
 * 〔兜底口径〕阅读速度为 `null`、≤ 0 或非有限量时，回落到 [DEFAULT_SPEED_CHARS_PER_MIN]，
 * [Announcement.speedFallback] 标真，供上层感知本次为估算值；剩余字数为负钳到 0，已读完
 * 不报剩余分钟。纯函数：同输入两次结果逐字段一致。
 */
object ProgressAnnouncer {

    /** 兜底阅读速度：字 / 分钟；规格切片未给速度，按中文常速朗读经验取值。 */
    const val DEFAULT_SPEED_CHARS_PER_MIN: Int = 300

    /** 合法速度下限：低于此值视为非法输入，不走除零。 */
    private const val MIN_SPEED: Int = 1

    /**
     * 进度播报结果（不可变）。
     * @param current 当前单元序号（1 起）。
     * @param total 单元总数。
     * @param remainingChars 剩余字数（已钳非负）。
     * @param minutesRemaining 预估剩余分钟，向上取整；已读完为 0。
     * @param speedUsed 本次折算实际采用的速度（字 / 分钟）。
     * @param speedFallback 速度是否走兜底；true 表示入参缺失或非法。
     * @param spoken 可直接念出的播报文本。
     */
    data class Announcement(
        val current: Int,
        val total: Int,
        val remainingChars: Int,
        val minutesRemaining: Int,
        val speedUsed: Int,
        val speedFallback: Boolean,
        val spoken: String,
    )

    /** 播报封闭结果：就绪 / 非法输入两态互斥，禁 `null`。 */
    sealed class AnnounceResult {

        /** 就绪：播报文本与折算口径留痕。 */
        data class Ready(val announcement: Announcement) : AnnounceResult()

        /** 非法输入：总数 ≤ 0 或当前序号越界；不猜默认进度，交上层纠正入参。 */
        data class Invalid(val reason: String) : AnnounceResult()
    }

    /**
     * 播报入口：算剩余分钟并生成播报句。
     * @param current 当前单元序号（1 起，闭区间 [1, total]）。
     * @param total 单元总数；≤ 0 落 [AnnounceResult.Invalid]。
     * @param remainingChars 剩余字数；负值钳到 0。
     * @param speedCharsPerMin 阅读速度（字 / 分钟）；`null` 或非法走兜底。
     */
    fun announce(
        current: Int,
        total: Int,
        remainingChars: Int,
        speedCharsPerMin: Int?,
    ): AnnounceResult {
        if (total <= 0) {
            return AnnounceResult.Invalid(reason = "单元总数非法：$total（须 > 0），不猜默认进度")
        }
        if (current < 1 || current > total) {
            return AnnounceResult.Invalid(
                reason = "当前序号 $current 越界（合法区间 [1, $total]），不钳位兜底",
            )
        }

        val remaining = remainingChars.coerceAtLeast(0)
        val useFallback = speedCharsPerMin == null || speedCharsPerMin < MIN_SPEED
        val speed = if (useFallback) DEFAULT_SPEED_CHARS_PER_MIN else speedCharsPerMin!!
        val minutes = if (remaining <= 0) 0 else (remaining + speed - 1) / speed
        val spoken = if (remaining <= 0) {
            "已读完"
        } else {
            "第 $current 段，共 $total 段，还剩 $minutes 分钟"
        }

        return AnnounceResult.Ready(
            Announcement(
                current = current,
                total = total,
                remainingChars = remaining,
                minutesRemaining = minutes,
                speedUsed = speed,
                speedFallback = useFallback,
                spoken = spoken,
            ),
        )
    }
}
