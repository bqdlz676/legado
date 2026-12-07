# 马克思（D18）条目数据 · 来源与许可说明

> 合规口径（备案 :955-961 逐字）：「Marx/Engels 著作公版 + 中文译本（中央编译局）+ Marxists Internet Archive + Wikidata（CC0）+ Wikipedia（CC BY-SA 标注）」；
> 「只用公开出版物 + 公版信息 + 标注出处，不用内部/涉密数据」。
> 取用日期：2026-12-02。取源快照：`data_scripts/_cache/marx-20261202/`。

## 一、登记来源（每条 data 的 source 字段均可回此表）

### 源 S1：DBpedia 实体条目（Karl_Marx / Friedrich_Engels / 城市实体）
- 许可：`DBPEDIA-BYSA` —— DBpedia 抽取自 Wikipedia 的结构化事实，CC BY-SA 3.0；app 侧署名使用
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://dbpedia.org/data/Karl_Marx.json ; https://dbpedia.org/data/Friedrich_Engels.json ; https://dbpedia.org/sparql
- 取用范围：生卒日期与地点、教育经历、学位/导师、政党归属、配偶、概念名词、城市经纬度；只取结构化事实，不复制 Wikipedia 正文
- 仓内快照：data_scripts/_cache/marx-20261202/dbp_persons_facts.json ; dbp_coords.json
- 许可原文存档：`data_scripts/_cache/marx-20261202/LICENSE-dbpedia.txt`（CC BY-SA 3.0 deed 关键段 + DBpedia About 句逐字；版本分歧与商用放行待法务，详见 `docs/台账-数据源许可.md` 条目 S-15）

### 源 S2a：仓外既存选读件 makesi.txt（人民出版社通行译本选段）
- 许可：`TRANSLATION-CPC-PENDING` —— 中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内快照：data_scripts/_cache/marx-20261202/src_makesi.txt（原文件位于并行 LlmApp 资产目录）
- 取用范围：著作篇名、原著年代、概念中文摘录；译文依据人民出版社通行译本，原著作者作品为公版

### 源 S2b：仓外既存选读件 cn_makesi_x.txt（中央编译局通行译本选段）
- 许可：`TRANSLATION-CPC-PENDING` —— 中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内快照：data_scripts/_cache/marx-20261202/src_cn_makesi_x.txt
- 取用范围：《1844 年经济学哲学手稿》《资本论》第二/三卷选段与章次；原著公版

### 源 S2c：仓外既存选读件 cn_makesi_zz.txt（中央编译局通行译本选段）
- 许可：`TRANSLATION-CPC-PENDING` —— 中文译文（中央编译局/人民出版社通行译本选段）；译本版权状态待复核，原著为公版
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内快照：data_scripts/_cache/marx-20261202/src_cn_makesi_zz.txt
- 取用范围：《共产党宣言》《德意志意识形态·费尔巴哈》《哥达纲领批判》《社会主义从空想到科学的发展》选段；原著公版

### 源 S3：仓内既有世界地名坐标表 world_place.txt（D3 地名层）
- 许可：`GEO-FACT` —— 仓内既有世界地名坐标表（D3 地名层）事实坐标；今址概位
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：app/src/main/assets/world_place.txt
- 取用范围：巴黎等 DBpedia 缺坐标城市的今址概位；精度到城市级

### 源 S4：仓内规格/流水登记锚点
- 许可：`SPEC-ANCHOR` —— 仓内规格/流水登记锚点（非外部事实源；仅作流程锚点，不替代史实出处）
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：docs/流水-2026-11-24-15点后-逐字.md:320,:322；落文-全规格备案-含凭据.md:720,:955-961
- 取用范围：专题内已登记的事件/城市锚点；非外部史实出处，涉具体年份仍以 S1/S2 为准

### 源 S5a：中国网《大咖谈马克思》（转我苏网）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：http://news.china.com.cn/2018-06/09/content_51881919.htm
- 取用范围：1830 入中学、1835 毕业作文、1842 为《莱茵报》撰稿、1843 初报纸被查封、1844 大纲与巴黎会面等生平节点

### 源 S5b：人民周刊《共产主义者同盟》李志勇
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://paper.people.com.cn/rmzk/html/2021-03/01/content_2036503.htm
- 取用范围：1846 通讯委员会、1847 同盟一大/二大日期、1848 年 2 月《宣言》出版

