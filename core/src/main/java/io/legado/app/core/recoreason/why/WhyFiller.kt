package io.legado.app.core.recoreason.why

/**
 * 占位填参件：把模板里的 `{key}` 槽位替换为参数表取值。纯函数，不持状态。
 *
 * 〔口径〕
 * 1. 参数表命中且取值非空白 → 填入修剪后的取值；取值空白视为未命中，走槽位兜底；
 * 2. 未命中槽位 → 填 [SLOT_FALLBACK_WORD] 并记入 missingSlots，最终文案不残留 `{}`；
 * 3. 同一槽位在模板中重复出现，缺失键只记一次，按首次出现顺序排列；
 * 4. 纯函数：同一模板 + 参数两次渲染逐字段一致；不联网、不读时钟、不持随机源。
 */
object WhyFiller {

    /** 槽位缺失时的中性兜底词：不褒不贬，避免理由句子残缺或语气失衡。 */
    const val SLOT_FALLBACK_WORD: String = "相关内容"

    /** 槽位正则：key 限定英文 / 数字 / 下划线，防止把正文花括号误当槽位。 */
    private val SLOT_REGEX = Regex("\\{([A-Za-z0-9_]+)}")

    /**
     * 渲染一条模板。
     *
     * 为什么收口在本入口：模板与参数表只由上层注入，本入口不就地改写；槽位替换与
     * 兜底只随本入口推进，同输入重复渲染结论一致。
     *
     * @param template 句式模板
     * @param params 槽位键 → 取值；取值空白视同缺参
     * @param reasonId 回执标识；候选 id 与模板 id 由调用方拼接
     * @param factorKey 来源因子键，透传到回执
     * @return 渲染后的理由；存在缺失槽位时标记 [WhyMark.SLOT_FALLBACK]
     */
    fun fill(
        template: WhyTemplate,
        params: Map<String, String>,
        reasonId: String,
        factorKey: String,
    ): WhyReason {
        val missing = linkedSetOf<String>()
        val rendered = SLOT_REGEX.replace(template.text) { match ->
            val key = match.groupValues[1]
            val value = params[key]?.trim().orEmpty()
            if (value.isEmpty()) {
                // 缺参不保留空槽：中性兜底词顶上去，缺失键留痕供回放核对。
                missing.add(key)
                SLOT_FALLBACK_WORD
            } else {
                value
            }
        }
        val mark = if (missing.isEmpty()) WhyMark.TEMPLATE_FILLED else WhyMark.SLOT_FALLBACK
        return WhyReason(
            id = reasonId,
            text = rendered,
            factorKey = factorKey,
            mark = mark,
            missingSlots = missing.toList(),
        )
    }
}
