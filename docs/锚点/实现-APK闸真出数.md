# 锚点卡 · g85 APK 闸出包车道真出数（2026-11-30）
> 用途：package.yml 出包后体积闸接线回源锚点。逐字引文禁转述；数字以主报告 §五 实测为准。
> 主报告：`docs/实现-APK闸真出数-2026-11-30.md`

## 一、四处落点（文件:行）
- `package.yml:246` — report 步（build-shard）：`APK budget report (post-build, summary + artifact)`，continue-on-error: true。
- `package.yml:273` — upload 步（build-shard）：artifact `apk-budget-report`，path `apk-budget-report.txt`，`if: always()`。
- `package.yml:396` — report 步（build-baseline，同文复制）；`:423` — upload 步（同）。
- `verify.yml:1204-1206` — g85 注释三行：verify 车道常态 EMPTY，真实数字在 package 车道 report 步。

## 二、原有未动项
- `package.yml:233`、`:383` 两处原 measure 步 `continue-on-error: true` 原样保留；本单未删未改。
- `check-apk-budget.py` 阈值 25 MiB = 26,214,400 B 未改；CLI 照 `<apk路径> [apk路径...]` 多参一次调用。

## 三、实测数字（本地留存包，release/debug）
- release 89,046,264 B（84.92 MiB）：超预算 62,831,864 B（59.92 MiB），rc=1 FAIL。
- debug 106,871,224 B（101.92 MiB）：超预算 80,656,824 B（76.92 MiB），rc=1 FAIL。
- 缺包 rc=3 ENV；无产物落 rc=2 EMPTY（中性，不判 PASS）。

## 四、切阻断条件（同时满足后）
1. 连续 ≥3 次出包双包 ≤26,214,400 B，三处闸（rule-gate / gate-report-ab / package report）均 PASS。
2. 大头资源（样书/ABI/词典子集/图片字体）迁移落地并出包复核。
3. g85 在 gate-levels.json 评估升 blocking。
改法：删 `:247`、`:397` 两处 report 步标记；case 后补退出分流（0→0，1→1，3→3，2→0 中性）；原 measure 步标记稳定后再评估退役。

## 五、验证结论
- `yaml.safe_load` package.yml / verify.yml 均 OK；两段 run 块 `bash -n` OK。
- jobs 4 个未变；steps：build-shard 9→11、build-baseline 9→11，其余不变；verify 10 job / gate-report-ab 3 step 不变。
- diff：package.yml 80 插入 0 删除；verify.yml 3 插入 0 删除。
- 未跑编译；未 git add/commit/push。
