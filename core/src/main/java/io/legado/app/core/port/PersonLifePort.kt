package io.legado.app.core.port

/**
 * FU-119 生卒谱系端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：人物卡 / 时间轴 / 关系图要读「某人物生于何年、卒于何年、依据为何」；功能
 * 器官一旦直连档案目录或扁平层匹配件，纯 JVM 单测就无法固定生卒区间做断言。本端口把
 * 「按人物 id 取生卒区间」抽象出去：生产实现桥到人物档案既有件，测试实现落内存桩；调用方
 * 只认 [PersonLifePort]，不直连具体档案类。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做读取出口收敛，禁重写被调实现，R3）：
 *  - `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:67`
 *    `fun lifeSpan(raw: String): Pair<Int?, Int?>?` —— 档案目录生卒对查询。
 *  - `app/src/main/java/io/legado/app/help/person/PersonProfile.kt:45-46`
 *    `birthYear` / `deathYear` —— 生年 / 卒年字段（公元年，负为公元前；null 为史料无载）。
 *  - `core/src/main/java/io/legado/app/core/campaign/TenureInterval2.kt:87`
 *    `basis: List<String>` —— 依据清单口径；本端口 [LifeSpan.basis] 同此口径，不另立一套。
 *
 * 口径共用（甲-2 FU-120 Boundary）：年份带符号，公元前为负；两端无载置 `null`，不猜不补
 * 约数；依据字段只做回源留痕，不参与区间判定。生卒区间的端点开闭归 FU-120 既有件，本端口
 * 不复制第二套开闭规则。
 *
 * 边界：
 *  - 查无此人 / 空白 id 返回 `null`，不抛异常穿透。
 *  - 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface PersonLifePort {

    /**
     * 按人物 id 取生卒区间。
     *
     * @param id 稳定人物 id；空白串按无档案处理，返回 `null`。
     * @return 生卒区间；查无此人返回 `null`。年份可单侧无载（生年有载而卒年无载等）。
     */
    fun life(id: String): LifeSpan?
}

/**
 * 生卒区间纯数据快照（不可变 DTO，不携带档案句柄）。
 *
 * 口径与 FU-120 `TenureInterval2` 共用：年份带符号（公元前为负）；无载为 `null`，不编约数；
 * [basis] 为推断依据清单，回源用，不参与判定计算。
 *
 * @param startYear 生年（带符号，公元前为负）；史料无载 `null`。
 * @param endYear 卒年（带符号，公元前为负）；史料无载 `null`。
 * @param basis 推断依据清单（如 `["史料:《史记》", "推定", "未知"]`）；口径同
 *   `TenureInterval2.basis`，不参与区间判定。空清单表示依据未留痕。
 */
data class LifeSpan(
    val startYear: Int?,
    val endYear: Int?,
    val basis: List<String>,
)