### 源 S5c：人民日报《探寻马克思的革命足迹》冯雪珺/许立群/强薇（2018-05-03 23 版）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：http://world.people.com.cn/GB/n1/2018/0503/c1002-29961565.html
- 取用范围：1843 年 10 月底抵巴黎、1844 年 5 月巴黎手稿、1849 赴英、1850 年 6 月阅览证、1851—1856 迪恩街

### 源 S5d：人民网·历史上的今天《1864 年 10 月 11 日马克思领导的第一国际在伦敦成立》
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：http://m.people.cn/n4/2016/1011/c2771-7700467.html
- 取用范围：1864 国际工人协会成立、马克思为创始人之一；1871 公社参与；1876 国际正式宣布解散

### 源 S5e：人民网-中国共产党新闻网《恩格斯与马克思主义》王相坤（《刊授党校》授权）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：http://cpc.people.com.cn/n1/2017/0425/c223633-29234332.html
- 取用范围：恩格斯 1837 辍学、1841 柏林兵役、1842 曼彻斯特、1843 底科隆首晤；1851 论坛报通讯员、1860 襄理资助、1863—1865 三卷手稿、1867 一卷出版、1884 整理遗稿、1885 二卷、1886 马克思主义定名、1894 三卷

### 源 S5f：中华读书报/光明网《理解恩格斯：七十五载人生，八个“生活驿站”》聂锦芳（2020-11-25 13 版）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://epaper.gmw.cn/zhdsb/html/2020-11/25/nw.D110000zhdsb_20201125_1-13.htm
- 取用范围：1838 不来梅、1841 离不来梅/赴柏林、1845 布鲁塞尔、1847 工人协会、1849 流亡伯尔尼、1850 曼彻斯特、1870 迁居伦敦

### 源 S5g：中央党史和文献研究院《马克思心中的蓝天和太阳——纪念燕妮·马克思》
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://www.dswxyjy.org.cn/n1/2021/0702/c427184-32147325.html
- 取用范围：1842 年 10 月莱茵报编辑、1843 年 3 月辞职、1844 年 2 月德法年鉴两篇、1849 年 6 月初抵巴黎

### 源 S5h：中华读书报/光明网《追寻马克思的足迹》（2019-09-11 1-07 版）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://epaper.gmw.cn/zhdsb/html/2019-09/11/nw.D110000zhdsb_20190911_1-07.htm
- 取用范围：1838 父亲去世、1850 迪恩街 64 号、1856 迁居汉普斯特德、1863—1864 莫德纳别墅、1875 梅特兰公园路 41 号

### 源 S5i：中华读书报/光明网《马克思为什么没有完成〈资本论〉的定稿工作》（2017-09-06 1-10 版）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://epaper.gmw.cn/zhdsb/html/2017-09/06/nw.D110000zhdsb_20170906_1-10.htm
- 取用范围：1864 下—1865 春第一手稿、1868 第一章草稿、1872 二版/法文版、1877 摩尔根《古代社会》摘录、1879 科瓦列夫斯基摘录、1880—1881 最后手稿

### 源 S5j：国家高等教育智慧教育平台 慕课《马克思大学好时光》第二章（1835.10—1841.4）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：https://higher.smartedu.cn/course/69052bbf5345b68214576eb3
- 取用范围：1835 年 10 月入波恩大学、1836 年 10 月转柏林大学、1837 年 4 月施特拉劳休养、1840 下半年起写博士论文

### 源 S5k：《马克思恩格斯全集》第四十卷公网扫描 PDF（高校站点；1837《给父亲的信》）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：http://lkb.csnu.edu.cn/upload/history/mksy/upload/102072/upload/file/2021-08-27/1630036363333081288.pdf
- 取用范围：青年马克思 1835—1843 著作与书信编年；1837 年《给父亲的信》

### 源 S5l：光明日报《马克思伦敦居所变迁的微历史》陆伟芳（2026-08-24 14 版，光明网转载）
- 许可：`PUBLIC-WEB-FACT` —— 公开出版物网页事实层（人民日报/光明日报/人民周刊/中央党史和文献研究院/人民网/国家智慧教育平台/高校站点公网 PDF）；事件年份与地点为史实事实，app 侧标注出版物名、URL 与取用日期；正文与译文版权未清
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：http://m.toutiao.com/group/7677300022504997385/
- 取用范围：1849 初切尔西安德森街、1850 年 4 月欠租被逐、1850—1856 迪恩街、1855 幼子埃德加夭折、1856 迁居肯蒂什镇

