package io.legado.app.core.world

/**
 * 季节物象素材键：总纲 §三「四季物象预设对应素材键与规则」中的一条。
 *
 * 为什么 token 与 label 分两列：token 供素材 / 规则管线取键（可被换皮、本地化），
 * label 供知识卡片直显（春桃 / 夏荷 / 秋菊 / 冬雪…）；两列不互相推导，
 * 避免显示名随素材键漂移，也避免素材键被显示文案绑死。
 *
 * 不可变：data class 字段全 `val`，消费方拿到的是只读记录，不得回写。
 */
data class FloraToken(
    /** 素材管线登记的物象键，小写蛇形；空键条目在解析侧剔除。 */
    val token: String,
    /** 卡片直显名；缺省时解析侧回落为 token 本身，不留空白。 */
    val label: String,
)
