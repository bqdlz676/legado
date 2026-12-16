package io.legado.app.ui2.sourcepage

/**
 * 书源页版式 token 单源（域内纯数值收口）。
 *
 * 〔本件干什么〕把书源页开关轨道暖金透明度收成一处 const 常量；行内开关与抽屉小开关
 * 统一取本表，不在组件里另写同值内联字面量。
 *
 * 〔本件边界〕纯数值、零 Android / Compose 依赖，普通 JVM 单测可直接断言；只登记透明度，
 * 不改色基色（gold2 仍由皮肤色板供给）。
 *
 * 〔口径出处〕基线 e626a36e 两处内联原值同为 0.55f：
 *  - view/SourceRow.kt ToggleSwitch 行内开关轨道；
 *  - view/SourceDetailSheet.kt MinSwitch 抽屉小开关轨道。
 * 规格切片未检索到书源页开关暖金透明度的独立原文锚点，本件按既有两处原值口径登记。
 */
object SourcePageTokens {

    /**
     * 开关轨道暖金（皮肤 gold2）统一透明度：0.55f。
     * 两处开关同值，收口后改口径只动这一处；色基色 gold2 不变。
     */
    const val DISABLED_GOLD_ALPHA: Float = 0.55f
}