### 源 S6：教科书级世界史常识骨架（1818—1895 重大史事锚点；未取到在线公版年表）
- 许可：`HISTORY-CANON` —— 教科书级世界史常识骨架（公共领域史实记忆；本轮未取到在线公版编年史页，confidence 一律 low，待公版年表接入后逐条复核）
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-02
- 出处/URL：仓内常识骨架；待公版编年史（MIA/Wikisource/PG 可达后）逐条复核
- 取用范围：同期世界史锚点（革命、危机、公社、战争、工人运动）；年份为通行史学年表，城市坐标取 S1/S3 离线表；细节不展开、不引原文

### 源 S7：GeoNames 城市清单 cities15000（离线快照，CC BY 3.0）
- 许可：`GEONAMES-BYSA` —— GeoNames 城市清单 cities15000 结构化坐标事实，CC BY 3.0；app 侧署名 © GeoNames
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-06
- 出处/URL：https://download.geonames.org/export/dump/cities15000.zip
- 取用范围：波恩/维也纳/布拉格/芝加哥等城市今址概位坐标；城市级精度，署名 © GeoNames

### 源 S8：Project Gutenberg 公版原著文本目录（11 件离线快照）
- 许可：`PG-PD-PENDING` —— Project Gutenberg 公版原著文本（作者逝世逾 70 年，原著 PD）；早期英译个别件残留旧版权注记，入开源包前须法务复核；本轮仅登记源锚点与字节/摘要，未取摘录入包
- 开源包收录：禁入（译本 / BY-SA / 网页事实层 / 规格锚点 / 坐标表均不进 luowen-data）
- 取用日期：2026-12-06
- 出处/URL：https://www.gutenberg.org/
- 取用范围：马克思/恩格斯原著英/德文公版锚点；仅登记 URL/字节/sha256 与在册概念·著作对应关系，不取摘录入包；英译旧版权注记待法务复核
- 公版锚点清单（11 件；未取摘录入包）：

| PG ID | 语种 | 著作 | 字节 | sha256 | 锚点 | URL |
| --- | --- | --- | --- | --- | --- | --- |
| 61 | EN | The Communist Manifesto | 94315 | `ba4623f09e411351ad4f34488289c70eceda8fb9d7977c1db64f0f01ed80cb59` | 共产党宣言；概念 class-conflict / proletariat / communism | https://www.gutenberg.org/cache/epub/61/pg61.txt |
| 31193 | EN | Manifesto of the Communist Party | 114428 | `a9be3e03680a549508184829491dd7c2f1f1e6734db02c23e08f75400d1df12c` | 共产党宣言（另一英译本） | https://www.gutenberg.org/cache/epub/31193/pg31193.txt |
| 1346 | EN | The Eighteenth Brumaire of Louis Bonaparte | 276779 | `af5e849d9eb157bf437ca46808357492f837709af3a44a93cba8e64fed310f95` | 著作《路易·波拿巴的雾月十八日》 | https://www.gutenberg.org/cache/epub/1346/pg1346.txt |
| 27814 | EN | Feuerbach: The Roots of the Socialist Philosophy | 161938 | `15a0e5b89a2cbc56a51bdf17cc6b20ce87d3838c8dbc7bde3746139816e5c84d` | 概念 practice / historical-materialism（费尔巴哈论） | https://www.gutenberg.org/cache/epub/27814/pg27814.txt |
| 32966 | EN | Revolution and Counter-Revolution; Or, Germany in 1848 | 288361 | `be016be5c6e59a4f536c93d9444d869520776bf73e92095905cbdfa519a46eb1` | 世界史锚点 1848 德国革命 | https://www.gutenberg.org/cache/epub/32966/pg32966.txt |
| 17306 | EN | The Condition of the Working-Class in England in 1844 | 736497 | `25ff9b6ba4bef75632145e785f86acfaeeb0b437fd7f8f5409bf103eed7ae93b` | 著作《英国工人阶级状况》 | https://www.gutenberg.org/cache/epub/17306/pg17306.txt |
| 31933 | EN | Landmarks of Scientific Socialism: "Anti-Duehring" | 487465 | `2b3967ff6448165537490cc14ed73d742dabcceec42fe09c31ea17347d91eca0` | 概念 dialectical-materialism / realm-freedom（反杜林论） | https://www.gutenberg.org/cache/epub/31933/pg31933.txt |
| 33111 | EN | The origin of the family, private property, and the state | 416334 | `bfa2671c6a925b8332e07ac5105cc7f05edc18298ae96e113b400c32a60af225` | 概念 primitive-community / origin-family-state（家庭、私有制和国家的起源） | https://www.gutenberg.org/cache/epub/33111/pg33111.txt |
| 39257 | EN | Socialism, Utopian and Scientific | 180149 | `b8a6d2c1820113230b6d02666373400e9a3ad01edbeeb101fa431acd20ad87a8` | 概念 utopian-socialism / scientific-socialism（社会主义从空想到科学的发展） | https://www.gutenberg.org/cache/epub/39257/pg39257.txt |
| 32370 | EN | Secret Diplomatic History of The Eighteenth Century | 220103 | `082ed41a31f183ef148900721947a907a26b7ff95480080360d4edc3f4566fa1` | 著作《十八世纪外交史内幕》 | https://www.gutenberg.org/cache/epub/32370/pg32370.txt |
| 64327 | DE | Der Briefwechsel zwischen Friedrich Engels und Karl Marx 1844 bis 1883, Erster Band | 1224282 | `be9338c6093bc97a73e378fdb9d0aeca3711db5324337f73b0200f9708a30bfb` | 马恩书信集锚点（第一卷，德文） | https://www.gutenberg.org/cache/epub/64327/pg64327.txt |

