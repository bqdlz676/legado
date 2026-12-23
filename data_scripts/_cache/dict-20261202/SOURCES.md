# 字典真源快照登记（D-01c，2026-12-02）

> 口径：每条外部源登记 URL、抓取时间（北京时间 CST, UTC+8）、许可、条目数、
> 是否入包及理由。底本为公版（PD）的字书，其数字化汇编包装许可单独标注；
> NC（非商用）/ SA（相同方式共享）/ GPL（强传染）一律不进分发物，只登记核对。
> 抓取方式：`git clone --depth 1`（绕开代理单文件上限；本仓实测可通）。

## 一、入包源（PD 底本，可随包分发）

### 1. 康熙字典（清·康熙五十五年，1716）原文
- 仓库：https://github.com/7468696e6b/kangxiDictText
- 快照目录：`kangxiDictText/`；主用文件：`kangxizidian-v3f.txt`
- 上游 commit：`b6d94ad`（2020-07-24）
- 抓取时间：2026-12-02 17:30 CST
- 条目数：46,814 字头（TSV：字头 / 空列 / 卷次·部首·页次 + 原文训释）
- 许可：仓库代码 MIT License（Copyright 2020 7468696e6b）；字典底本为 1716 年公版，
  无著作权限制。摘录仅取底本逐字子串，节引在释义末尾标「〔节引〕」。
- 用途：本轮回填主源（直取 + 异体反查）。

### 2. 說文解字注（清·段玉裁）／說文原文（汉·许慎）
- 仓库：https://github.com/lagrange-landada/shuowen
- 快照目录：`shuowen-duanzhu/`；数据：`Codes/data/*.json`（一字一文件）
- 上游 commit：`4ca5250`（2026-11-16）
- 抓取时间：2026-12-02 17:33 CST
- 条目数：9,833 条（字段 wordhead / explanation / volume / radical / pronunciation）
- 许可：仓库 README 未声明 SPDX 许可；所录底本《說文解字注》为清代公版，
  摘录仅取許慎說文原文句，段注案语不入释义。**注意**：二次分发前应复核该汇编
  是否另有附加条款；当前仅以公版底本事实入包。
- 用途：康熙未中字头的补充源（直取 + 异体反查）。

## 二、已评估但禁止入包（仅登记 / 交叉核对，不搬运正文）

### 3. 宋本玉篇（HDIC Project, SYP）
- 仓库：https://github.com/mpsuzuki/pr-hdic
- 快照目录：`pr-hdic/`；文件：`SYP.tsv`（22,810 行）
- 上游 commit：`2cda1f2`（2024-05-08）
- 抓取时间：2026-12-02 17:34 CST
- 许可：CC BY-NC-SA 4.0 International（非商用 + 相同方式共享）。
- 结论：**不入包**。本轮仅作交叉核对，核对命中 96 条，未回填、未复制注文。

### 4. 廣韻（YontenData 韵图数据）
- 仓库：https://github.com/myinter/YontenData
- 快照目录：`YontenData/`
- 上游 commit：`8468fbb`（2025-12-29）
- 抓取时间：2026-12-02 17:32 CST
- 现状：`kuangJyon.sqlite` / `廣韻20131021.xls` 均为 133 字节 Git LFS 占位；
  `YondoData/Yondo.json` 仅韵图字头与声韵归部，**无字训释文本**。
- 结论：不可用作释义源；已在未解条目 triedSources 记录「LFS 占位 / 仅韵图字头」。

### 5. cnshD/Kangxi-Dictionary（清洗对齐版康熙）
- 仓库：https://github.com/cnshD/Kangxi-Dictionary
- 快照目录：`Kangxi-Dictionary/`（Part1/Part2 JSON）
- 上游 commit：`6a09688`（2026-07-28）
- 抓取时间：2026-12-02 17:31 CST
- 许可：CC BY-NC 4.0（僅限學術與非商業開源交流），含水印与商用禁止条款。
- 结论：**不入包**；未取其任何释义。

### 6. ksanaforge/kangxizidian
- 仓库：https://github.com/ksanaforge/kangxizidian
- 快照目录：`kangxizidian/`
- 上游 commit：`d64472a`（2015-05-30）
- 抓取时间：2026-12-02 17:31 CST
- 许可：GPLv3（强传染 copyleft）。
- 结论：**不入包**；未取其数据。

## 三、核对渠道（不抓取、不入包）

- 教育部《重編國語辭典修訂本》：CC BY-ND，仅作核对，禁止进分发物。
- 汉字全息资源应用系统：仅取页面可公开引用的事实写入 source 字段，不搬正文。

## 四、禁入清单（版权在保护期，本轮未使用）

现代汉语词典、汉语大字典、王力《古汉语字典》。

## 五、本地既有公版层（前轮已落资产）

- `app/src/main/assets/books/说文解字.txt`（编号行格式，前轮已挖掘）
- `app/src/main/assets/char_shuowen.txt`（legacy 说文辅助表，前轮已挖掘）
- `_cache/char-variants.tsv`（Unihan + OpenCC 繁简/异体等价对，26,518 对）
