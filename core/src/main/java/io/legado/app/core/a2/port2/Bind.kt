package io.legado.app.core.a2.port2

/**
 * 一次绑定的回执。
 *
 * @param bound 本次是否绑定成功
 * @param dup 键位已被占用；标 dup 保留先绑目标，不覆盖
 */
data class BindResult(
    val bound: Boolean,
    val dup: Boolean,
)

/**
 * 一次释放的回执。
 *
 * @param released 本次是否释放成功
 * @param notFound 键位本未绑定；标 notFound 但不抛异常，释放路径按幂等处理
 */
data class ReleaseResult(
    val released: Boolean,
    val notFound: Boolean,
)

/** 绑定表：键位单次占有；重复绑标 dup 留先绑，释放未绑标 notFound 不炸内核。 */
class Binder {

    private val bound = mutableMapOf<Int, Int>()

    /** 当前已绑定的键位数。 */
    val size: Int
        get() = bound.size

    /**
     * 把 [key] 绑到 [target]。
     *
     * 键位已存在即标 dup，旧目标原样保留；调用方是否改绑由上层裁决，本层不做抢占。
     */
    fun bind(key: Int, target: Int): BindResult {
        if (bound.containsKey(key)) {
            return BindResult(bound = false, dup = true)
        }
        bound[key] = target
        return BindResult(bound = true, dup = false)
    }

    /**
     * 释放 [key]。
     *
     * 未绑定也回执 notFound 而非抛异常：重复释放与释放空槽是上层常见竞态，内核不该因此崩出。
     */
    fun release(key: Int): ReleaseResult {
        if (!bound.containsKey(key)) {
            return ReleaseResult(released = false, notFound = true)
        }
        bound.remove(key)
        return ReleaseResult(released = true, notFound = false)
    }

    /** 键位当前绑定目标；未绑定返 null。 */
    fun targetOf(key: Int): Int? = bound[key]
}
