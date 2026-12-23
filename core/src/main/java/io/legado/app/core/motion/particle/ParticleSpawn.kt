package io.legado.app.core.motion.particle

import kotlin.math.cos
import kotlin.math.sin

/**
 * 墨爆粒子确定性生成：以索引与种子哈希决定初速与角度，禁 [kotlin.random.Random]。
 *
 * 〔为什么需要本件〕粒子轨迹必须可复算：同一次爆发、同一 seed 与索引序列，重放时初速 /
 * 角度完全一致，便于单测复算与掉帧后补帧对齐。随机性全部由整型哈希派生，不碰系统随机源。
 *
 * 〔分工边界〕本件只产出初速度向量与角度；不积分位移、不判寿命、不入粒子池。
 * 既有对照：`ui2/fx/particle/ParticleEmitter` 持发射循环与槽位复用；本件是无状态纯函数。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机源；同 `(index, seed)` 两次生成必得同一 [Spawn]。
 */
object ParticleSpawn {

    /**
     * 单粒初速结果：速度分量、发射角与速率。
     *
     * @property vx 水平初速度（px/秒）
     * @property vy 垂直初速度（px/秒，向下为正）
     * @property angle 发射角（弧度，相对基准角的偏角已计入）
     * @property speed 速率（px/秒）
     */
    data class Spawn(
        val vx: Double,
        val vy: Double,
        val angle: Double,
        val speed: Double,
    )

    /**
     * 整型混合哈希：种子异或索引乘黄金比例常数，再两轮移位乘法扩散；确定性可复算。
     */
    fun hash(index: Int, seed: Int): Int {
        var h = seed xor (index * GOLDEN_MIX)
        h = h xor (h ushr 16)
        h *= MIX_MULT
        h = h xor (h ushr 13)
        return h
    }

    /**
     * 生成初速。
     *
     * @param index 粒子在本次爆发中的序号（决定角度与速率分化）
     * @param seed 本次爆发种子（同 seed 同布局）
     * @param speed 基准速率（px/秒）；负值收敛到 0
     * @param baseAngle 基准发射角（弧度）
     * @param spread 角度散布半宽（弧度）；最终角 = 基准角 ± 半宽
     */
    fun spawn(
        index: Int,
        seed: Int,
        speed: Double,
        baseAngle: Double,
        spread: Double,
    ): Spawn {
        val r1 = unit(index, seed)
        val r2 = unit(index, seed xor SEED_FLIP)
        val angle = baseAngle + (r1 - 0.5) * 2.0 * spread
        val s = speed.coerceAtLeast(0.0) * (0.5 + 0.5 * r2)
        return Spawn(vx = s * cos(angle), vy = s * sin(angle), angle = angle, speed = s)
    }

    /** 哈希值归一到 [0,1)：取正位除以最大正整数。 */
    private fun unit(index: Int, seed: Int): Double {
        val h = hash(index, seed) and POSITIVE_MASK
        return h.toDouble() / POSITIVE_MAX.toDouble()
    }

    private val GOLDEN_MIX: Int = 0x9E3779B1.toInt()
    private val MIX_MULT: Int = 0x85EBCA77.toInt()
    private val SEED_FLIP: Int = 0x9E3779B9.toInt()
    private const val POSITIVE_MASK: Int = 0x7fffffff
    private const val POSITIVE_MAX: Int = 2147483647
}
