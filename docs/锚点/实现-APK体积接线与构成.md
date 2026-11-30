# 锚点卡 · g85 APK 包体预算接线与构成（2026-11-30）
> 用途：g85 登记/接线/解剖回源锚点。逐字引文禁转述；数字以主报告 §四 实测为准。
> 主报告：`docs/实现-APK体积接线与构成-2026-11-30.md`

## 一、三处落点（文件:行）
- `data_scripts/gate-levels.json:1268` — g85，level=audit，script=`check-apk-budget.py`，channels=`full_gate_round`/`ci_compile_contract`。
- `data_scripts/rule-gate.sh:1025` — g85 执行块；0 ok / 2 say EMPTY / 3 skip_audit(UNVERIFIED) / 其他 bad；产物目录 `app/build/outputs/apk`。
- `.github/workflows/verify.yml:1204` — gate-report-ab 追加 g85，复用 `record`/`dump_block`，纳入合计四态计数。

## 二、实测数字（压缩后口径）
- release 89,046,264 B（84.92 MiB）：assets 44,593,867（50.4%）/ lib 10,595,928（12.0%）/ dex 28,461,786（32.2%）/ res 2,160,013（2.4%）/ 其他 2,618,921（3.0%）。
- debug 106,871,224 B（101.92 MiB）：assets 49,595,637（46.7%）/ lib 10,595,928（10.0%）/ dex 41,047,888（38.7%）/ res 2,217,615（2.1%）/ 其他 2,716,174（2.6%）。
- 大头：词典六件 24,848,094 B；样书 45 本 13,028,276 B；lib 四 ABI 全打包。

## 三、可复现取数命令
```bash
python3 - <<'PY'
import zipfile, collections, os, sys
for apk in sys.argv[1:]:
    z=zipfile.ZipFile(apk); bc=collections.Counter(); bu=collections.Counter()
    for i in z.infolist():
        n=i.filename
        k='assets' if n.startswith('assets/') else 'lib' if n.startswith('lib/') else 'dex' if n.endswith('.dex') else 'res' if n.startswith('res/') else '其他'
        bc[k]+=i.compress_size; bu[k]+=i.file_size
    t=sum(bc.values()); print(apk, os.path.getsize(apk))
    for k in ['assets','lib','dex','res','其他']:
        print(k, bc[k], '%.1f%%'%(bc[k]/t*100), bu[k])
PY <release.apk> <debug.apk>
```

## 四、边界与未删项
- `package.yml:233`、`:343` 两处 `continue-on-error: true` 未删；可删条件见主报告 §六（连续出包 ≤25MiB + 资源迁移落地 + g85 评估升 blocking）。
- 未改脚本阈值（25 MiB = 26,214,400 B）；未跑编译；未 git add/commit/push。

## 五、验证结论
- JSON 可解析（85 条、id 无重复）；`bash -n` 通过；YAML 可解析；`--selftest` rc=0。
- 四态活跑：双包 rc=1 FAIL（OVER_BUDGET）；无参 rc=2 EMPTY；缺包 rc=3 ENV。
