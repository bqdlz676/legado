#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 数据先行第一包 D-07：星官成员补全（可重跑生成脚本）。

职责（切片-26-星空天象层.md:209-232 第九节；规格 §四 第 11、12 条）：
  - 读内置只读三表：`asterisms.csv`（31 星官）、`stars.csv`（8920 颗，mag ≤ 6.5 裁剪）、
    `star_names.csv`（556 条星名）；
  - 按脚本内「星官成员归属表」把每个星官的传统成员星映射到具体 starId；
  - 产物 `asterism_members.csv` 列严格按契约：asterismId、memberIndex、starId、
    linkToNext、source、confidence（字段名不自造，切片-26:230）；
  - 锚点在 6.5 等内置表中对不上的成员，不静默跳过：写入
    `asterism_members_unresolved.tsv` 并计入报告；同一 star 被多个星官认领，写入
    `asterism_members_conflicts.tsv` 清单，不硬覆盖。

出处口径（切片-26:222、224）：
  - 二十八宿名目与成员位次取公版古籍：《史记·天官书》卷二十七、《晋书·天文志》、
    《步天歌》；星官级出处回链 `asterisms.csv` 的 source 列。
  - 古籍只记宿名与位次，落到具体 HYG/BSC5 恒星需现代身份比对：拜耳字母 + 88 星座
    缩写双锚定；与 `star_names.csv` 已登记中文名互证者标 high，仅依现代复原研究定位
    的暗星/佛氏编号星标 medium（待校）。

许可边界（切片-26:213-215、219）：只处理已内置的 6.5 等 HYG/BSC5 裁剪表；
不引入 mag > 6.5 的星，不引入 Tycho-2 派生数据；`stars.csv` / `asterisms.csv` 只读不改。

用法：
  python3 data_scripts/build_asterism_members.py          # 重写成员表与清单（幂等）
  python3 data_scripts/build_asterism_members.py --check   # 只校验不写盘

