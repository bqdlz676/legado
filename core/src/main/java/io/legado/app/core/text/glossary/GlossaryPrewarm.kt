package io.legado.app.core.text.glossary

/**
 * 启动预热编排：只提前装配典故与人物两类，大表地名不预热（17.8 万城市流式过表成本高，
 * 留到首屏真正扫描时按需装配）。
 *
 * 为什么分层兜：预热发生在启动链路，单类台账读失败不能拖垮启动；每类独立 try，失败只记
 * [Failure.reason] 继续下一类，最后汇总返回，不向上抛异常。传入 [GlossaryCache] 时成功
 * 类别顺手回写缓存，首屏扫描直接命中。
 */
object GlossaryPrewarm {

    /** 预热白名单：典故 + 人物；地名 / 名物 / 度量按需装配。 */
    private val PREWARM_KINDS: List<GlossaryKind> = listOf(
        GlossaryKind.ALLUSION,
        GlossaryKind.PERSON,
    )

    /** 单类预热失败留痕：[kind] 未装上，[reason] 为异常类名与消息。 */
    data class Failure(val kind: GlossaryKind, val reason: String)

    /** 预热汇总：[prepared] 成功类别，[failures] 失败留痕；两类都可能为空。 */
    data class Result(val prepared: List<GlossaryKind>, val failures: List<Failure>)

    /**
     * 按白名单逐类装配；[reader] 为台账读取注入点，[cache] 可选回写。任何一类失败不影响
     * 其余类别，方法本身不抛。
     */
    fun prewarm(reader: LineReader, cache: GlossaryCache? = null): Result {
        val prepared = mutableListOf<GlossaryKind>()
        val failures = mutableListOf<Failure>()

        for (kind in PREWARM_KINDS) {
            try {
                val bundle = GlossaryCatalog.load(reader, setOf(kind))
                cache?.getOrLoad(setOf(kind)) { bundle }
                prepared.add(kind)
            } catch (t: Throwable) {
                val reason = "${t.javaClass.simpleName}: ${t.message ?: "无异常消息"}"
                failures.add(Failure(kind = kind, reason = reason))
            }
        }

        return Result(prepared = prepared.toList(), failures = failures.toList())
    }
}
