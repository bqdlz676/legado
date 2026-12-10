package io.legado.app.core.topic.satellite

import kotlin.math.abs

/**
 * 双钟面板数据 · 地面钟 / 卫星钟日漂移（纯 JVM，零平台依赖）。
 *
 * ## 两路严格隔离（R2 口径红线：晶振漂移禁止计入相对论数值）
 *
 * 面板上并排走两台钟：地面参考钟（用户手机系统钟）与卫星钟。两者的日漂移必须分字段
 * 独立记账，**禁止合成一个数**：
 *
 * - **相对论一路（卫星钟）**：狭义动钟变慢 [srUsPerDay] + 广义引力势变快 [grUsPerDay]
 *   + 椭圆轨道偏心周期项 [eccTermUsPerDay]，由轨道速度与引力势决定，单位 μs/日。
 * - **器件一路（地面钟 / 手机晶振）**：[phonePpm] 频偏，随温度、老化、供电漂移，
 *   与轨道速度、引力势无关；换算成 μs/日 或秒/日单列，不进相对论分量。
 *
 * ### 为什么必须分开（用户口径：混在一起整个演示就是错的）
 *
 * 两类漂移来源不同：相对论是物理效应（可由二体轨道参数复算、可与文献值比对），
 * 晶振是硬件器件误差（只能对器件标称精度比对）；量级也不同——相对论 μs/日，
 * 晶振 ppm 折算后是秒/日。若合并成一个残差，用户会把晶振漂移误读成相对论频差，
 * 反之亦然；核对时晶振项对器件标称、相对论项对公式复算值，两条账互不抵补。
 * 展示层可以并排陈列两路，但不得把晶振漂移相加后冒充相对论净差。
 *
 * ## 确定性
 *
 * 纯数据 + 纯函数：同输入两次取值逐位相等；无随机、不读系统时钟。
 */
