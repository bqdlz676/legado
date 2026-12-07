package io.legado.app.core.sourcetpl.tplfill

/**
 * 填充上下文：键值表 + 调用方时间戳（纯数据，不可变）。
 *
 * 〔为什么 nowMs 入参〕纯 JVM 口径禁读系统时钟；留痕需要发生时刻，统一由调用方
 * 以 [nowMs] 传入，本件及其下游不调 `System.currentTimeMillis` 之类接口。
 *
 * @param vars 键值表；键存在但值为空串视为已提供，不计缺失
 * @param nowMs 调用方传入的时间戳，仅写入留痕，不参与取值判定
 */
data class FillContext(
    val vars: Map<String, String>,
    val nowMs: Long,
)
