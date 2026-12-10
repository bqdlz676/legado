package io.legado.app.assembly

import java.lang.reflect.Constructor
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * host 运行期总线：把 2236 个 host 从「名册登记」推进到「真的被执行一次」。
 *
 * 为什么需要它：目录表 [HostCatalog] 只有描述，[HostRuntime] 只做装配与冒烟；
 * 二者都没有让 host 的业务方法真正跑起来。没有执行就没有状态机产出，
 * 「所有代码都要用上」就永远是登记表上的一行名字。
 *
 * 设计约束（与 HostRuntime 一致，不重复造轮子）：
 * - 装配复用 [HostRuntime.instantiate]，本类只负责「选方法 → 造入参 → 调用 → 收口结果」。
 * - 纯 JVM：只用 java.lang.reflect 与 kotlin stdlib，不依赖 Android、不依赖协程，方便单测。
 * - 任何单个包的执行异常都收口成 [Executed]，绝不外抛，避免一条坏包拖垮整批预热。
 * - 不持线程、不起协程：调用方（预热/器谱页）自行切 IO。
 */
object HostBus {

    /** 一次执行的结果。ok=false 时 stage 指出失败发生在哪一步。 */
    data class Executed(
        val pkg: String,
        val ok: Boolean,
        val method: String?,
        val stage: String?,
        val reason: String?,
        val durationMs: Long,
        /** 结果摘要：优先取返回对象的 ok/code 语义，取不到退 toString 截断。 */
        val summary: String?
    )

    /** 整批执行汇总。 */
    data class ExecReport(
        val total: Int,
        val executed: Int,
        val ok: Int,
        val failed: Int,
        val totalMs: Long,
        val failures: List<Executed>
    )

    /**
     * 造入参用的种子值。
     *
     * 为什么不直接用全零：全零入参会让大多数状态机走「非法输入」早退分支，
     * 那样即便调用了也等于没验证主算法。给一个非零、非空、非极值的种子，
     * 让主路径真的跑一遍。
     */
    data class Seeds(
        val text: String = "assembly",
        val number: Double = 12.5,
        val count: Int = 3
    ) {
        companion object {
            val DEFAULT = Seeds()
        }
    }

    /**
     * 执行单个 host。
     *
     * @param pkg 目录表里的包名。
     * @param seeds 入参种子；默认 [Seeds.DEFAULT]。
     */
    fun execute(pkg: String, seeds: Seeds = Seeds.DEFAULT): Executed {
        val started = System.nanoTime()
        fun elapsed(): Long = (System.nanoTime() - started) / 1_000_000L

        val instantiation = HostRuntime.instantiate(pkg)
        if (instantiation !is HostRuntime.HostInstantiation.Ok) {
            val failed = instantiation as HostRuntime.HostInstantiation.Failed
            return Executed(pkg, false, null, failed.stage, failed.reason, elapsed(), null)
        }

        val hostClass = instantiation.hostInstance.javaClass
        val candidates = pickEntryMethods(hostClass)
        if (candidates.isEmpty()) {
            return Executed(pkg, false, null, "host-method", "没有可调用的公开业务方法", elapsed(), null)
        }

        // 逐个候选方法试：第一个方法可能要吃接口或自定义类型，造不出参就换下一个。
        // 为什么值得多试：单包只试一个方法时，成功率被最挑剔的那个方法拖低，
        // 多试三个能把「真的跑起来」的比例抬上去，代价是每条最多三次反射调用。
        var lastFailure: Executed? = null
        for (method in candidates) {
            val args = try {
                method.parameterTypes.map { synth(it, seeds, 0) }.toTypedArray()
            } catch (t: Throwable) {
                lastFailure = Executed(pkg, false, method.name, "host-args", describe(t), elapsed(), null)
                continue
            }

            val result = try {
                method.isAccessible = true
                method.invoke(instantiation.hostInstance, *args)
            } catch (t: Throwable) {
                // InvocationTargetException 的外层信息没用，取 cause 才能看到 host 自己抛了什么。
                val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
                lastFailure = Executed(pkg, false, method.name, "host-invoke", describe(cause), elapsed(), null)
                continue
            }

            // Stats 真正吃一口结果：很多 Stats 只有 record(result) 一个入口，
            // 不喂就等于 Stats 类永远空转。失败只是警告，不影响本条执行结论。
            feedStats(instantiation.statsInstance, result)
            return Executed(pkg, true, method.name, null, null, elapsed(), summarize(result))
        }

        return lastFailure
            ?: Executed(pkg, false, null, "host-method", "候选方法全部不可调用", elapsed(), null)
    }