data class DualClock(
    val satelliteId: String,
    /** 狭义相对论动钟变慢分量（μs/日，负）。 */
    val srUsPerDay: Double,
    /** 广义相对论引力势升高变快分量（μs/日，正）。 */
    val grUsPerDay: Double,
    /** 椭圆轨道偏心周期项幅度（μs/日；本批圆轨道 e=0，取 0）。 */
    val eccTermUsPerDay: Double,
    /** 数据包记录的卫星钟净日差（μs/日，satellites.json `net_us_per_day` 原值搬运）。 */
    val recordedNetUsPerDay: Double,
    /** 手机晶振频偏（ppm）；0 表示不模拟器件漂移。 */
    val phonePpm: Double,
) {

    companion object {
        /** 一日秒数（86400 s）。 */
        const val SECONDS_PER_DAY: Double = 86_400.0

        /** 1 秒 = 1e6 μs。 */
        private const val MICRO_PER_SECOND: Double = 1_000_000.0

        /** 相对论自洽绝对残差线（μs/日）：净差近零时相对误差会放大，并走绝对线兜底。 */
        const val CONSISTENCY_ABS_FLOOR_US_PER_DAY: Double = 0.01

        /** 相对论自洽相对容差 0.1%（与 relativity 段一内核同口径）。 */
        const val CONSISTENCY_REL_TOLERANCE: Double = 0.001

        /** 地面参考钟：相对论偏移恒为 0，唯一漂移来自手机晶振。 */
        fun groundReference(phonePpm: Double): DualClock =
            DualClock(
                satelliteId = "ground",
                srUsPerDay = 0.0,
                grUsPerDay = 0.0,
                eccTermUsPerDay = 0.0,
                recordedNetUsPerDay = 0.0,
                phonePpm = phonePpm,
            )

        /**
         * 目录条目装配工厂（新增兜底入口，构造器签名不变）：
         *
         * - [sourceAvailable] = false → [DualClockResult.Missing]：目录文件不可读
         *   （接线层 readText 返 null）；适用条件：satellites.json 缺件。
         * - [recordedNetUsPerDay] = null → [Missing]：net_us_per_day 缺失；净差是自洽
         *   核对的基准量，缺它不能合成可判定的双钟条目。
         * - sr / gr / ecc 分量缺失按既定默认 0.0：0.0 表示"样例未给该分量"，不代表物理
         *   分量为零；[phonePpm] 缺失默认 0.0，即不模拟器件漂移。
         */
        fun fromCatalog(
            sourceAvailable: Boolean,
            satelliteId: String,
            srUsPerDay: Double?,
            grUsPerDay: Double?,
            eccTermUsPerDay: Double?,
            recordedNetUsPerDay: Double?,
            phonePpm: Double?,
        ): DualClockResult {
            if (!sourceAvailable) {
                return DualClockResult.Missing("目录文件 satellites.json 不可读（文件缺失或读取失败）")
            }
            if (recordedNetUsPerDay == null) {
                return DualClockResult.Missing("条目字段 net_us_per_day 缺失或非数值")
            }
            return DualClockResult.Complete(
                DualClock(
                    satelliteId = satelliteId,
                    srUsPerDay = srUsPerDay ?: 0.0,
                    grUsPerDay = grUsPerDay ?: 0.0,
                    eccTermUsPerDay = eccTermUsPerDay ?: 0.0,
                    recordedNetUsPerDay = recordedNetUsPerDay,
                    phonePpm = phonePpm ?: 0.0,
                ),
            )
        }
    }

    /**
     * 相对论净日差（μs/日）：狭义 + 广义 + 偏心项合成，**不含任何晶振项**。
     * 这是按分量复算得到的相对论一路读数。
     */
    fun relativityOnlyUsPerDay(): Double = srUsPerDay + grUsPerDay + eccTermUsPerDay

    /**
     * 卫星钟记录净日差（μs/日）：数据包 `net_us_per_day` 原值；与 [relativityOnlyUsPerDay]
     * 做自洽核对，二者应在容差内一致。
     */
    fun netUsPerDay(): Double = recordedNetUsPerDay

    /** 手机晶振日漂（μs/日）：ppm × 一日秒数；ppm·s = μs。 */
    fun phoneCrystalUsPerDay(): Double = phonePpm * SECONDS_PER_DAY

    /** 手机晶振日漂（秒/日）：ppm × 一日秒数 / 1e6；回源 observer_runtime 典型 20 ppm ≈ 1.728 s/日。 */
    fun phoneCrystalSecondsPerDay(): Double = phonePpm * SECONDS_PER_DAY / MICRO_PER_SECOND

    /** 相对论分量合成值与记录净差的残差（μs/日）。 */
    fun relativityResidualUsPerDay(): Double =
        relativityOnlyUsPerDay() - recordedNetUsPerDay

    /**
     * 相对论自洽判定：SR + GR + 偏心项 ≈ net。相对误差 ≤ 0.1% 或绝对残差 ≤ 0.01 μs/日
     * 即通过；不通过交上层标记分歧，不静默放过。
     */
    fun isRelativitySelfConsistent(): Boolean {
        val residual = abs(relativityResidualUsPerDay())
        val relative = residual / max(abs(recordedNetUsPerDay), 1e-9)
        return relative <= CONSISTENCY_REL_TOLERANCE ||
            residual <= CONSISTENCY_ABS_FLOOR_US_PER_DAY
    }

    private fun max(a: Double, b: Double): Double = if (a > b) a else b
}

/**
 * 双钟目录条目装配结论 sealed：分量齐全给 [Complete]；目录不可读或记录净差缺失
 * 给 [Missing]。纯函数——不读盘、不取时钟；字段值由接线层解析后以可空参数传入，
 * 缺件分支供测试显式断言，不再 assumeNotNull 跳过。
 */
sealed class DualClockResult {
    /** 条目齐全：可做相对论自洽核对。 */
    data class Complete(val clock: DualClock) : DualClockResult()

    /** 缺件：目录不可用或基准净差缺失；[reason] 为可读缺因。 */
    data class Missing(val reason: String) : DualClockResult()
}