### 源 S9：公版原著在线文本：《资本论》第二卷 Untermann 英译本（Charles H. Kerr & Co., 1909；MIA 镜像/econlib）与 DTA 1885 汉堡第 2 版德文原版
- 许可：`PD-ORIGINAL` —— 原著公版（作者逝世逾 70 年；德/英原著公版原文摘录，转录自在线公版文本；转录标点与整理层不计入权利）
- 开源包收录：允许
- 取用日期：2026-12-07
- 出处/URL：https://www.econlib.org/library/YPDBooks/Marx/mrxCpB.html ; https://www.historyisaweapon.com/defcon6/works/1885-c2/ch20_01.html ; https://www.marxistleninists.org/M&E/1885-c2/ch20_01.htm ; https://www.deutschestextarchiv.de/book/view/marx_kapital02_1885/420
- 取用范围：《资本论》第二卷第三篇第二十章「简单再生产（Simple Reproduction / Einfache Reproduktion）」§1「问题的提出（The Formulation of the Question / Stellung der Frage）」定义句；英/德文公版原文对校；在线转录层权利未计入

### 源 S10：Project Gutenberg 公版原著文本：恩格斯《家庭、私有制和国家的起源》（G. E. Untermann 译，Charles H. Kerr & Co., 1902；PG eBook #33111）
- 许可：`PD-ORIGINAL` —— 原著公版（作者逝世逾 70 年；德/英原著公版原文摘录，转录自在线公版文本；转录标点与整理层不计入权利）
- 开源包收录：允许
- 取用日期：2026-12-07
- 出处/URL：https://www.gutenberg.org/cache/epub/33111/pg33111.txt
- 取用范围：《家庭、私有制和国家的起源》第九章「Barbarism and Civilization」原始公社共产制家庭与公共财产句；公版英文原文；转录层权利未计入

## 二、未取到的源（本轮不可达，相关条目已入 unresolved）

| 源 | 状态 | 拟取用范围 |
| --- | --- | --- |
| Marxists Internet Archive（marxists.org） | 不可达（000） | 公版原文与英译对照 |
| Wikidata（wikidata.org） | 不可达（000） | CC0 事实层 |
| Wikisource | 不可达（000） | 原著德/英公版文本 |
| Project Gutenberg | 阻断（503） | 公版原文 |
| Archive.org | 不可达（000） | 公版存档 |
| QLever 镜像（qlever.dev） | 实体陈旧/Q 号错位，弃用 | — |

## 三、许可分层统计

逐条 license 分布见 `topic_marx_manifest.json` 的 `licenseDistribution`。

## 四、未解清单

共 24 条，逐条见 `marx_unresolved.tsv`；取不到的条目不入库、不凭记忆补。
