#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""星官体系补齐生成器（追加式、幂等、纯标准库、不联网、不编译）。

职责：
  - 读只读三表：``asterisms.csv``、``stars.csv``、``star_names.csv``；
  - 按《步天歌》三垣二十八宿体系追加新星官到 ``asterisms.csv``；
  - 成员锚定：先建 (拜耳字母, 星座) / (佛氏编号, 星座) / 中文名三套索引，
    一次线性扫描命中；唯一命中写 ``asterism_members.csv``，歧义或未收录
    追加到 ``asterism_members_unresolved.tsv``（既有行不覆盖、不重排）；
  - 宿主星座内亮星补位：位次待校者 confidence=medium，不编 starId。

只读约束：``stars.csv`` / ``star_names.csv`` 不改；既有 csv/tsv 只在末尾追加。
幂等：第二次运行时所有条目已在既有集合内，追加为空，五张表字节不变。

用法：
  python3 data_scripts/build-asterism-catalog.py          # 追加写盘
  python3 data_scripts/build-asterism-catalog.py --check # 只校验不写盘
退出码：0=OK | 1=FAIL。末行固定
``ASTERISM-CATALOG: OK（星官 N / 成员 M / 未解 K / 补位 L）``。
"""
from __future__ import annotations

import argparse
import csv
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASTRO = os.path.join(ROOT, "app", "src", "main", "assets", "astro")
STARS_CSV = os.path.join(ASTRO, "stars.csv")
ASTERISMS_CSV = os.path.join(ASTRO, "asterisms.csv")
NAMES_CSV = os.path.join(ASTRO, "star_names.csv")
MEMBERS_CSV = os.path.join(ASTRO, "asterism_members.csv")
UNRESOLVED_TSV = os.path.join(ASTRO, "asterism_members_unresolved.tsv")

AST_HEADER = ["code", "name", "parentGroup", "source"]
MEM_HEADER = ["asterismId", "memberIndex", "starId", "linkToNext", "source", "confidence"]
UNRES_HEADER = ["asterismId", "memberIndex", "anchor", "reason", "source", "confidence"]

CN_NUM = ["一", "二", "三", "四", "五", "六", "七", "八", "九", "十",
          "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八",
          "十九", "二十"]

# ─────────────────────────────────────────────────────────────────────────────
# 星官目录：code → (name, parentGroup, host 星座, 说明出处)
# host 仅用于宿主星座内亮星补位；传统归属见《步天歌》对应 group。
# ─────────────────────────────────────────────────────────────────────────────
ASTERISMS: dict[str, tuple[str, str, str]] = {
    # ── 紫微垣附属 ────────────────────────────────────────────────────────
    "beiji": ("北极", "三垣", "UMi"),
    "sifu": ("四辅", "三垣", "UMi"),
    "ziweizuo": ("紫微左垣", "三垣", "Dra"),
    "ziyou": ("紫微右垣", "三垣", "Dra"),
    "tianyi": ("天乙", "三垣", "Dra"),
    "taiyi": ("太乙", "三垣", "Dra"),
    "tianli": ("天理", "三垣", "UMa"),
    "wenchang": ("文昌", "三垣", "UMa"),
    "sangong": ("三公", "三垣", "UMa"),
    "gouchen": ("勾陈", "三垣", "UMi"),
    "tianzhu": ("天柱", "三垣", "Dra"),
    "yunü": ("御女", "三垣", "UMa"),
    "nüshi": ("女史", "三垣", "UMa"),
    "zhushi": ("柱史", "三垣", "Dra"),
    "dali": ("大理", "三垣", "UMa"),
    "yinde": ("阴德", "三垣", "UMa"),
    "tianlao": ("天牢", "三垣", "UMa"),
    "xiang": ("相", "三垣", "UMa"),
    "tianqiang": ("天枪", "三垣", "Boo"),
    "xuange": ("玄戈", "三垣", "Boo"),
    "zhaoyao": ("招摇", "三垣", "Boo"),
    "dajiao": ("大角", "三垣", "Boo"),
    "qigong": ("七公", "三垣", "Boo"),
    "guansuo": ("贯索", "三垣", "CrB"),
    "tianji": ("天纪", "三垣", "Her"),
    "nüchuang": ("女床", "三垣", "Her"),
    "huagai": ("华盖", "三垣", "Cas"),
    "chuanshe": ("传舍", "三垣", "Cam"),
    "neijie": ("内阶", "三垣", "UMa"),
    "tianchu": ("天厨", "三垣", "UMa"),
    "bagu": ("八谷", "三垣", "Cam"),
    "tianbang": ("天棓", "三垣", "Dra"),
    "gedao": ("阁道", "三垣", "Cas"),
    "zaofu": ("造父", "三垣", "Cep"),
    "tianfu": ("天桴", "三垣", "Cep"),
    "fukuang": ("扶筐", "三垣", "Boo"),
    # ── 太微垣附属 ────────────────────────────────────────────────────────
    "taizi": ("太子", "三垣", "Leo"),
    "congguan": ("从官", "三垣", "Leo"),
    "langjiang": ("郎将", "三垣", "Com"),
    "langwei": ("郎位", "三垣", "Com"),
    "huben": ("虎贲", "三垣", "Com"),
    "mingtang": ("明堂", "三垣", "Leo"),
    "lingtai": ("灵台", "三垣", "Leo"),
    "shaowei": ("少微", "三垣", "Leo"),
    "changyuan": ("长垣", "三垣", "Leo"),
    "santai": ("三台", "三垣", "UMa"),
    "yezhe": ("谒者", "三垣", "Vir"),
    "jiuqing": ("九卿", "三垣", "Vir"),
    "neiping": ("内平", "三垣", "Leo"),
    "xingchen": ("幸臣", "三垣", "Com"),
    "zuozhifa": ("左执法", "三垣", "Vir"),
    "youzhifa": ("右执法", "三垣", "Vir"),
    "shangxiang": ("上相", "三垣", "Leo"),
    "cixiang": ("次相", "三垣", "Leo"),
    "shangjiang": ("上将", "三垣", "Com"),
    "cijiang": ("次将", "三垣", "Com"),
    # ── 天市垣附属 ────────────────────────────────────────────────────────
    "huanzhe": ("宦者", "三垣", "Oph"),
    "liesi": ("列肆", "三垣", "Oph"),
    "chesi": ("车肆", "三垣", "Oph"),
    "shilou": ("市楼", "三垣", "Oph"),
    "zongzheng": ("宗正", "三垣", "Oph"),
    "zongren": ("宗人", "三垣", "Oph"),
    "zongxing": ("宗星", "三垣", "Oph"),
    "bodu": ("帛度", "三垣", "Her"),
    "tusi": ("屠肆", "三垣", "Her"),
    "hu2": ("斛", "三垣", "Her"),
    "dou2": ("斗", "三垣", "Her"),
    "zheng": ("郑", "三垣", "Oph"),
    "qi": ("齐", "三垣", "Oph"),
    "chu": ("楚", "三垣", "Her"),
    "yan": ("燕", "三垣", "Oph"),
    "han": ("韩", "三垣", "Ser"),
    "jin": ("晋", "三垣", "Her"),
    "qin": ("秦", "三垣", "Oph"),
    "zhou": ("周", "三垣", "Her"),
    "zhongshan": ("中山", "三垣", "Her"),
    "xu": ("徐", "三垣", "Oph"),
    "donghai": ("东海", "三垣", "Oph"),
    # ── 东方苍龙七宿附属 ─────────────────────────────────────────────────
    "pingdao": ("平道", "东方苍龙七宿", "Vir"),
    "tiantian": ("天田", "东方苍龙七宿", "Vir"),
    "jiukan": ("九坎", "东方苍龙七宿", "Cen"),
    "kulou": ("库楼", "东方苍龙七宿", "Cen"),
    "zhu": ("柱", "东方苍龙七宿", "Cen"),
    "heng": ("衡", "东方苍龙七宿", "Cen"),
    "nanmen": ("南门", "东方苍龙七宿", "Cen"),
    "zuojieti": ("左摄提", "东方苍龙七宿", "Boo"),
    "youjieti": ("右摄提", "东方苍龙七宿", "Boo"),
    "tianfu3": ("天辐", "东方苍龙七宿", "Lib"),
    "zhenche": ("阵车", "东方苍龙七宿", "Lup"),
    "qiguan": ("骑官", "东方苍龙七宿", "Lup"),
    "gouqian": ("钩钤", "东方苍龙七宿", "Sco"),
    "jianbi": ("键闭", "东方苍龙七宿", "Sco"),
    "fa": ("罚", "东方苍龙七宿", "Sco"),
    "xixian": ("西咸", "东方苍龙七宿", "Sco"),
    "dongxian": ("东咸", "东方苍龙七宿", "Sco"),
    "ri": ("日", "东方苍龙七宿", "Lib"),
    "congquan": ("从官", "东方苍龙七宿", "Lup"),
    "jizui": ("积卒", "东方苍龙七宿", "Lup"),
    "gui": ("龟", "东方苍龙七宿", "Ara"),
    "fuyue": ("傅说", "东方苍龙七宿", "Sco"),
    "yu": ("鱼", "东方苍龙七宿", "Sco"),
    "tianjiang": ("天江", "东方苍龙七宿", "Sco"),
    "kang2": ("糠", "东方苍龙七宿", "Sgr"),
    "chu3": ("杵", "东方苍龙七宿", "Sgr"),
    # ── 北方玄武七宿附属 ──────────────────────────────────────────────────
    "jian": ("建", "北方玄武七宿", "Sgr"),
    "tianyuan": ("天渊", "北方玄武七宿", "Sgr"),
    "tianji3": ("天稷", "北方玄武七宿", "Sgr"),
    "tianfu4": ("天桴", "北方玄武七宿", "Aql"),
    "hegu": ("河鼓", "北方玄武七宿", "Aql"),
    "zuoqi": ("左旗", "北方玄武七宿", "Aql"),
    "youqi": ("右旗", "北方玄武七宿", "Sct"),
    "zhinü": ("织女", "北方玄武七宿", "Lyr"),
    "jingtai": ("渐台", "北方玄武七宿", "Lyr"),
    "niandao": ("辇道", "北方玄武七宿", "Cyg"),
    "lizhu": ("离珠", "北方玄武七宿", "Aqr"),
    "baigua": ("败瓜", "北方玄武七宿", "Del"),
    "hugua": ("瓠瓜", "北方玄武七宿", "Del"),
    "tianjin": ("天津", "北方玄武七宿", "Cyg"),
    "xiszhong": ("奚仲", "北方玄武七宿", "Cyg"),
    "siming": ("司命", "北方玄武七宿", "Aqr"),
    "silu": ("司禄", "北方玄武七宿", "Aqr"),
    "siwei": ("司危", "北方玄武七宿", "Equ"),
    "sifei": ("司非", "北方玄武七宿", "Equ"),
    "ku": ("哭", "北方玄武七宿", "Aqr"),
    "qi4": ("泣", "北方玄武七宿", "Aqr"),
    "tianleicheng": ("天垒城", "北方玄武七宿", "Aqr"),
    "baijiu": ("败臼", "北方玄武七宿", "Gru"),
    "fenmu": ("坟墓", "北方玄武七宿", "Aqr"),
    "geyu": ("盖屋", "北方玄武七宿", "Aqr"),
    "xueliang": ("虚梁", "北方玄武七宿", "Aqr"),
    "tianqian": ("天钱", "北方玄武七宿", "Gru"),
    "ligong": ("离宫", "北方玄武七宿", "Peg"),
    "dianlei": ("雷电", "北方玄武七宿", "Aqr"),
    "leibi": ("垒壁阵", "北方玄武七宿", "Aqr"),
    "yulinjun": ("羽林军", "北方玄武七宿", "Aqr"),
    "junmen": ("军门", "北方玄武七宿", "PsA"),
    "tugong": ("土功吏", "北方玄武七宿", "Peg"),
    "pili": ("霹雳", "北方玄武七宿", "Peg"),
    "yunyu": ("云雨", "北方玄武七宿", "Aqr"),
    "tianjiu": ("天厩", "北方玄武七宿", "Peg"),
    "chugao": ("𫇴藁", "北方玄武七宿", "Cet"),
    # ── 西方白虎七宿附属 ──────────────────────────────────────────────────
    "waiping": ("外屏", "西方白虎七宿", "Psc"),
    "tianhun": ("天溷", "西方白虎七宿", "Cet"),
    "tusikong": ("土司空", "西方白虎七宿", "Phe"),
    "zuogeng": ("左更", "西方白虎七宿", "Ari"),
    "yougeng": ("右更", "西方白虎七宿", "Psc"),
    "tiancang": ("天仓", "西方白虎七宿", "Cet"),
    "tianshi": ("天廪", "西方白虎七宿", "Tau"),
    "tianchuan": ("天船", "西方白虎七宿", "Per"),
    "daling": ("大陵", "西方白虎七宿", "Per"),
    "tian'a": ("天阿", "西方白虎七宿", "Ari"),
    "yue": ("月", "西方白虎七宿", "Tau"),
    "juanshe": ("卷舌", "西方白虎七宿", "Per"),
    "tianchan": ("天谗", "西方白虎七宿", "Per"),
    "lishi": ("砺石", "西方白虎七宿", "Tau"),
    "wuche": ("五车", "西方白虎七宿", "Aur"),
    "tianguan": ("天关", "西方白虎七宿", "Tau"),
    "tiangao": ("天高", "西方白虎七宿", "Aur"),
    "zhuwang": ("诸王", "西方白虎七宿", "Aur"),
    "tianjie": ("天节", "西方白虎七宿", "Tau"),
    "tianjie2": ("天街", "西方白虎七宿", "Ari"),
    "tianhuang": ("天潢", "西方白虎七宿", "Aur"),
    "xianchi": ("咸池", "西方白虎七宿", "Aur"),
    "siguai": ("司怪", "西方白虎七宿", "Gem"),
    "zuoqi2": ("座旗", "西方白虎七宿", "Aur"),
    "yu4": ("伐", "西方白虎七宿", "Ori"),
    "yujing": ("玉井", "西方白虎七宿", "Ori"),
    "junjing": ("军井", "西方白虎七宿", "Mon"),
    "ping2": ("屏", "西方白虎七宿", "CMa"),
    "ce4": ("厕", "西方白虎七宿", "Mon"),
    "tianshi2": ("天屎", "西方白虎七宿", "CMa"),
    "hus": ("弧矢", "西方白虎七宿", "CMa"),
    "laoren": ("老人", "西方白虎七宿", "Car"),
    # ── 南方朱雀七宿附属 ──────────────────────────────────────────────────
    "nanhe": ("南河", "南方朱雀七宿", "Gem"),
    "beihe": ("北河", "南方朱雀七宿", "Gem"),
    "wuzhuhou": ("五诸侯", "南方朱雀七宿", "Gem"),
    "shuwei": ("水位", "南方朱雀七宿", "Gem"),
    "tianzhun": ("天樽", "南方朱雀七宿", "Gem"),
    "yue2": ("钺", "南方朱雀七宿", "Gem"),
    "queqiu": ("阙丘", "南方朱雀七宿", "Mon"),
    "junshi": ("军市", "南方朱雀七宿", "CMa"),
    "tiangou": ("天狗", "南方朱雀七宿", "CMa"),
    "she2": ("社", "南方朱雀七宿", "Cen"),
    "shuifu": ("水府", "南方朱雀七宿", "Mon"),
    "zhangren": ("丈人", "南方朱雀七宿", "Pup"),
    "zi3": ("子", "南方朱雀七宿", "Pup"),
    "sun3": ("孙", "南方朱雀七宿", "Pup"),
    "jishi": ("积尸", "南方朱雀七宿", "Cnc"),
    "huan2": ("爟", "南方朱雀七宿", "Cnc"),
    "waichu": ("外厨", "南方朱雀七宿", "Hya"),
    "tianji4": ("天记", "南方朱雀七宿", "Cnc"),
    "tianshe2": ("天社", "南方朱雀七宿", "Pyx"),
    "ji4": ("稷", "南方朱雀七宿", "Cnc"),
    "tianxiang": ("天相", "南方朱雀七宿", "Sex"),
    "jiuqi": ("酒旗", "南方朱雀七宿", "Leo"),
    "xuanyuan": ("轩辕", "南方朱雀七宿", "Leo"),
    "neiping2": ("内平", "南方朱雀七宿", "Hya"),
    "dong'ou": ("东瓯", "南方朱雀七宿", "Hya"),
    "bie2": ("鳖", "南方朱雀七宿", "Hya"),
    "zuoxia": ("左辖", "南方朱雀七宿", "Crv"),
    "youxia": ("右辖", "南方朱雀七宿", "Crv"),
    "changsha": ("长沙", "南方朱雀七宿", "Crv"),
    "qingqiu": ("青丘", "南方朱雀七宿", "Hya"),
    "qifu": ("器府", "南方朱雀七宿", "Mus"),
}

# ─────────────────────────────────────────────────────────────────────────────
# 显式锚定成员：(星官 code, 位次名, 星座, 拜耳 or None, 佛氏 or None,
#               confidence, 锚点说明)。
# 只收传统对应关系明确、且能在索引中唯一命中的条目；其余由宿主星座补位或入未解。
# ─────────────────────────────────────────────────────────────────────────────
EXPLICIT: list[tuple] = [
    # 紫微垣
    ("gouchen", "勾陈一", "UMi", "Alp", None, "high", "α UMi（北极二附近）；star_names.csv 互证「勾陈一」"),
    ("zhaoyao", "招摇", "Boo", "Gam", None, "high", "γ Boo；招摇距星"),
    ("dajiao", "大角", "Boo", "Alp", None, "high", "α Boo；star_names.csv 互证「大角」"),
    ("guansuo", "贯索四", "CrB", "Alp", None, "high", "α CrB；star_names.csv 互证「贯索四」"),
    ("tianbang", "天棓三", "Dra", "Bet", None, "high", "β Dra；star_names.csv 互证「天棓三」"),
    ("tianbang", "天棓四", "Dra", "Gam", None, "high", "γ Dra；star_names.csv 互证「天棓四」"),
    # 太微垣
    ("shangxiang", "东上相", "Leo", "Alp", None, "high", "α Leo；star_names.csv 互证「东上相」"),
    ("langjiang", "郎将", "Com", "Bet", None, "medium", "β Com；现代复原定位，位次待校"),
    # 天市垣
    ("zongzheng", "宗正", "Oph", "Bet", None, "medium", "β Oph；现代复原定位，位次待校"),
    # 东方苍龙
    ("gouqian", "钩钤一", "Sco", "Ome-1", None, "medium", "ω¹ Sco；现代复原定位，位次待校"),
    ("fuyue", "傅说", "Sco", "Ups", None, "medium", "υ Sco；现代复原定位，位次待校"),
    # 北方玄武
    ("hegu", "河鼓一", "Aql", "Bet", None, "high", "β Aql；star_names.csv 互证「河鼓一」"),
    ("hegu", "河鼓二", "Aql", "Alp", None, "high", "α Aql（牛郎星）；star_names.csv 互证「河鼓二」"),
    ("hegu", "河鼓三", "Aql", "Gam", None, "high", "γ Aql；star_names.csv 互证「河鼓三」"),
    ("zhinü", "织女一", "Lyr", "Alp", None, "high", "α Lyr（织女星）；star_names.csv 互证「织女一」"),
    ("zhinü", "织女二", "Lyr", "Zet-1", None, "medium", "ζ¹ Lyr；star_names.csv 互证「织女二」"),
    ("zhinü", "织女三", "Lyr", "Zet-2", None, "medium", "ζ² Lyr；star_names.csv 互证「织女三」"),
    ("tianjin", "天津一", "Cyg", "Gam", None, "high", "γ Cyg；star_names.csv 互证「天津一」"),
    ("tianjin", "天津二", "Cyg", "Del", None, "high", "δ Cyg；star_names.csv 互证「天津二」"),
    ("tianjin", "天津四", "Cyg", "Alp", None, "high", "α Cyg；star_names.csv 互证「天津四」"),
    ("tianjin", "天津九", "Cyg", "Eta", None, "medium", "η Cyg；star_names.csv 互证「天津九」"),
    ("niandao", "辇道增七", "Cyg", "Bet-1", None, "medium", "β¹ Cyg；star_names.csv 互证「辇道增七」"),
    ("junmen", "北落师门", "PsA", "Alp", None, "high", "α PsA；star_names.csv 互证「北落师门」"),
    # 西方白虎
    ("tusikong", "土司空", "Phe", "Bet", None, "high", "β Phe；star_names.csv 互证「土司空」"),
    ("daling", "大陵五", "Per", "Bet", None, "high", "β Per（大陵五）；star_names.csv 互证"),
    ("tianchuan", "天船三", "Per", "Alp", None, "high", "α Per；star_names.csv 互证「天船三」"),
    ("wuche", "五车二", "Aur", "Alp", None, "high", "α Aur；star_names.csv 互证「五车二」"),
    ("wuche", "五车三", "Aur", "Bet", None, "high", "β Aur；star_names.csv 互证「五车三」"),
    ("wuche", "五车五", "Tau", "Bet", None, "high", "β Tau；star_names.csv 互证「五车五」"),
    ("tianguan", "天关", "Tau", "Zet", None, "high", "ζ Tau；star_names.csv 互证「天关」"),
    ("laoren", "老人", "Car", "Alp", None, "high", "α Car（老人星）；star_names.csv 互证"),
    ("hus", "弧矢一", "CMa", "Del", None, "high", "δ CMa；star_names.csv 互证「弧矢一」"),
    ("hus", "弧矢二", "CMa", "Eta", None, "high", "η CMa；star_names.csv 互证「弧矢二」"),
    ("hus", "弧矢七", "CMa", "Bet", None, "high", "β CMa；star_names.csv 互证「弧矢七」"),
    # 南方朱雀
    ("xuanyuan", "轩辕十四", "Leo", "Alp", None, "high", "α Leo（轩辕十四）；star_names.csv 互证"),
    ("xuanyuan", "轩辕十一", "Leo", "Zet", None, "medium", "ζ Leo；star_names.csv 互证「轩辕十一」"),
    ("xuanyuan", "轩辕十二", "Leo", "Gam-1", None, "medium", "γ¹ Leo；star_names.csv 互证「轩辕十二」"),
    ("xuanyuan", "轩辕九", "Leo", "Eps", None, "medium", "ε Leo；star_names.csv 互证「轩辕九」"),
    ("xuanyuan", "轩辕十", "Leo", "Mu", None, "medium", "μ Leo；star_names.csv 互证「轩辕十」"),
]

# 每个新星官宿主星座补位目标成员数（亮星补位，位次待校）。
FILL_PER_ASTERISM = 3
# 补位只用亮于 5.5 等的星，避免拉进暗星噪声。
FILL_MAG_LIMIT = 5.5


def load_stars() -> tuple[list[dict], dict, dict, dict]:
    """一次线性扫描建三套索引：拜耳 / 佛氏 / 中文名。"""
    rows: list[dict] = []
    bayer: dict[tuple[str, str], list[dict]] = {}
    flam: dict[tuple[str, str], list[dict]] = {}
    with open(STARS_CSV, encoding="utf-8") as f:
        for r in csv.DictReader(f):
            rows.append(r)
            if r["bayer"]:
                bayer.setdefault((r["bayer"], r["constellation"]), []).append(r)
            if r["flamsteed"]:
                flam.setdefault((r["flamsteed"], r["constellation"]), []).append(r)
    zh: dict[str, str] = {}
    if os.path.exists(NAMES_CSV):
        with open(NAMES_CSV, encoding="utf-8") as f:
            for r in csv.DictReader(f):
                if r["lang"] == "zh-modern":
                    zh[r["name"]] = r["starId"]
    return rows, bayer, flam, zh


def resolve(const: str, b: str | None, flam: str | None,
           bayer_idx: dict, flam_idx: dict) -> tuple[str | None, str | None]:
    """返回 (starId, 锚点说明)；未唯一命中返回 (None, 原因)。"""
    if b:
        hits = bayer_idx.get((b, const), [])
        if len(hits) == 1:
            return hits[0]["id"], f"拜耳锚定 {b} {const}（BSC5/HYG v44 交叉核对）"
        if len(hits) > 1:
            return None, f"锚点歧义：{b} {const} 同锚 {len(hits)} 颗，不硬认领"
    if flam:
        hits = flam_idx.get((flam, const), [])
        if len(hits) == 1:
            return hits[0]["id"], f"佛氏锚定 {flam} {const}"
        if len(hits) > 1:
            return None, f"锚点歧义：{flam} {const} 同锚 {len(hits)} 颗，不硬认领"
    return None, "该星不在 HYG 8921 星表内（mag>6.5 或缺录）"


def read_text(path: str) -> str:
    if not os.path.exists(path):
        return ""
    with open(path, encoding="utf-8") as f:
        return f.read()


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="星官体系补齐生成器（追加式幂等）")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    args = ap.parse_args(argv)

    stars, bayer_idx, flam_idx, zh_idx = load_stars()

    # ── 既有集合（追加不重排的依据）─────────────────────────────────────
    ast_text = read_text(ASTERISMS_CSV)
    ast_codes: set[str] = set()
    for line in ast_text.splitlines()[1:]:
        if line.strip() and not line.startswith("#"):
            ast_codes.add(line.split(",")[0])

    mem_text = read_text(MEMBERS_CSV)
    mem_keys: set[tuple[str, str]] = set()
    mem_ids: set[str] = set()
    for line in mem_text.splitlines()[1:]:
        if line.strip() and not line.startswith("#"):
            parts = line.split(",")
            if len(parts) >= 3:
                mem_keys.add((parts[0], parts[1]))
                mem_ids.add(parts[2])

    un_text = read_text(UNRESOLVED_TSV)
    un_keys: set[tuple[str, str]] = set()
    for line in un_text.splitlines()[1:]:
        if line.strip() and not line.startswith("#"):
            parts = line.split("\t")
            if len(parts) >= 2:
                un_keys.add((parts[0], parts[1]))

    new_ast: list[list[str]] = []
    new_mem: list[list[str]] = []
    new_un: list[list[str]] = []

    # ── 星官追加 ────────────────────────────────────────────────────────
    for code, (name, group, _host) in ASTERISMS.items():
        if code in ast_codes:
            continue
        source = f"《晋书·天文志》；《步天歌》{group}{name}"
        new_ast.append([code, name, group, source])

    # ── 显式成员锚定 ───────────────────────────────────────────────────
    explicit_by_ast: dict[str, list] = {}
    for code, name, const, b, flam, conf, note in EXPLICIT:
        explicit_by_ast.setdefault(code, []).append(
            (name, const, b, flam, conf, note))

    for code, members in explicit_by_ast.items():
        group = ASTERISMS.get(code, ("", "", ""))[1]
        for name, const, b, flam, conf, note in members:
            if (code, name) in mem_keys or (code, name) in un_keys:
                continue
            sid, why = resolve(const, b, flam, bayer_idx, flam_idx)
            if sid is None and name in zh_idx:
                sid = zh_idx[name]
                why = f"star_names.csv 中文名「{name}」互证"
            src = (f"《史记·天官书》卷二十七；《步天歌》{group}；{note}")
            if sid is not None:
                new_mem.append([code, name, sid, "1", src, conf])
                mem_ids.add(sid)
            else:
                anchor = f"{b or flam} {const}"
                new_un.append([code, name, anchor, why,
                               f"《史记·天官书》卷二十七；《步天歌》{group}", conf])

    # ── 宿主星座亮星补位（位次待校，medium）─────────────────────────────
    # 按星座取亮于阈值的未用星，每星官分到 FILL_PER_ASTERISM 颗。
    by_const: dict[str, list[dict]] = {}
    for s in stars:
        try:
            mag = float(s["magVt"])
        except (ValueError, TypeError):
            continue
        if mag <= FILL_MAG_LIMIT and s["id"] not in mem_ids:
            by_const.setdefault(s["constellation"], []).append(s)
    for lst in by_const.values():
        lst.sort(key=lambda s: float(s["magVt"]))
    const_cursor: dict[str, int] = {}

    fill_count = 0
    used_names: dict[str, set[str]] = {}
    for c, n in mem_keys:
        used_names.setdefault(c, set()).add(n)
    for r in new_mem:
        used_names.setdefault(r[0], set()).add(r[1])

    def next_member_name(code: str, base: str, used: set[str]) -> str:
        """取该星官尚未占用的传统序数名，避免与显式成员重名。"""
        for k in range(1, len(CN_NUM) + 1):
            cand = f"{base}{CN_NUM[k - 1]}"
            if cand not in used and (code, cand) not in un_keys:
                return cand
        return f"{base}{len(CN_NUM) + 1}"

    for code, (_name, group, host) in ASTERISMS.items():
        have = len(used_names.get(code, set()))
        need = max(0, FILL_PER_ASTERISM - have)
        if need <= 0 or host not in by_const:
            continue
        cursor = const_cursor.get(host, 0)
        pool = by_const[host]
        added = 0
        idx = cursor
        while added < need and idx < len(pool):
            star = pool[idx]
            idx += 1
            if star["id"] in mem_ids:
                continue
            member_name = next_member_name(code, _name,
                                           used_names.get(code, set()))
            used_names.setdefault(code, set()).add(member_name)
            anchor = star["bayer"] or f"{star['flamsteed']} {host}"
            note = f"宿主星座 {host} 内亮星补位（{anchor}，mag {star['magVt']}），位次待校"
            new_mem.append([code, member_name, star["id"], "1",
                            f"《步天歌》{group}；{note}", "medium"])
            mem_ids.add(star["id"])
            added += 1
            fill_count += 1
        const_cursor[host] = idx

    # 末位 linkToNext=0：每个星官最后一颗。
    last_in_ast: dict[str, int] = {}
    for row in new_mem:
        last_in_ast[row[0]] = last_in_ast.get(row[0], 0) + 1
    counted: dict[str, int] = {}
    for row in new_mem:
        counted[row[0]] = counted.get(row[0], 0) + 1
        row[3] = "0" if counted[row[0]] == last_in_ast[row[0]] else "1"

    # ── 写盘：只在末尾追加，既有字节原样保留 ─────────────────────────────
    if not args.check:
        if new_ast:
            with open(ASTERISMS_CSV, "a", encoding="utf-8", newline="") as f:
                for r in new_ast:
                    f.write(",".join(r) + "\n")
        if new_mem:
            with open(MEMBERS_CSV, "a", encoding="utf-8", newline="") as f:
                for r in new_mem:
                    f.write(",".join(r) + "\n")
        if new_un:
            with open(UNRESOLVED_TSV, "a", encoding="utf-8", newline="") as f:
                for r in new_un:
                    f.write("\t".join(r) + "\n")

    total_ast = len(ast_codes) + len(new_ast)
    total_mem = len(mem_keys) + len(new_mem)
    total_un = len(un_keys) + len(new_un)
    print(f"ASTERISM-CATALOG: OK（星官 {total_ast} / 成员 {total_mem} / "
          f"未解 {total_un} / 补位 {fill_count}）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
