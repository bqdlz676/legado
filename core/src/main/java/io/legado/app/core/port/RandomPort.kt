package io.legado.app.core.port

/**
 * 随机数端口（副作用端口，实现可换）。
 *
 * 为什么需要它：洗牌、抽签、粒子初值等功能逻辑一旦直调 `kotlin.random.Random` 单例或
 * `java.util.Random`，纯 JVM 单测就无法钉住序列（每次跑结果不同，断言写不死）。本端口把
 * 「取随机值」抽象出去：生产实现走平台随机源，测试实现走内存固定种子的确定性序列。
 *
 * 谁消费它：任何需要不可预测但可复现编排的 core 器官（书架排序扰动、粒子散布、抽签类
 * 策略）；消费方只依赖本接口，不持有具体随机源。
 *
 * 边界：只暴露取整 / 取长整型 / 取字节序列三种原语，不抛异常；`bound <= 0`、`size <= 0`
 * 等非法入参一律回退到零值或空字节数组，由上层回退路径收口。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface RandomPort {

    /** 返回 `0..bound-1` 区间内的随机整数；`bound <= 0` 时返回 0（非法入参不抛）。 */
    fun nextInt(bound: Int): Int

    /** 返回任意长整型随机值；测试实现按固定种子序列产出。 */
    fun nextLong(): Long

    /** 返回长度为 `size` 的随机字节数组；`size <= 0` 时返回空数组。 */
    fun nextBytes(size: Int): ByteArray
}

/**
 * 内存假实现：固定种子的确定性线性同余序列，供别的器官写单测时注入。
 *
 * 为什么用 LCG 而不是包一层 `java.util.Random`：不依赖 JDK 随机源的内部实现版本，
 * 同一种子在任何 JVM 上序列一致，断言可以逐位钉死。它不是生产件，生产装配由接线层
 * 提供平台随机实现。
 */
class FakeRandomPort(seed: Long) : RandomPort {

    /** 当前 LCG 状态；私有可变，外部无法篡改序列走向。 */
    private var state: Long = seed and 9223372036854775807L

    override fun nextInt(bound: Int): Int {
        if (bound <= 0) return 0
        advance()
        return (state % bound.toLong()).toInt()
    }

    override fun nextLong(): Long {
        advance()
        return state
    }

    override fun nextBytes(size: Int): ByteArray {
        if (size <= 0) return ByteArray(0)
        val out = ByteArray(size)
        for (i in out.indices) {
            advance()
            out[i] = (state and 0xFFL).toByte()
        }
        return out
    }

    /** 推进一格 LCG 状态（Numerical Recipes 常数，只要求确定性，不要求密码学强度）。 */
    private fun advance() {
        state = (state * 6364136223846793005L + 1442695040888963407L) and 9223372036854775807L
    }
}
