package io.legado.app.assembly

import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * host 状态机统一装配运行时（第一版：只做反射装配与自检，不接界面）。
 *
 * 设计约束：
 * - 懒加载：目录表 [HostCatalog] 是静态列表，但类只在 [instantiate] / [smokeAll]
 *   被调到时才 ``Class.forName``；启动路径不做全表反射，避免 2236 个类压主线程。
 * - 隔离失败：任何单个包的反射异常都收口进 [HostInstantiation.Failed]，不外抛、不拖垮整体；
 *   Stats 构造失败只记警告，不影响 Host 装配结论。
 * - 纯 JVM：只用 java.lang.reflect 与 kotlin stdlib，不依赖 Android 类、不依赖协程。
 *
 * 线程约定：[smokeAll] 是阻塞扫描，调用方必须自行切到 IO 线程；
 * 本运行时不持有后台线程，也不在内部起协程。
 */
object HostRuntime {

    /** Host 实例的形态：Kotlin object 单例 / 无参普通类 / 未识别。 */
    enum class HostKind { OBJECT, CLASS_NO_ARG, UNKNOWN }

    /** 装配结果。要么 [Ok] 拿到实例，要么 [Failed] 带结构化失败原因。 */
    sealed class HostInstantiation {
        abstract val pkg: String

        data class Ok(
            override val pkg: String,
            val entry: HostEntry,
            val hostInstance: Any,
            val statsInstance: Any?,
            val hostKind: HostKind,
            val statsWarning: String?
        ) : HostInstantiation()

        data class Failed(
            override val pkg: String,
            val stage: String,
            val reason: String
        ) : HostInstantiation()
    }

    /** 单条失败记录：stage 定位到 descriptor / host-class / host-ctor / missing-fqcn。 */
    data class FailureItem(
        val pkg: String,
        val stage: String,
        val reason: String
    )

    /** 全量冒烟汇总。 */
    data class SmokeReport(
        val total: Int,
        val reflectVisible: Int,
        val instantiated: Int,
        val failures: List<FailureItem>,
        val stoppedEarly: Boolean
    )

    /** 目录条目全量列表（不触发任何类加载）。 */
    fun entries(): List<HostEntry> = HostCatalog.entries

    /** 目录条目数。 */
    fun count(): Int = HostCatalog.count()

    /** 按包名取目录描述；未登记返回 null。 */
    fun descriptorOf(pkg: String): HostEntry? = HostCatalog.descriptorOf(pkg)

    /**
     * 反射装配一个 host：先解析 Host 类，再尝试构造 Host 实例；Stats 尽力而为。
     *
     * @return [HostInstantiation.Ok] 或 [HostInstantiation.Failed]；任何异常都被兜住，不外抛。
     */
    fun instantiate(pkg: String): HostInstantiation {
        val entry = descriptorOf(pkg)
            ?: return HostInstantiation.Failed(pkg, "descriptor", "目录表未登记该包")

        val hostFqcn = entry.hostFqcn
            ?: return HostInstantiation.Failed(pkg, "missing-fqcn", "目录未解析到 Host FQCN")

        val hostClass = try {
            Class.forName(hostFqcn, false, javaClass.classLoader)
        } catch (t: Throwable) {
            return HostInstantiation.Failed(pkg, "host-class", describe(t))
        }

        val hostInstance: Any
        val kind: HostKind
        try {
            val singleton = readSingletonInstance(hostClass)
            if (singleton != null) {
                hostInstance = singleton
                kind = HostKind.OBJECT
            } else {
                hostInstance = newNoArgInstance(hostClass)
                    ?: return HostInstantiation.Failed(
                        pkg, "host-ctor",
                        "Host 既不是 object 单例，也没有可访问的无参构造器（构造器可能必填参数）"
                    )
                kind = HostKind.CLASS_NO_ARG
            }
        } catch (t: Throwable) {
            return HostInstantiation.Failed(pkg, "host-ctor", describe(t))
        }

        val statsResult = instantiateOptional(entry.statsFqcn)
        val statsInstance = statsResult.first
        val statsWarning = statsResult.second

        return HostInstantiation.Ok(
            pkg = pkg,
            entry = entry,
            hostInstance = hostInstance,
            statsInstance = statsInstance,
            hostKind = kind,
            statsWarning = statsWarning
        )
    }

    /**
     * 逐个尝试装配全表，汇总可见 / 可实例化 / 失败清单。
     *
     * @param shouldStop 每处理一条前回调；返回 true 即中断扫描，已累计结果照常返回。
     * @param onProgress 每完成一条回调：done 已处理条数、total 总数、entry、本次结果。
     */
    fun smokeAll(
        shouldStop: () -> Boolean = { false },
        onProgress: (done: Int, total: Int, entry: HostEntry, result: HostInstantiation) -> Unit = { _, _, _, _ -> }
    ): SmokeReport {
        val all = entries()
        var visible = 0
        var instantiated = 0
        val failures = mutableListOf<FailureItem>()
        var stoppedEarly = false

        all.forEachIndexed { index, entry ->
            if (shouldStop()) {
                stoppedEarly = true
                return@forEachIndexed
            }
            val result = instantiate(entry.pkg)
            when (result) {
                is HostInstantiation.Ok -> {
                    visible += 1
                    instantiated += 1
                }
                is HostInstantiation.Failed -> {
                    // 类可见性：Class.forName 成功但构造失败，仍计入 reflectVisible。
                    if (result.stage == "host-ctor") visible += 1
                    failures += FailureItem(result.pkg, result.stage, result.reason)
                }
            }
            onProgress(index + 1, all.size, entry, result)
        }

        return SmokeReport(
            total = all.size,
            reflectVisible = visible,
            instantiated = instantiated,
            failures = failures,
            stoppedEarly = stoppedEarly
        )
    }

    /** Stats 尽力实例化：返回 (实例或 null, 警告或 null)；失败绝不外抛。 */
    private fun instantiateOptional(statsFqcn: String?): Pair<Any?, String?> {
        if (statsFqcn == null) return null to "目录未解析到 Stats FQCN"
        return try {
            val clazz = Class.forName(statsFqcn, false, javaClass.classLoader)
            val singleton = readSingletonInstance(clazz)
            val instance = singleton ?: newNoArgInstance(clazz)
            if (instance == null) null to "Stats 无可访问的无参构造器/单例" else instance to null
        } catch (t: Throwable) {
            null to "Stats 反射失败：${describe(t)}"
        }
    }

    /** 读 Kotlin object 单例的静态 INSTANCE 字段；不是单例返回 null。 */
    private fun readSingletonInstance(clazz: Class<*>): Any? {
        val field: Field = clazz.declaredFields.firstOrNull {
            it.name == "INSTANCE" && Modifier.isStatic(it.modifiers) && it.type == clazz
        } ?: return null
        return try {
            field.isAccessible = true
            field.get(null)
        } catch (t: Throwable) {
            null
        }
    }

    /** 调 public 无参构造器；没有无参构造器返回 null，其余异常上抛给调用方兜底。 */
    private fun newNoArgInstance(clazz: Class<*>): Any? {
        val ctor: Constructor<*> = try {
            clazz.getDeclaredConstructor()
        } catch (t: Throwable) {
            return null
        }
        ctor.isAccessible = true
        return ctor.newInstance()
    }

    /** 异常描述：类型简名 + 消息，避免把堆栈灌进目录表。 */
    private fun describe(t: Throwable): String {
        val message = t.message?.let { "：$it" } ?: ""
        return t.javaClass.simpleName + message
    }
}