    /**
     * 批量执行。
     *
     * @param shouldStop 每条前回调；true 即中断，已执行结果照常返回（预热可被退出打断）。
     * @param onProgress 每条完成回调。
     */
    fun executeAll(
        seeds: Seeds = Seeds.DEFAULT,
        shouldStop: () -> Boolean = { false },
        onProgress: (done: Int, total: Int, result: Executed) -> Unit = { _, _, _ -> }
    ): ExecReport {
        val all = HostRuntime.entries()
        val started = System.nanoTime()
        var ok = 0
        val failures = mutableListOf<Executed>()
        var executed = 0

        for ((index, entry) in all.withIndex()) {
            if (shouldStop()) break
            val result = execute(entry.pkg, seeds)
            executed += 1
            if (result.ok) ok += 1 else if (failures.size < 200) failures += result
            onProgress(index + 1, all.size, result)
        }

        return ExecReport(
            total = all.size,
            executed = executed,
            ok = ok,
            failed = executed - ok,
            totalMs = (System.nanoTime() - started) / 1_000_000L,
            failures = failures
        )
    }

    /**
     * 选候选入口方法：公开、非合成、非 Object 自带、参数 1..3、返回值非 void，按名排序取前 3。
     *
     * 为什么排序：重载与声明顺序在不同 JDK 上不保证稳定，排序后同一 JDK 上可复现。
     * 为什么取 3 个而不是 1 个：单个方法造不出参就整包算失败，多留两个候选能把执行率抬起来。
     */
    private fun pickEntryMethods(hostClass: Class<*>): List<Method> {
        val banned = setOf("equals", "hashCode", "toString", "getClass", "clone", "finalize")
        return hostClass.declaredMethods
            .asSequence()
            .filter { Modifier.isPublic(it.modifiers) && !it.isSynthetic && !banned.contains(it.name) }
            .filter { it.parameterCount in 1..3 }
            .filter { it.returnType != Void.TYPE }
            .sortedWith(compareBy({ it.name }, { it.parameterCount }))
            .take(3)
            .toList()
    }

