package io.legado.app.core.host.inchruleblank

import kotlin.math.abs

/**
 * 空态兜底 Host：六种异常输入各走一条固定归一化分支，
 * 全程 null 安全，不返回 null、不抛异常。
 *
 * 判定优先级（自上而下，先命中先返回）：
 * 空刻度 → 零臂长 → 负分度 → 全 NaN → 极巨 → 极微 → 正常。
 * 优先级写死的原因：空刻度连样本都没有，应最先收口；
 * 臂长几何基础缺失次之；符号异常再次；样本质量与数值极值最后判。
 */
class InchruleBlankHost {

    /**
     * 主入口：解析一条输入并给出确定兜底结果。
     * 按写死优先级先命中先返回，避免同一输入落入多条兜底分支而口径打架。
     */
    fun resolve(input: InchruleBlankInput): InchruleBlankOutcome {
        val samples = input.samples
        val sampleCount = samples?.size ?: 0
        val validCount = samples?.count { it.isFinite() } ?: 0
        val arm = input.armLength
        val division = input.division

        // 分支一：空刻度。样本 null 或空表都视为无刻度可读，
        // 臂长与分度缺失时按零值哨兵注记，不臆造数值。
        if (samples == null || samples.isEmpty()) {
            return InchruleBlankOutcome.build(
                ok = false,
                case = InchruleBlankCase.EMPTY_SCALE,
                normalizedArm = arm ?: InchruleBlankConstants.ZERO_SENTINEL,
                normalizedDivision = division ?: InchruleBlankConstants.ZERO_SENTINEL,
                sampleCount = 0,
                validSampleCount = 0,
                fallbackApplied = "空刻度按零样本注记，缺失臂长与分度回落零值",
                summary = "无样本刻度，器具状态待补录"
            )
        }

        // 分支二：零臂长。臂长 null、0.0 或非法浮点（NaN/Inf）都归入此分支：
        // 几何基础缺失时保留零臂长哨兵，不向外抛非法浮点。
        if (arm == null || arm == 0.0 || !arm.isFinite()) {
            return InchruleBlankOutcome.build(
                ok = false,
                case = InchruleBlankCase.ZERO_ARM,
                normalizedArm = InchruleBlankConstants.ZERO_SENTINEL,
                normalizedDivision = division ?: InchruleBlankConstants.ZERO_SENTINEL,
                sampleCount = sampleCount,
                validSampleCount = validCount,
                fallbackApplied = "零臂长保留零值哨兵，不臆造臂长",
                summary = "臂长缺失或非法，杠杆几何不成立"
            )
        }

        // 分支三：负分度。分度为负属于符号异常，取绝对值归一化，
        // 同时在情形码里保留负分度标记，供回源核对原始录入。
        if (division != null && division < 0.0) {
            return InchruleBlankOutcome.build(
                ok = false,
                case = InchruleBlankCase.NEGATIVE_DIVISION,
                normalizedArm = arm,
                normalizedDivision = abs(division),
                sampleCount = sampleCount,
                validSampleCount = validCount,
                fallbackApplied = "负分度取绝对值归一化，并标注符号异常",
                summary = "分度符号异常，已按绝对值兜底"
            )
        }

        // 分支四：全 NaN。样本非空但有限样本为零，全部不可读，
        // 有效样本数记 0，不把 NaN 计入统计。
        if (validCount == 0) {
            return InchruleBlankOutcome.build(
                ok = false,
                case = InchruleBlankCase.ALL_NAN,
                normalizedArm = arm,
                normalizedDivision = division ?: InchruleBlankConstants.ZERO_SENTINEL,
                sampleCount = sampleCount,
                validSampleCount = 0,
                fallbackApplied = "全 NaN 样本不计入有效样本",
                summary = "样本全部为非法浮点，无有效读数"
            )
        }

        // 分支五：极巨。臂长绝对值达到极巨阈值，逼近浮点上溢，
        // 统一截断到极巨哨兵，避免注记卡片出现上溢噪声。
        if (abs(arm) >= InchruleBlankConstants.HUGE_THRESHOLD) {
            return InchruleBlankOutcome.build(
                ok = false,
                case = InchruleBlankCase.HUGE,
                normalizedArm = InchruleBlankConstants.HUGE_SENTINEL,
                normalizedDivision = division ?: InchruleBlankConstants.ZERO_SENTINEL,
                sampleCount = sampleCount,
                validSampleCount = validCount,
                fallbackApplied = "极巨臂长截断到 1e300 哨兵",
                summary = "臂长逼近上溢，已截断兜底"
            )
        }

        // 分支六：极微。分度 null、非法浮点或绝对值达到极微阈值，
        // 统一抬升到极微哨兵，避免后续计算除下溢。
        if (division == null || !division.isFinite() || abs(division) <= InchruleBlankConstants.TINY_THRESHOLD) {
            return InchruleBlankOutcome.build(
                ok = false,
                case = InchruleBlankCase.TINY,
                normalizedArm = arm,
                normalizedDivision = InchruleBlankConstants.TINY_SENTINEL,
                sampleCount = sampleCount,
                validSampleCount = validCount,
                fallbackApplied = "极微分度抬升到 1e-300 哨兵",
                summary = "分度逼近下溢，已抬升兜底"
            )
        }

        // 正常分支：臂长、分度、样本均通过校验，原样归一化。
        return InchruleBlankOutcome.build(
            ok = true,
            case = InchruleBlankCase.NORMAL,
            normalizedArm = arm,
            normalizedDivision = division,
            sampleCount = sampleCount,
            validSampleCount = validCount,
            fallbackApplied = "无兜底",
            summary = "输入正常，刻度可读"
        )
    }

    /** 批量解析：逐条走同一兜底链路，单条异常不影响其余条目。 */
    fun resolveAll(inputs: List<InchruleBlankInput>): List<InchruleBlankOutcome> {
        return inputs.map { resolve(it) }
    }

    /** 幂等自检：同一输入解析两次，情形码、归一化值与样本计数必须一致。 */
    fun sameInputTwice(input: InchruleBlankInput): Boolean {
        val first = resolve(input)
        val second = resolve(input)
        return first.caseCode == second.caseCode &&
            first.normalizedArm == second.normalizedArm &&
            first.normalizedDivision == second.normalizedDivision &&
            first.sampleCount == second.sampleCount &&
            first.validSampleCount == second.validSampleCount
    }

    /** 兜底情形清单：供注记层渲染六类空态卡片；枚举顺序固定，便于卡片按同一序出列。 */
    fun knownCases(): List<InchruleBlankCase> {
        return InchruleBlankCase.values().toList()
    }

    /** 摘要描述：直接返回结果的一句话摘要，空态界面可直接展示。 */
    fun describe(input: InchruleBlankInput): String {
        return resolve(input).summary
    }
}
