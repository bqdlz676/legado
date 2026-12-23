package io.legado.app.core.source.merge

/**
 * 书源单行摘要（纯字符串，纯 JVM）。
 *
 * 〔口径〕一行中文可读摘要：总章数 / 规则降级步数 / 空章数 / 缺失变量；**不含换行符**，
 * 供卡片角注、调试横幅等单行场景直接使用。缺失变量先去重、按入参顺序罗列；
 * 无缺失变量时写明「缺失变量 0 个」，不留空槽。
 */

/**
 * 拼装摘要文本。
 *
 * @param health 健康度快照
 * @param vars 模板缺失变量键列表；重复键只展示一次
 * @return 单行摘要，内部无 `\n`
 */
fun report(health: SourceHealth, vars: List<String>): String {
    val missing = vars.distinct()
    val varPart = if (missing.isEmpty()) {
        "缺失变量 0 个"
    } else {
        "缺失变量 ${missing.size} 个（${missing.joinToString("、")}）"
    }
    return "书源健康：共 ${health.total} 章，规则降级 ${health.degraded} 步，" +
        "空章 ${health.empty} 章，$varPart"
}
