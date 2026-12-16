package io.legado.app.help.person

/**
 * 人物行迹数据源出口（切片-04 §3 person_route）。
 *
 * 装配层 / UI 层只经此接口取点位，不直连资产表；测试可注入桩实现覆盖空表、断网、坏坐标
 * 等边界。接口只返纯数据 [PersonRoutePoint]，渲染层不感知数据来自表还是缓存。
 */
interface PersonRouteProvider {

    /**
     * 按主键优先、称呼兜底取一生行迹。
     * 查无此人 / 库未灌 / 读取失败一律返回空列表，不凭档案生卒年补假坐标、不凑事迹。
     */
    fun routeOf(personId: String?, name: String): List<PersonRoutePoint>
}

/**
 * 生产默认出口。
 *
 * 基线现状（开工现核 869c0aef5）：仓内尚无 person_route 表——
 * - `_unresolved/people/` 目录下 tsv 是别名归并消歧重试队列，无行迹年份 / 地名坐标列；
 * - 地名种子 `artifact/seed/place.json` count=0，`ancient_places.tsv` 无经纬度列；
 * - 战役 `routes.tsv` 按 battle_slug 编组，不挂人物主键。
 *
 * 故本出口当前一律返回空表：人物 Sheet「一生行迹」行落灰态不可点，全屏地图页不进入；
 * CBDB 官职任免 → 治所坐标、辞典 / 列传 NER 灌库管线落地后，在此接表并按 personId
 * （回退称呼）归并，坐标经 D3 地名栈校验可落点位后再放行。
 */
internal object DefaultPersonRouteProvider : PersonRouteProvider {

    override fun routeOf(personId: String?, name: String): List<PersonRoutePoint> = emptyList()
}
