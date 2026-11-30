package io.legado.app.help.audio.bgm

/**
 * D26 推演 BGM 阶段六路径。
 *
 * 语义锁死自规格表：docs/落文-规格切片/切片-22-推演BGM.md:17 至
 * docs/落文-规格切片/切片-22-推演BGM.md:21；实现层命名对照
 * docs/路线-D26-推演BGM.md:109 至 docs/路线-D26-推演BGM.md:114。
 * 战后胜 / 战后败是两条独立路径，不可合并为一条「战后轨」
 * （docs/路线-D26-推演BGM.md:116）。
 */
enum class BgmPhase {
    /** 部署：回合 0 双方布阵（docs/落文-规格切片/切片-22-推演BGM.md:17）。 */
    DEPLOY,

    /** 行军：箭头移动中（docs/落文-规格切片/切片-22-推演BGM.md:18）。 */
    MARCH,

    /** 交战：遭遇触发（docs/落文-规格切片/切片-22-推演BGM.md:19）。 */
    CLASH,

    /** 战后胜：胜方收尾分句（docs/落文-规格切片/切片-22-推演BGM.md:20）。 */
    POST_WIN,

    /** 战后败：败方收尾分句（docs/落文-规格切片/切片-22-推演BGM.md:20）。 */
    POST_LOSE,

    /** 剧场收尾：最后一回合结束、镜头拉远定格（docs/落文-规格切片/切片-22-推演BGM.md:21）。 */
    FINALE,
}