    /**
     * 递归造一个参数值。
     *
     * 深度上限 3：某些模型自引用（父/子节点互指），不设上限会无限递归。
     * 造不出来返回 null：让 host 自己走空值分支，也是它的真实分支之一。
     */
    private fun synth(type: Class<*>, seeds: Seeds, depth: Int): Any? {
        if (depth > 3) return null

        // Kotlin 的非空基础类型在反射里仍是原始类型，必须给装箱值，null 会直接抛。
        when (type) {
            java.lang.Boolean.TYPE, java.lang.Boolean::class.java -> return true
            java.lang.Byte.TYPE, java.lang.Byte::class.java -> return 1.toByte()
            java.lang.Short.TYPE, java.lang.Short::class.java -> return 1.toShort()
            java.lang.Integer.TYPE, java.lang.Integer::class.java -> return seeds.count
            java.lang.Long.TYPE, java.lang.Long::class.java -> return seeds.count.toLong()
            java.lang.Float.TYPE, java.lang.Float::class.java -> return seeds.number.toFloat()
            java.lang.Double.TYPE, java.lang.Double::class.java -> return seeds.number
            java.lang.Character.TYPE, java.lang.Character::class.java -> return 'a'
        }

        if (type == String::class.java) return seeds.text
        if (type.isEnum) return type.enumConstants?.firstOrNull()

        if (type.isArray) {
            val component = type.componentType ?: return null
            val one = synth(component, seeds, depth + 1) ?: return java.lang.reflect.Array.newInstance(component, 0)
            val array = java.lang.reflect.Array.newInstance(component, seeds.count)
            for (i in 0 until seeds.count) java.lang.reflect.Array.set(array, i, one)
            return array
        }

        if (Collection::class.java.isAssignableFrom(type) || Iterable::class.java.isAssignableFrom(type)) {
            // List/Set 的元素类型被泛型擦除，取不到；给空表最安全，
            // 需要非空元素的域由各自的真实接线点（书架/阅读/搜索）提供真实列表。
            return emptyList<Any>()
        }

        if (Map::class.java.isAssignableFrom(type)) return emptyMap<Any, Any>()

        // 数据类/普通类：挑参数最少且全部可造的构造器，造一个实例。
        val ctor = type.declaredConstructors
            .filter { Modifier.isPublic(it.modifiers) || it.isAccessible }
            .sortedBy { it.parameterCount }
            .firstOrNull { c ->
                c.parameterTypes.all { canSynth(it, depth + 1) }
            } ?: return null

        return try {
            ctor.isAccessible = true
            val args = ctor.parameterTypes.map { synth(it, seeds, depth + 1) }.toTypedArray()
            ctor.newInstance(*args)
        } catch (t: Throwable) {
            null
        }
    }

    /** 预判某类型能否造值，避免选了构造器却在 newInstance 时炸。 */
    private fun canSynth(type: Class<*>, depth: Int): Boolean {
        if (depth > 3) return true // 深到上限时允许 null，交给 host 自己的空值分支
        if (type.isPrimitive) return true
        if (type == String::class.java || type.isEnum) return true
        if (type.isArray) return true
        if (Collection::class.java.isAssignableFrom(type) || Map::class.java.isAssignableFrom(type)) return true
        return type.declaredConstructors.any { c ->
            (Modifier.isPublic(c.modifiers) || c.isAccessible) &&
                c.parameterTypes.all { canSynth(it, depth + 1) }
        }
    }

    /**
     * 把结果喂给 Stats：找单参数 record/accept 方法，参数类型能接住结果就调。
     * 找不到就跳过——不是所有包都有 Stats，也不是所有 Stats 都吃结果。
     */
    private fun feedStats(stats: Any?, result: Any?) {
        if (stats == null || result == null) return
        try {
            val method = stats.javaClass.declaredMethods.firstOrNull { m ->
                Modifier.isPublic(m.modifiers) && m.parameterCount == 1 &&
                    (m.name == "record" || m.name == "accept" || m.name == "onResult") &&
                    m.parameterTypes[0].isAssignableFrom(result.javaClass)
            } ?: return
            method.isAccessible = true
            method.invoke(stats, result)
        } catch (t: Throwable) {
            // Stats 记录失败不影响 host 执行结论，静默忽略。
        }
    }

    /** 结果摘要：优先 ok/code 语义字段，取不到退 toString，最长 120 字符。 */
    private fun summarize(result: Any?): String? {
        if (result == null) return null
        return try {
            val cls = result.javaClass
            val okField = cls.declaredFields.firstOrNull { it.name == "ok" }
            if (okField != null) {
                okField.isAccessible = true
                return "ok=" + okField.get(result)
            }
            result.toString().take(120)
        } catch (t: Throwable) {
            null
        }
    }

    /** 异常描述：类型简名 + 消息。 */
    private fun describe(t: Throwable): String {
        val message = t.message?.let { "：$it" } ?: ""
        return t.javaClass.simpleName + message
    }
}
