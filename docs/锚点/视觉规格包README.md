# 锚点卡 · 视觉规格包

> 用途：规格包各文件的归属与状态说明；规格内容本身在阶段 2 编写，本卡片只锁结构。

## 一、结构（逐件）

- `README.md`：三阶段门与目录说明（draft 期）。
- `tokens.json`：`status` 字段决定闸是否降级；当前 `draft`。
- `90-槽位对照表.json`：17 个槽，每槽 `file/fallback/spec_ref` 齐。
- `02-屏规格/<编号>.md`：文件名即模块编号，四块（空态/加载态/错误态/槽位清单）缺一判红。
- `10-无视觉项清单.md`：D1/D2/D3/D4/D16/D24/D26/D27/B2/M-91 与 U10/U11/U13（归档 D17）。

## 二、判据

- C4 覆盖度当前缺 14 个编号（D18、D19、D20、D22、D23、D25、D29、U1、U2、U5、U6、U7、U9），DRAFT 降级放过，阶段 2 补齐。
- 转 final 条件：`python3 data_scripts/check-visual-spec.py` 无 DRAFT 降级行且末行 PASS。