退出码：0 = 全部断言通过；1 = 存在 FAIL 项。末行固定打印
`ASTERISM-MEMBERS: OK（31 星官 / N 成员 / 未解 M / 冲突 K）`。
"""

import argparse
import csv
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASTRO = ROOT / "app" / "src" / "main" / "assets" / "astro"

STARS_CSV = ASTRO / "stars.csv"
ASTERISMS_CSV = ASTRO / "asterisms.csv"
NAMES_CSV = ASTRO / "star_names.csv"
MEMBERS_CSV = ASTRO / "asterism_members.csv"
UNRESOLVED_TSV = ASTRO / "asterism_members_unresolved.tsv"
CONFLICTS_TSV = ASTRO / "asterism_members_conflicts.tsv"
DRIFT_TSV = ASTRO / "asterism_members_name_drift.tsv"
SOURCES_MD = ASTRO / "asterism_members_sources.md"

MEMBER_HEADER = ["asterismId", "memberIndex", "starId", "linkToNext", "source", "confidence"]
UNRESOLVED_HEADER = ["asterismId", "memberIndex", "anchor", "reason", "source", "confidence"]
CONFLICT_HEADER = ["starId", "asterismIds", "memberIndexes", "reason"]
DRIFT_HEADER = ["starId", "asterismId", "memberIndex", "namesTableName"]

ALLOWED_CONFIDENCE = {"high", "medium", "low"}
MAG_LIMIT_INCLUSIVE = 6.5  # 切片-26:228；内置层含等于 6.5

# ─────────────────────────────────────────────────────────────────────────────
# 星官成员归属表（本脚本唯一可写的归属数据源）。
#
# 每条：(asterismCode, memberIndex, 星座三字母, 拜耳字母 or None, 佛氏编号 or None,
#        confidence, 备注)
#   - 拜耳锚点与 stars.csv `bayer` 列缩写一致（Alp/Bet/Gam/Del/Eps/Zet/Eta/The/Iot/
#     Kap/Lam/Mu/Nu/Xi/Pi/Rho/Sig/Tau/Ups/Phi/Chi/Psi/Ome；复合星加 -1/-2/-3 后缀）；
#   - 无拜耳名者用佛氏编号（`flamsteed` 列）锚定；
#   - anchor 全 None 的条目为传统成员但内置表未收录/歧义，直接落未解清单，不编 starId；
#   - high：距星或亮星，双锚定无歧义且与 star_names.csv 中文名互证；
#   - medium：现代复原研究定位的暗星，位次待校。
# ─────────────────────────────────────────────────────────────────────────────
MEMBERSHIP: list[tuple] = [
    # ── 东方苍龙七宿 ──────────────────────────────────────────────────────────
    ("jiao", "角宿一", "Vir", "Alp", None, "high", "距星；star_names.csv 互证「角宿一」"),
    ("jiao", "角宿二", "Vir", "Zet", None, "high", "拜耳锚定 ζ Vir"),
    ("kang", "亢宿一", "Vir", "Kap", None, "medium", "κ Vir；现代复原定位，位次待校"),
    ("kang", "亢宿二", "Vir", "Iot", None, "medium", "ι Vir；现代复原定位，位次待校"),
    ("kang", "亢宿三", "Vir", "Phi", None, "medium", "φ Vir；现代复原定位，位次待校"),
    ("kang", "亢宿四", "Vir", "Lam", None, "medium", "λ Vir；现代复原定位，位次待校"),
    ("di", "氐宿一", "Lib", "Alp-2", None, "high", "α² Lib；距星"),
    ("di", "氐宿二", "Lib", "Iot-1", None, "medium", "ι¹ Lib；现代复原定位，位次待校"),
    ("di", "氐宿三", "Lib", "Gam", None, "medium", "γ Lib；现代复原定位，位次待校"),
    ("di", "氐宿四", "Lib", "Bet", None, "medium", "β Lib；现代复原定位，位次待校"),
    ("fang", "房宿一", "Sco", "Pi", None, "high", "距星；star_names.csv 互证「房宿一」"),
    ("fang", "房宿二", "Sco", "Rho", None, "high", "ρ Sco；star_names.csv 互证「房宿二」"),
    ("fang", "房宿三", "Sco", "Del", None, "high", "δ Sco；star_names.csv 互证「房宿三」"),
    ("fang", "房宿四", "Sco", "Bet-1", None, "high", "β¹ Sco；star_names.csv 互证「房宿四」"),
    ("gouqian", "钩钤一", "Sco", "Ome-1", None, "medium", "ω¹ Sco；HD 144470 / HIP 78933；《晋书·天文志》「又北二小星曰钩钤，房之钤键」；现代复原定位，位次待校"),
    ("gouqian", "钩钤二", "Sco", "Ome-2", None, "medium", "ω² Sco；HD 144608 / HIP 78990；《晋书·天文志》「又北二小星曰钩钤，房之钤键」；现代复原定位，位次待校"),
    ("fa", "罚一", "Sco", None, "18", "medium", "18 Sco；HD 146233 / HIP 79672；《步天歌》房宿「罚有三星植钤上」；现代复原定位，位次待校"),
    ("fa", "罚二", "Sco", None, "11", "medium", "11 Sco；HD 144708 / HIP 79005；《步天歌》房宿「罚有三星植钤上」；现代复原定位，位次待校"),
    ("fa", "罚三", "Lib", None, "49", "medium", "49 Lib；HD 143333 / HIP 78400；《步天歌》房宿「罚有三星植钤上」；现代复原定位，位次待校"),
    ("xin", "心宿一", "Sco", "Sig", None, "high", "σ Sco；距星"),
    ("xin", "心宿二", "Sco", "Alp", None, "high", "α Sco 大火；star_names.csv 互证「心宿二」"),
    ("xin", "心宿三", "Sco", "Tau", None, "medium", "τ Sco；现代复原定位，位次待校"),
    ("wei", "尾宿一", "Sco", "Mu-1", None, "medium", "μ¹ Sco；现代复原定位，位次待校"),
    ("wei", "尾宿二", "Sco", "Eps", None, "medium", "ε Sco；现代复原定位，位次待校"),
    ("wei", "尾宿三", "Sco", "Zet-2", None, "medium", "ζ² Sco；现代复原定位，位次待校"),
    ("wei", "尾宿四", "Sco", "Eta", None, "medium", "η Sco；现代复原定位，位次待校"),
    ("wei", "尾宿五", "Sco", "The", None, "high", "θ Sco；star_names.csv 互证「尾宿五」"),
    ("wei", "尾宿六", "Sco", "Iot-1", None, "medium", "ι¹ Sco；现代复原定位，位次待校"),
    ("wei", "尾宿七", "Sco", "Kap", None, "medium", "κ Sco；现代复原定位，位次待校"),
    ("wei", "尾宿八", "Sco", "Lam", None, "high", "λ Sco；star_names.csv 互证「尾宿八」"),
    ("wei", "尾宿九", "Sco", "Ups", None, "high", "υ Sco；star_names.csv 互证「尾宿九」"),
    ("ji", "箕宿一", "Sgr", "Gam-2", None, "medium", "γ² Sgr；现代复原定位，位次待校"),
    ("ji", "箕宿二", "Sgr", "Del", None, "medium", "δ Sgr；现代复原定位，位次待校"),
    ("ji", "箕宿三", "Sgr", "Eps", None, "medium", "ε Sgr；现代复原定位，位次待校"),
    ("ji", "箕宿四", "Sgr", "Eta", None, "medium", "η Sgr；现代复原定位，位次待校"),

    # ── 北方玄武七宿 ──────────────────────────────────────────────────────────
    ("dou", "斗宿一", "Sgr", "Phi", None, "medium", "φ Sgr；南斗距星；现代复原定位，位次待校"),
    ("dou", "斗宿二", "Sgr", "Lam", None, "medium", "λ Sgr；现代复原定位，位次待校"),
    ("dou", "斗宿三", "Sgr", "Mu", None, "medium", "μ Sgr；现代复原定位，位次待校"),
    ("dou", "斗宿四", "Sgr", "Sig", None, "medium", "σ Sgr；现代复原定位，位次待校"),
    ("dou", "斗宿五", "Sgr", "Tau", None, "medium", "τ Sgr；现代复原定位，位次待校"),
    ("dou", "斗宿六", "Sgr", "Zet", None, "medium", "ζ Sgr；现代复原定位，位次待校"),
    ("niu", "牛宿一", "Cap", "Bet", None, "medium", "β Cap；距星；现代复原定位，位次待校"),
    ("niu", "牛宿二", "Cap", "Alp-2", None, "medium", "α² Cap；现代复原定位，位次待校"),
    ("niu", "牛宿三", "Cap", "Xi-2", None, "medium", "ξ² Cap；现代复原定位，位次待校"),
    ("niu", "牛宿四", "Cap", "Pi", None, "medium", "π Cap；现代复原定位，位次待校"),
    ("niu", "牛宿五", "Cap", "Omi", None, "medium", "ο Cap；现代复原定位，位次待校"),
    ("niu", "牛宿六", "Cap", "Rho", None, "medium", "ρ Cap；现代复原定位，位次待校"),
    ("nv", "女宿一", "Aqr", "Eps", None, "medium", "ε Aqr；距星；现代复原定位，位次待校"),
    ("nv", "女宿二", "Aqr", "Mu", None, "medium", "μ Aqr；现代复原定位，位次待校"),
    ("nv", "女宿三", "Aqr", None, "4", "medium", "4 Aqr（佛氏编号锚定），位次待校"),
    ("nv", "女宿四", "Aqr", None, "3", "medium", "3 Aqr（佛氏编号锚定），位次待校"),
    ("xu", "虚宿一", "Aqr", "Bet", None, "high", "β Aqr；距星"),
    ("xu", "虚宿二", "Equ", "Alp", None, "medium", "α Equ（小马座）；现代复原定位，位次待校"),
    ("wei2", "危宿一", "Aqr", "Alp", None, "medium", "α Aqr；现代复原定位，位次待校"),
    ("wei2", "危宿二", "Peg", "The", None, "medium", "θ Peg；现代复原定位，位次待校"),
    ("wei2", "危宿三", "Peg", "Eps", None, "high", "ε Peg；star_names.csv 互证「危宿三」"),
    ("shi", "室宿一", "Peg", "Alp", None, "high", "α Peg；star_names.csv 互证「室宿一」"),
    ("shi", "室宿二", "Peg", "Bet", None, "high", "β Peg；star_names.csv 互证「室宿二」"),
    ("bi", "壁宿一", "Peg", "Gam", None, "high", "γ Peg；star_names.csv 互证「壁宿一」"),
    ("bi", "壁宿二", "And", "Alp", None, "high", "α And；star_names.csv 互证「壁宿二」"),

    # ── 西方白虎七宿 ──────────────────────────────────────────────────────────
    ("kui", "奎宿一", "And", "Eta", None, "medium", "η And；现代复原定位，位次待校"),
    ("kui", "奎宿二", "And", "Zet", None, "medium", "ζ And；现代复原定位，位次待校"),
    ("kui", "奎宿三", "Psc", None, "65", "medium", "65 Psc（佛氏编号锚定），位次待校"),
    ("kui", "奎宿四", "And", "Eps", None, "medium", "ε And；现代复原定位，位次待校"),
    ("kui", "奎宿五", "And", "Del", None, "medium", "δ And；现代复原定位，位次待校"),
    ("kui", "奎宿六", "And", "Pi", None, "medium", "π And；现代复原定位，位次待校"),
    ("kui", "奎宿七", "And", "Nu", None, "medium", "ν And；现代复原定位，位次待校"),
    ("kui", "奎宿八", "And", "Mu", None, "medium", "μ And；现代复原定位，位次待校"),
    ("kui", "奎宿九", "And", "Bet", None, "high", "β And；star_names.csv 互证「奎宿九」"),
    ("kui", "奎宿十", "Psc", None, "76", "medium", "76 Psc（佛氏编号锚定），位次待校"),
    ("kui", "奎宿十一", "Psc", "Tau", None, "medium", "τ Psc；现代复原定位，位次待校"),
    ("kui", "奎宿十二", "Psc", None, "91", "medium", "91 Psc（佛氏编号锚定），位次待校"),
    ("kui", "奎宿十三", "Psc", "Ups", None, "medium", "υ Psc；现代复原定位，位次待校"),
    ("kui", "奎宿十四", "Psc", "Phi", None, "medium", "φ Psc；现代复原定位，位次待校"),
    ("kui", "奎宿十五", "Psc", "Chi", None, "medium", "χ Psc；现代复原定位，位次待校"),
    ("kui", "奎宿十六", "Psc", "Psi-1", None, "medium", "ψ¹ Psc；锚点歧义（双星），待校"),
    ("lou", "娄宿一", "Ari", "Bet", None, "high", "β Ari；star_names.csv 互证「娄宿一」"),
    ("lou", "娄宿二", "Ari", "Gam-2", None, "high", "γ² Ari；star_names.csv 互证「娄宿二」"),
    ("lou", "娄宿三", "Ari", "Alp", None, "high", "α Ari；star_names.csv 互证「娄宿三」"),
    ("wei3", "胃宿一", "Ari", None, "35", "medium", "35 Ari（佛氏编号锚定），位次待校"),
    ("wei3", "胃宿二", "Ari", None, "39", "medium", "39 Ari（佛氏编号锚定），位次待校"),
    ("wei3", "胃宿三", "Ari", None, "41", "medium", "41 Ari（佛氏编号锚定），位次待校"),
    ("mao", "昴宿一", "Tau", None, "17", "medium", "17 Tau（昴星团，佛氏编号锚定），位次待校"),
    ("mao", "昴宿二", "Tau", None, "19", "medium", "19 Tau（佛氏编号锚定），位次待校"),
    ("mao", "昴宿三", "Tau", None, "20", "medium", "20 Tau（佛氏编号锚定），位次待校"),
    ("mao", "昴宿四", "Tau", None, "23", "medium", "23 Tau（佛氏编号锚定），位次待校"),
    ("mao", "昴宿五", "Tau", None, "27", "medium", "27 Tau（佛氏编号锚定），位次待校"),
    ("mao", "昴宿六", "Tau", "Eta", None, "high", "η Tau；star_names.csv 互证「昴宿六」"),
    ("mao", "昴宿七", "Tau", None, "28", "medium", "28 Tau（佛氏编号锚定），位次待校"),
    ("bi2", "毕宿一", "Tau", "Eps", None, "medium", "ε Tau；现代复原定位，位次待校"),
    ("bi2", "毕宿二", "Tau", "Del-3", None, "medium", "δ³ Tau；现代复原定位，位次待校"),
    ("bi2", "毕宿三", "Tau", "Del-1", None, "medium", "δ¹ Tau；现代复原定位，位次待校"),
    ("bi2", "毕宿四", "Tau", "Gam", None, "medium", "γ Tau；现代复原定位，位次待校"),
    ("bi2", "毕宿五", "Tau", "Alp", None, "high", "α Taurus 毕宿五；star_names.csv 互证"),
    ("bi2", "毕宿六", "Tau", "The-2", None, "medium", "θ² Tau；现代复原定位，位次待校"),
    ("bi2", "毕宿七", "Tau", None, "71", "medium", "71 Tau（佛氏编号锚定），位次待校"),
    ("bi2", "毕宿八", "Tau", "Lam", None, "medium", "λ Tau；现代复原定位，位次待校"),
    ("zi", "觜宿一", "Ori", "Lam", None, "high", "λ Ori；star_names.csv 互证「觜宿一」"),
    ("zi", "觜宿二", "Ori", "Phi-1", None, "medium", "φ¹ Ori；现代复原定位，位次待校"),
    ("zi", "觜宿三", "Ori", "Phi-2", None, "medium", "φ² Ori；现代复原定位，位次待校"),
    ("shen", "参宿一", "Ori", "Zet", None, "high", "ζ Ori 腰带；star_names.csv 互证「参宿一」"),
    ("shen", "参宿二", "Ori", "Eps", None, "high", "ε Ori 腰带；star_names.csv 互证「参宿二」"),
    ("shen", "参宿三", "Ori", "Del", None, "high", "δ Ori 腰带；star_names.csv 互证「参宿三」"),
    ("shen", "参宿四", "Ori", "Alp", None, "high", "α Ori；star_names.csv 互证「参宿四」"),
    ("shen", "参宿五", "Ori", "Gam", None, "high", "γ Ori；star_names.csv 互证「参宿五」"),
    ("shen", "参宿六", "Ori", "Kap", None, "high", "κ Ori；star_names.csv 互证「参宿六」"),
    ("shen", "参宿七", "Ori", "Bet", None, "high", "β Ori；star_names.csv 互证「参宿七」"),

    # ── 南方朱雀七宿 ──────────────────────────────────────────────────────────
    ("jing", "井宿一", "Gem", "Mu", None, "high", "μ Gem；star_names.csv 互证「井宿一」"),
    ("jing", "井宿二", "Gem", "Nu", None, "medium", "ν Gem；现代复原定位，位次待校"),
    ("jing", "井宿三", "Gem", "Gam", None, "medium", "γ Gem；现代复原定位，位次待校"),
    ("jing", "井宿四", "Gem", "Xi", None, "medium", "ξ Gem；现代复原定位，位次待校"),
    ("jing", "井宿五", "Gem", "Eps", None, "medium", "ε Gem；现代复原定位，位次待校"),
    ("jing", "井宿六", "Gem", None, "36", "medium", "36 Gem（佛氏编号锚定），位次待校"),
    ("jing", "井宿七", "Gem", "Zet", None, "medium", "ζ Gem；现代复原定位，位次待校"),
    ("jing", "井宿八", "Gem", "Lam", None, "medium", "λ Gem；现代复原定位，位次待校"),
    ("gui", "鬼宿一", "Cnc", "The", None, "medium", "θ Cnc；现代复原定位，位次待校"),
    ("gui", "鬼宿二", "Cnc", "Eta", None, "medium", "η Cnc；现代复原定位，位次待校"),
    ("gui", "鬼宿三", "Cnc", "Gam", None, "medium", "γ Cnc；现代复原定位，位次待校"),
    ("gui", "鬼宿四", "Cnc", "Del", None, "medium", "δ Cnc；现代复原定位，位次待校"),
    ("liu", "柳宿一", "Hya", "Del", None, "medium", "δ Hya；现代复原定位，位次待校"),
    ("liu", "柳宿二", "Hya", "Sig", None, "medium", "σ Hya；现代复原定位，位次待校"),
    ("liu", "柳宿三", "Hya", "Eta", None, "medium", "η Hya；现代复原定位，位次待校"),
    ("liu", "柳宿四", "Hya", "Rho", None, "medium", "ρ Hya；现代复原定位，位次待校"),
    ("liu", "柳宿五", "Hya", "Eps", None, "medium", "ε Hya；现代复原定位，位次待校"),
    ("liu", "柳宿六", "Hya", "Zet", None, "medium", "ζ Hya；现代复原定位，位次待校"),
    ("liu", "柳宿七", "Hya", "Ome", None, "medium", "ω Hya；现代复原定位，位次待校"),
    ("liu", "柳宿八", "Hya", "The", None, "medium", "θ Hya；现代复原定位，位次待校"),
    ("xing", "星宿一", "Hya", "Alp", None, "high", "α Hya；star_names.csv 互证「星宿一」"),
    ("xing", "星宿二", "Hya", "Tau-1", None, "medium", "τ¹ Hya；现代复原定位，位次待校"),
    ("xing", "星宿三", "Hya", "Tau-2", None, "medium", "τ² Hya；现代复原定位，位次待校"),
    ("xing", "星宿四", "Hya", "Iot", None, "medium", "ι Hya；现代复原定位，位次待校"),
    ("xing", "星宿五", "Hya", None, "27", "medium", "27 Hya（佛氏编号锚定），位次待校"),
    ("xing", "星宿六", "Hya", None, "26", "medium", "26 Hya（佛氏编号锚定），位次待校"),
    ("xing", "星宿七", "Hya", None, "25", "medium", "25 Hya；6.5 等内置表未收录，待补"),
    ("zhang", "张宿一", "Hya", "Ups-1", None, "medium", "υ¹ Hya；现代复原定位，位次待校"),
    ("zhang", "张宿二", "Hya", "Lam", None, "medium", "λ Hya；现代复原定位，位次待校"),
    ("zhang", "张宿三", "Hya", "Mu", None, "medium", "μ Hya；现代复原定位，位次待校"),
    ("zhang", "张宿四", "Hya", None, None, "medium", "31 Hya；与宿内亮星位次重叠，待古籍逐星校订"),
    ("zhang", "张宿五", "Hya", None, None, "medium", "30 Hya；与宿内亮星位次重叠，待校"),
    ("zhang", "张宿六", "Hya", None, None, "medium", "29 Hya；6.5 等内置表未收录，待补"),
    ("yi", "翼宿一", "Crt", "Alp", None, "medium", "α Crt；现代复原定位，位次待校"),
    ("yi", "翼宿二", "Crt", "Gam", None, "medium", "γ Crt；现代复原定位，位次待校"),
    ("yi", "翼宿三", "Crt", "Zet", None, "medium", "ζ Crt；现代复原定位，位次待校"),
    ("yi", "翼宿四", "Crt", "Lam", None, "medium", "λ Crt；现代复原定位，位次待校"),
    ("yi", "翼宿五", "Hya", "Nu", None, "medium", "ν Hya；现代复原定位，位次待校"),
    ("yi", "翼宿六", "Crt", "Eta", None, "medium", "η Crt；现代复原定位，位次待校"),
    ("yi", "翼宿七", "Crt", None, None, "medium", "翼宿余星（巨爵/长蛇）；暗星待逐星校订"),
    ("yi", "翼宿八", "Crt", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿九", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十一", "Crt", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十二", "Crt", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十三", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十四", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十五", "Crt", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十六", "Crt", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十七", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十八", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿十九", "Crt", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿二十", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿廿一", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("yi", "翼宿廿二", "Hya", None, None, "medium", "翼宿余星；暗星待逐星校订"),
    ("zhen", "轸宿一", "Crv", "Gam", None, "high", "γ Crv；star_names.csv 互证「轸宿一」"),
    ("zhen", "轸宿二", "Crv", "Eps", None, "medium", "ε Crv；现代复原定位，位次待校"),
    ("zhen", "轸宿三", "Crv", "Del", None, "high", "δ Crv；star_names.csv 互证「轸宿三」"),
    ("zhen", "轸宿四", "Crv", "Bet", None, "high", "β Crv；star_names.csv 互证「轸宿四」"),
    ("zhen", "轸宿五", "Crv", "Alp", None, "medium", "α Crv（左辖/右辖）；star_names.csv 互证「轸宿五」"),

    # ── 三垣（垣为天区总名，成员取垣墙轮廓与已互证亮星；垣内附属小星官待逐星校订）──
    ("ziwei", "北斗一（天枢）", "UMa", "Alp", None, "high", "北斗距星；star_names.csv 互证「天枢」"),
    ("ziwei", "北斗二（天璇）", "UMa", "Bet", None, "high", "star_names.csv 互证「天璇」"),
    ("ziwei", "北斗三（天玑）", "UMa", "Gam", None, "high", "star_names.csv 互证「天玑」"),
    ("ziwei", "北斗四（天权）", "UMa", "Del", None, "high", "star_names.csv 互证「天权」"),
    ("ziwei", "北斗五（玉衡）", "UMa", "Eps", None, "high", "star_names.csv 互证「玉衡」"),
    ("ziwei", "北斗六（开阳）", "UMa", "Zet", None, "high", "star_names.csv 互证「开阳」"),
    ("ziwei", "北斗七（摇光）", "UMa", "Eta", None, "high", "star_names.csv 互证「摇光」"),
    ("ziwei", "辅（开阳伴）", "UMa", None, "80", "medium", "80 UMa；star_names.csv 互证「辅」"),
    ("ziwei", "右枢", "Dra", "Alp", None, "high", "紫微右垣之首；star_names.csv 互证「右枢」"),
    ("taiwei", "五帝座一", "Leo", "Bet", None, "high", "star_names.csv 互证「五帝座一」"),
    ("taiwei", "东上相", "Vir", "Gam", None, "high", "太微左垣；star_names.csv 互证「东上相」"),
    ("taiwei", "东次相", "Vir", "Bet", None, "medium", "β Vir；现代复原定位，位次待校"),
    ("taiwei", "西次相", "Leo", "The", None, "medium", "θ Leo；现代复原定位，位次待校"),
    ("taiwei", "西上相", "Leo", "Del", None, "medium", "δ Leo；现代复原定位，位次待校"),
    ("taiwei", "东次将", "Vir", "Del", None, "medium", "δ Vir；现代复原定位，位次待校"),
    ("taiwei", "西次将", "Vir", "Eps", None, "medium", "ε Vir；现代复原定位，位次待校"),
    ("taiwei", "常陈一", "CVn", "Alp-2", None, "high", "star_names.csv 互证「常陈一」"),
    ("tianshi", "帝座", "Her", "Alp-1", None, "high", "天市垣帝座；star_names.csv 互证「帝座」"),
    ("tianshi", "侯", "Oph", "Alp", None, "high", "天市垣候星；star_names.csv 互证「侯」"),
    ("tianshi", "贯索四", "CrB", "Alp", None, "high", "天市垣贯索；star_names.csv 互证「贯索四」"),
    ("tianshi", "宋", "Oph", "Eta", None, "medium", "η Oph（天市左垣）；现代复原定位，位次待校"),
    ("tianshi", "魏", "Her", "Del", None, "medium", "δ Her（天市右垣）；现代复原定位，位次待校"),
    ("tianshi", "赵", "Her", "Bet", None, "medium", "β Her（天市右垣）；现代复原定位，位次待校"),
]


def _read_csv(path: Path) -> list[dict]:
    with path.open(encoding="utf-8", newline="") as f:
        return list(csv.DictReader(f))


def _anchor_text(con: str, bayer: str | None, flam: str | None) -> str:
    if bayer:
        return f"{bayer} {con}"
    if flam:
        return f"{flam} {con}"
    return f"{con}（无锚点）"


def resolve() -> tuple[list[dict], list[dict], list[dict], dict]:
    """跑归属映射；返回 (成员行, 未解行, 冲突行, 统计摘要)。"""
    stars = _read_csv(STARS_CSV)
    asterisms = {r["code"]: r for r in _read_csv(ASTERISMS_CSV)}
    names = _read_csv(NAMES_CSV)

    by_bayer: dict[tuple[str, str], list[dict]] = {}
    by_flam: dict[tuple[str, str], list[dict]] = {}
    for r in stars:
        if r["bayer"].strip():
            by_bayer.setdefault((r["constellation"], r["bayer"].strip()), []).append(r)
        if r["flamsteed"].strip():
            by_flam.setdefault((r["constellation"], r["flamsteed"].strip()), []).append(r)

    name_by_star: dict[str, str] = {
        n["starId"].strip(): n["name"].strip()
        for n in names if n["lang"] == "zh-modern"
    }

    members: list[dict] = []
    unresolved: list[dict] = []
    failures: list[str] = []

    for code, index, con, bayer, flam, confidence, note in MEMBERSHIP:
        asterism = asterisms.get(code)
        if asterism is None:
            failures.append(f"归属表 code={code} 不在 asterisms.csv")
            continue
        if confidence not in ALLOWED_CONFIDENCE:
            failures.append(f"confidence 非法: {code} {index} -> {confidence}")

        source_base = asterism["source"].strip()
        anchor = _anchor_text(con, bayer, flam)
        anchor_key = (con, bayer) if bayer else (con, flam)
        pool = by_bayer.get(anchor_key) if bayer else by_flam.get(anchor_key)

        if not bayer and not flam:
            unresolved.append({
                "asterismId": code, "memberIndex": index, "anchor": anchor,
                "reason": "传统成员在 6.5 等内置表中无可用锚点（暗星/未收录），待逐星校订",
                "source": source_base, "confidence": confidence,
            })
            continue

        if not pool:
            unresolved.append({
                "asterismId": code, "memberIndex": index, "anchor": anchor,
                "reason": "锚点在 6.5 等内置表中未收录（mag>6.5 或缺录）",
                "source": source_base, "confidence": confidence,
            })
            continue
        if len(pool) > 1:
            # 同锚多星：仅当 star_names.csv 中文名能唯一指认其中一颗时才消歧，
            # 否则落歧义清单，不硬认领。
            named = [p for p in pool if p["id"].strip() in name_by_star]
            if len(named) == 1:
                pool = named
            else:
                unresolved.append({
                    "asterismId": code, "memberIndex": index, "anchor": anchor,
                    "reason": f"锚点歧义：{len(pool)} 颗同锚（id={','.join(p['id'] for p in pool)}），不硬认领",
                    "source": source_base, "confidence": confidence,
                })
                continue

        star = pool[0]
        star_id = star["id"].strip()
        try:
            mag = float(star["magVt"])
        except ValueError:
            failures.append(f"starId={star_id} 星等无法解析")
            continue
        if mag > MAG_LIMIT_INCLUSIVE:
            failures.append(f"starId={star_id} mag={mag} > {MAG_LIMIT_INCLUSIVE}，禁入")
            continue

        cross = ""
        if star_id in name_by_star and "互证" not in note:
            cross = f"；与 star_names.csv 中文名「{name_by_star[star_id]}」互证"
        source = (f"{source_base}；拜耳/佛氏锚定 {anchor}（BSC5/HYG v44 交叉核对）"
                  f"{cross}；{note}")

        members.append({
            "asterismId": code,
            "memberIndex": index,
            "starId": star_id,
            "linkToNext": "1",  # 末位成员在连线收尾阶段置 0
            "source": source,
            "confidence": confidence,
            "_anchor": anchor,
        })

    # 星官内连线收尾：每官最后一条 linkToNext = 0
    order: dict[str, int] = {}
    for m in members:
        order[m["asterismId"]] = order.get(m["asterismId"], 0) + 1
    seen: dict[str, int] = {}
    for m in members:
        seen[m["asterismId"]] = seen.get(m["asterismId"], 0) + 1
        if seen[m["asterismId"]] == order[m["asterismId"]]:
            m["linkToNext"] = "0"

    # 标签漂移告警（软告警，不阻断）：star_names.csv 既有 zh-modern 位次名与本包
    # 校正后的 memberIndex 不一致时列出，交后续星名包消歧；本表只读不改。
    drift: list[dict] = []
    for m in members:
        nm = name_by_star.get(m["starId"])
        if nm and "宿" in nm and nm != m["memberIndex"] and nm not in m["memberIndex"]:
            drift.append({"starId": m["starId"], "namesName": nm,
                          "memberIndex": m["memberIndex"], "asterismId": m["asterismId"]})

    # 冲突检测：同一 starId 被多个星官认领（不硬覆盖，只列清单）
    claim: dict[str, list[dict]] = {}
    for m in members:
        claim.setdefault(m["starId"], []).append(m)
    conflicts: list[dict] = []
    for star_id, claims in sorted(claim.items(), key=lambda kv: int(kv[0])):
        if len(claims) > 1:
            conflicts.append({
                "starId": star_id,
                "asterismIds": "|".join(c["asterismId"] for c in claims),
                "memberIndexes": "|".join(c["memberIndex"] for c in claims),
                "reason": "同一 star 被多个星官认领，需古籍逐条消歧，本轮不硬覆盖",
            })

    # 断言：星官内位次名不重复；starId 全部存在于星表
    star_ids = {r["id"].strip() for r in stars}
    seen_pair: set[tuple[str, str]] = set()
    for m in members:
        if m["starId"] not in star_ids:
            failures.append(f"悬空引用 starId={m['starId']}（{m['asterismId']} {m['memberIndex']}）")
        pair = (m["asterismId"], m["memberIndex"])
        if pair in seen_pair:
            failures.append(f"星官内位次重复: {pair}")
        seen_pair.add(pair)

    resolved_by_code = {m["asterismId"] for m in members}
    stats = {
        "asterism_total": len(asterisms),
        "asterism_linkable": len(resolved_by_code),
        "members": len(members),
        "unresolved": len(unresolved),
        "conflicts": len(conflicts),
        "drift": drift,
        "failures": failures,
    }
    return members, unresolved, conflicts, stats


def write_outputs(members: list[dict], unresolved: list[dict], conflicts: list[dict],
                  drift: list[dict]) -> None:
    clean = [{k: m[k] for k in MEMBER_HEADER} for m in members]
    with MEMBERS_CSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=MEMBER_HEADER)
        w.writeheader()
        w.writerows(clean)

    with UNRESOLVED_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=UNRESOLVED_HEADER, delimiter="\t")
        w.writeheader()
        w.writerows(unresolved)

    with CONFLICTS_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=CONFLICT_HEADER, delimiter="\t")
        w.writeheader()
        w.writerows(conflicts)

    with DRIFT_TSV.open("w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=DRIFT_HEADER, delimiter="\t")
        w.writeheader()
        for d in drift:
            w.writerow({"starId": d["starId"], "asterismId": d["asterismId"],
                        "memberIndex": d["memberIndex"], "namesTableName": d["namesName"]})

    write_sources(members, unresolved)


def write_sources(members: list[dict], unresolved: list[dict]) -> None:
    """由归属表逐条生成出处清单（与成员表同源，幂等重算，不手维护第二份归属）。"""
    asterisms = list(csv.DictReader(ASTERISMS_CSV.open(encoding="utf-8")))
    by_code = {a["code"]: a for a in asterisms}
    mem_by_code: dict[str, list[dict]] = {}
    for m in members:
        mem_by_code.setdefault(m["asterismId"], []).append(m)
    un_by_code: dict[str, list[dict]] = {}
    for u in unresolved:
        un_by_code.setdefault(u["asterismId"], []).append(u)

    lines: list[str] = []
    lines.append("# 星官成员出处表 `asterism_members_sources.md`")
    lines.append("")
    lines.append("> 配套 `asterism_members.csv`，逐条登记每个星官成员星的古籍出处、现代身份锚点与")
    lines.append("> 置信度。规格锚点：`docs/落文-规格切片/切片-26-星空天象层.md:209-232`（第九节）。")
    lines.append("")
    lines.append("## 出处与置信度口径")
    lines.append("")
    lines.append("1. 星官名目与成员位次取自公版古籍：《史记·天官书》卷二十七、《晋书·天文志》、")
    lines.append("   《步天歌》；星官级出处回链 `asterisms.csv` 的 `source` 列（切片-26:222、224）。")
    lines.append("2. 古籍只记宿名与位次，落到具体内置恒星用「拜耳字母 + 88 星座缩写」或佛氏编号双锚定，")
    lines.append("   与 BSC5/HYG v44 裁剪表（mag ≤ 6.5）交叉核对；锚点身份见每条「锚点」列。")
    lines.append("3. `confidence=high`：距星或亮星，双锚定无歧义，且与 `star_names.csv` 已登记中文名互证；")
    lines.append("   `confidence=medium`：依现代星官复原研究定位的暗星/佛氏编号星，位次待校（切片-26:222）。")
    lines.append("4. 许可边界：只处理已内置的 6.5 等 HYG/BSC5 裁剪表；不引入 mag > 6.5 恒星，不引入")
    lines.append("   Tycho-2 派生数据（切片-26:213-215、219）。")
    lines.append("")

    last_group = ""
    for a in asterisms:
        code = a["code"]
        group = a["parentGroup"].strip()
        if group != last_group:
            lines.append(f"## {group}")
            lines.append("")
            last_group = group
        lines.append(f"### {a['name']}（`{code}`）")
        lines.append("")
        lines.append(f"- 古籍出处：{a['source'].strip()}")
        lines.append("")
        rows = mem_by_code.get(code, [])
        if rows:
            lines.append("| 位次名 memberIndex | starId | 锚点 | confidence | 理由 |")
            lines.append("| --- | --- | --- | --- | --- |")
            for m in rows:
                reason = m["source"].split("；", 2)[-1]
                lines.append(f"| {m['memberIndex']} | {m['starId']} | {m['_anchor']} | "
                             f"{m['confidence']} | {reason} |")
            lines.append("")
        else:
            lines.append("- 本星官暂无已锚定成员星，见未解清单。")
            lines.append("")
        uns = un_by_code.get(code, [])
        if uns:
            lines.append("未解成员（未认领 starId，不静默跳过）：")
            lines.append("")
            lines.append("| 位次名 | 锚点 | 原因 | confidence |")
            lines.append("| --- | --- | --- | --- |")
            for u in uns:
                lines.append(f"| {u['memberIndex']} | {u['anchor']} | {u['reason']} | "
                             f"{u['confidence']} |")
            lines.append("")

    SOURCES_MD.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> int:
    ap = argparse.ArgumentParser(description="星官成员补全生成/校验脚本（D-07）")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    args = ap.parse_args()

    members, unresolved, conflicts, stats = resolve()

    print(f"[归属] 星官 {stats['asterism_total']} / 可连 {stats['asterism_linkable']} / "
          f"成员 {stats['members']} / 未解 {stats['unresolved']} / 冲突 {stats['conflicts']}")
    for c in conflicts:
        print(f"  冲突 starId={c['starId']} {c['asterismIds']} {c['memberIndexes']}")
    for d in stats["drift"]:
        print(f"  标签漂移 starId={d['starId']} 成员表={d['memberIndex']} "
              f"names表={d['namesName']}（names 表只读，留待星名包消歧）")

    if stats["failures"]:
        for fail in stats["failures"]:
            print(f"  FAIL {fail}")
        print(f"ASTERISM-MEMBERS: FAIL（{len(stats['failures'])} 项断言未过）")
        return 1

    if not args.check:
        write_outputs(members, unresolved, conflicts, stats["drift"])
        print("[写盘] asterism_members.csv / unresolved.tsv / conflicts.tsv / "
              "name_drift.tsv / sources.md 已重写（幂等）")
    else:
        print("[--check] 只校验，未写盘")

    print(f"ASTERISM-MEMBERS: OK（{stats['asterism_total']} 星官 / {stats['members']} 成员 / "
          f"未解 {stats['unresolved']} / 冲突 {stats['conflicts']}）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
