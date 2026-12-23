package io.legado.app.ui.main.library

import io.legado.app.ui.components.InkIconSet

/**
 * 名物图鉴类目 chip → 矢量图标映射（切片-24 `InkIconSet.NAME_CATEGORIES` 落点）。
 *
 * 为什么按 registrationId 对齐而不是按 [io.legado.app.help.artifact.ArtifactCategory]：
 * F-07 把「名酒 / 名食」拆成两条登记（`wine` / `dish`）共用 FOOD 类，类别枚举分不开；
 * 机器 id 稳定且唯一，两枚酒 / 食图标各挂一条。名锦名瓷服饰、神仙两类本轮无对应图标，
 * 回落纯文字 chip，不拿别域图标凑位。
 *
 * 语义对应（D16 十八类登记）：人物 / 地名 / 草木 / 鸟兽 / 药名 / 名剑 / 名马 / 名寺 /
 * 名道观 / 名楼 / 名琴 / 名鼎 / 星宿 / 名酒 / 名食 / 山川风物，各落一枚 `CAT_*` 图标。
 */
object ArtifactAtlasIcons {

    /** 登记 id → 图标；未列入的登记（textile / deity）返回 null，界面保持原文字 chip。 */
    private val byRegistration: Map<String, Int> = mapOf(
        "person" to InkIconSet.CAT_PERSON,
        "place" to InkIconSet.CAT_PLACE,
        "plant" to InkIconSet.CAT_PLANT,
        "animal" to InkIconSet.CAT_ANIMAL,
        "medicine" to InkIconSet.CAT_MEDICINE,
        "sword" to InkIconSet.CAT_SWORD,
        "horse" to InkIconSet.CAT_HORSE,
        "temple" to InkIconSet.CAT_TEMPLE,
        "daoist" to InkIconSet.CAT_DAOIST,
        "tower" to InkIconSet.CAT_TOWER,
        "instrument" to InkIconSet.CAT_INSTRUMENT,
        "vessel" to InkIconSet.CAT_VESSEL,
        "astronomy" to InkIconSet.CAT_STAR,
        "wine" to InkIconSet.CAT_WINE,
        "dish" to InkIconSet.CAT_FOOD,
        "landscape" to InkIconSet.CAT_LANDSCAPE,
    )

    /** 类目只读视图取图标；无图标的类别返回 null。 */
    fun iconFor(ref: ArtifactCategoryRef): Int? = iconFor(ref.registrationId)

    /** 按稳定登记 id 取图标；单测与视图共用同一入口，不另造一份映射。 */
    fun iconFor(registrationId: String): Int? = byRegistration[registrationId]

    /** 已落位的图标清单，供单测断言枚数与覆盖范围。 */
    val pinned: List<Int> = byRegistration.values.toList()
}
