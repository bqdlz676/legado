package io.legado.app.core.robust

/**
 * 同名消歧转发壳（N-009）。
 *
 * 为什么只是「壳」：本项目已经有专门的同名消歧与上下文锚定（`help/chrono` 的 ContextAnchor、
 * `help/person` 的同名分组持久化）。再写一套打分逻辑就是第二套真相，两套迟早会给出不同答案，
 * 而界面上只会有一个答案 —— 于是每次不一致都是一次线上事故。
 *
 * 所以这里的职责被刻意压成三件：**转发**（问既有源要候选）、**兜底**（零候选/一候选的确定性强解）、
 * **留痕**（多候选时明确交回调用方去问人，而不是自己猜一个）。
 *
 * 适用条件：任何需要「一个名字可能指多个人/多个地名」的入口（气泡、人物卡、地图点位）。
 * 不适用：纯字符串匹配（那不需要消歧）、以及已经有明确 id 的场景（那就别走名字）。
 *
 * 纯 JVM、零依赖：候选源通过 [CandidateSource] 注入，这样本类不需要 import 任何上层包，
 * 也不会因为上层签名变动而自己编不过 —— 接线在宿主侧（见计划 N-012/N-013）。
 */
object AliasDisambiguation {

    /**
     * 候选源：由宿主把既有消歧能力包一层塞进来。
     * 为什么用函数式接口而不是直接 import 上层：避免 core/robust 反向依赖 help.*，
     * 也避免两条线同时改上层签名时在这里撞编译错。
     */
    fun interface CandidateSource {
        /** 给定名字返回候选 id 列表；实现方负责自己的去重与排序，本类不再二次排序。 */
        fun candidates(name: String): List<String>
    }

    /** 消歧结论。三态互斥，宿主必须写全分支。 */
    sealed class Decision {
        /** 零候选：名字根本没命中。宿主应提示「未收录」，不要静默当作没这一号人。 */
        data class NotFound(val name: String) : Decision()

        /** 唯一候选：确定性强解，直接进详情。 */
        data class Resolved(val name: String, val id: String) : Decision()

        /** 多候选：交回调用方让用户选，本类不猜。 */
        data class NeedPick(val name: String, val ids: List<String>) : Decision()
    }

    /**
     * 消歧入口。
     *
     * @param name 原始名字；空白名直接判 [Decision.NotFound]，因为空名去问候选源只会拿到一堆噪音
     * @param source 候选源
     * @param preferredId 已知的倾向 id（例如从锚点/上下文推出来的那个）；命中候选表时优先返回它
     */
    fun resolve(name: String, source: CandidateSource, preferredId: String? = null): Decision {
        val key = name.trim()
        if (key.isEmpty()) return Decision.NotFound(key)
        val raw = source.candidates(key)
        // 候选源可能返回重复项（多源合并时很常见），这里做一次保序去重，不改变原有优先级
        val ids = LinkedHashSet(raw.filter { it.isNotBlank() }).toList()
        val preferred = preferredId?.takeIf { it.isNotBlank() }
        if (preferred != null && ids.contains(preferred)) {
            return Decision.Resolved(key, preferred)
        }
        return when (ids.size) {
            0 -> Decision.NotFound(key)
            1 -> Decision.Resolved(key, ids[0])
            else -> Decision.NeedPick(key, ids)
        }
    }

    /** 便捷重载：宿主只有一组静态候选表时不用再写 lambda。 */
    fun resolve(name: String, candidates: Map<String, List<String>>, preferredId: String? = null): Decision =
        resolve(name, CandidateSource { candidates[it] ?: emptyList() }, preferredId)
}
