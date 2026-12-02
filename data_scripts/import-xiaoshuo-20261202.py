#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""集藏·小说（明清小说与笔记小说）入库（2026-12-02 单）。

职责（对应 docs/数据-小说入库-20261202.md）：
- 从殆知阁 sparse 克隆的 git 对象树逐字取 blob（``git cat-file blob HEAD:<路径>``），
  落盘 ``app/src/main/assets/books/``；落盘后按 git blob 对象口径复算 sha1 与树记录比对
  （blob id = sha1("blob <size>\\0" + content)，与 ``git hash-object -t blob --stdin`` 同算法）。
- 体量闸门：先统计候选总字节；>250MB 时按字节升序先入前 200 部，余下记入 manifest
  ``next_batch`` 与报告「下一单续」；≤250MB 全量入。
- 体检：UTF-8 严格解码、非空行数、字节/字/行、sha256；回目/卷次首末条原样抽样。
- 登记：幂等重建 ``_catalog.tsv``（剔除本单上一轮写入的行后重追），续 SOURCES.md 第十五节，
  并把 ``build-books.py`` 的 ``EXPECTED_TOTAL`` 改为磁盘实测总数。

幂等：连跑两次，catalog / SOURCES / 批次 manifest 字节不变（取件时刻写死，不取当前时刻）。
只读约束：不跑 ``data-manifest.py --update``；不改既有 506 部、不改 .kt、不碰 lexicon 目录、
不动四库别集（另单）。
"""
import hashlib
import json
import os
import re
import subprocess
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CATALOG = os.path.join(BOOKS, "_catalog.tsv")
SOURCES = os.path.join(BOOKS, "SOURCES.md")
BUILD_PY = os.path.join(REPO_ROOT, "data_scripts", "build-books.py")
MANIFEST = os.path.join(REPO_ROOT, "data_scripts", "_cache",
                        "xiaoshuo-import-20261202.json")

SOURCE_URL = "https://github.com/garychowcmu/daizhigev20"
EDITION = "殆知阁古代文献库快照 20261202·公版古籍整理本"
LICENSE = "公版（汉文古籍/古典小说，作者与注家卒年超期）"
FETCH_TS = "2026-12-03 CST"  # 写死取件时刻，保证两次跑产物字节一致
DIR = "集藏/小说"
BATCH_MARKER = DIR + "/"
SECTION = "## 十五、小说"
# 体量闸门：单批入库语料字节上限；超出则先小后大入前 200 部，余者下一单续。
BYTES_CAP = 250 * 1024 * 1024
COUNT_CAP = 200
COLUMNS = ["file", "bytes", "chars", "lines", "sha256", "title",
           "author", "底本(版本)", "许可", "来源", "status"]

# 作者按书内题署与传统署名抽定；题署不明者记「旧题佚名」，现代辑本括注整理层。
# 仅录文本线索稳定、学界公论无争议者；其余交机械抽取或记待核，不凭印象补。
AUTHOR_MAP = {
    "集藏/小说/一层楼.txt": ("清佚名", "待核"),
    "集藏/小说/一枕奇.txt": ("清佚名", "待核"),
    "集藏/小说/七真因果传.txt": ("清佚名", "待核"),
    "集藏/小说/万花楼.txt": ("清佚名", "待核"),
    "集藏/小说/万锦情林.txt": ("明佚名辑", "待核"),
    "集藏/小说/三国志通俗演义嘉靖壬午本.txt": ("明罗贯中", "已核"),
    "集藏/小说/三宝太监西洋记.txt": ("明罗懋登", "已核"),
    "集藏/小说/三教偶拈.txt": ("明佚名辑", "待核"),
    "集藏/小说/三春梦.txt": ("清佚名", "待核"),
    "集藏/小说/三续金瓶梅.txt": ("清佚名", "待核"),
    "集藏/小说/三遂平妖传.txt": ("明罗贯中", "已核"),
    "集藏/小说/世无匹.txt": ("清佚名", "待核"),
    "集藏/小说/东度记.txt": ("明佚名", "待核"),
    "集藏/小说/两交婚小传.txt": ("清佚名", "待核"),
    "集藏/小说/九云记.txt": ("朝鲜佚名（汉文小说）", "待核"),
    "集藏/小说/九命奇冤.txt": ("清吴趼人", "已核"),
    "集藏/小说/九尾狐.txt": ("清佚名", "待核"),
    "集藏/小说/九尾龟.txt": ("清漱六山房（张春帆）", "待核"),
    "集藏/小说/乾隆休妻.txt": ("清佚名", "待核"),
    "集藏/小说/乾隆游江南.txt": ("清佚名", "待核"),
    "集藏/小说/争春园.txt": ("清佚名", "待核"),
    "集藏/小说/二刻醒世恒言.txt": ("明佚名", "待核"),
    "集藏/小说/二十年目睹之怪现状.txt": ("清吴趼人", "已核"),
    "集藏/小说/二度梅全传.txt": ("清佚名", "待核"),
    "集藏/小说/于少保萃忠全传.txt": ("明佚名", "待核"),
    "集藏/小说/云仙笑.txt": ("明佚名辑", "待核"),
    "集藏/小说/五美缘.txt": ("清佚名", "待核"),
    "集藏/小说/五色石.txt": ("清佚名", "待核"),
    "集藏/小说/京华碧血录.txt": ("近人林纾", "待核"),
    "集藏/小说/人海潮.txt": ("近人佚名", "待核"),
    "集藏/小说/仇史.txt": ("近人佚名", "待核"),
    "集藏/小说/今古奇观.txt": ("明佚名辑（抱瓮老人）", "待核"),
    "集藏/小说/仙侠五花剑.txt": ("佚名", "待核"),
    "集藏/小说/仙卜奇缘.txt": ("清佚名", "待核"),
    "集藏/小说/何典.txt": ("清张南庄", "已核"),
    "集藏/小说/侠义英雄传.txt": ("近人佚名", "待核"),
    "集藏/小说/俗话倾谈.txt": ("清佚名", "待核"),
    "集藏/小说/儒林外史.txt": ("清吴敬梓", "已核"),
    "集藏/小说/八仙得道.txt": ("清佚名", "待核"),
    "集藏/小说/八洞天.txt": ("清佚名", "待核"),
    "集藏/小说/八美图.txt": ("清佚名", "待核"),
    "集藏/小说/八贤传.txt": ("清佚名", "待核"),
    "集藏/小说/六月霜.txt": ("近人佚名", "待核"),
    "集藏/小说/兰闺恨.txt": ("近人佚名", "待核"),
    "集藏/小说/再生缘.txt": ("清陈端生", "已核"),
    "集藏/小说/冷眼观.txt": ("清佚名", "待核"),
    "集藏/小说/凤凰池.txt": ("清佚名", "待核"),
    "集藏/小说/刘生觅莲记.txt": ("明佚名", "待核"),
    "集藏/小说/前明正德白牡丹.txt": ("清佚名", "待核"),
    "集藏/小说/剑侠传.txt": ("明佚名辑", "待核"),
    "集藏/小说/剑侠奇中奇全传.txt": ("清佚名", "待核"),
    "集藏/小说/剖心记.txt": ("近人佚名", "待核"),
    "集藏/小说/劫余灰.txt": ("清吴趼人", "已核"),
    "集藏/小说/医界镜.txt": ("近人佚名", "待核"),
    "集藏/小说/十二楼.txt": ("清李渔", "已核"),
    "集藏/小说/十尾龟.txt": ("清佚名", "待核"),
    "集藏/小说/升仙传.txt": ("清佚名", "待核"),
    "集藏/小说/南朝金粉录.txt": ("近人佚名", "待核"),
    "集藏/小说/历代兴衰演义.txt": ("清佚名", "待核"),
    "集藏/小说/双凤奇缘.txt": ("清佚名", "待核"),
    "集藏/小说/双和欢.txt": ("清佚名", "待核"),
    "集藏/小说/双龙传.txt": ("清佚名", "待核"),
    "集藏/小说/发财秘诀.txt": ("清吴趼人", "已核"),
    "集藏/小说/古戍寒笳记.txt": ("近人佚名", "待核"),
    "集藏/小说/合浦珠.txt": ("清佚名", "待核"),
    "集藏/小说/合锦回文传.txt": ("清佚名（题笠翁）", "待核"),
    "集藏/小说/同治嫖院.txt": ("清佚名", "待核"),
    "集藏/小说/后宋慈云走国全传.txt": ("清佚名", "待核"),
    "集藏/小说/后官场现形记.txt": ("清佚名", "待核"),
    "集藏/小说/后水浒传.txt": ("清陈忱", "已核"),
    "集藏/小说/后红楼梦.txt": ("清佚名", "待核"),
    "集藏/小说/后西游记.txt": ("清佚名", "待核"),
    "集藏/小说/听月楼.txt": ("清佚名", "待核"),
    "集藏/小说/吴江雪.txt": ("清佚名", "待核"),
    "集藏/小说/唐三藏西游厄释传.txt": ("明佚名", "待核"),
    "集藏/小说/唐代宫廷艳史.txt": ("近人佚名", "待核"),
    "集藏/小说/唐钟馗全传.txt": ("明佚名", "待核"),
    "集藏/小说/商界现形记.txt": ("佚名", "待核"),
    "集藏/小说/善恶图全传.txt": ("清佚名", "待核"),
    "集藏/小说/四巧说.txt": ("清佚名辑", "待核"),
    "集藏/小说/四游记.txt": ("明佚名辑", "待核"),
    "集藏/小说/回天绮谈.txt": ("近人佚名", "待核"),
    "集藏/小说/夏商野史.txt": ("明佚名", "待核"),
    "集藏/小说/大明奇侠传.txt": ("清佚名", "待核"),
    "集藏/小说/大明正德游江南.txt": ("清佚名", "待核"),
    "集藏/小说/大汉三合明珠宝剑全传.txt": ("清佚名", "待核"),
    "集藏/小说/女聊斋志异.txt": ("佚名辑", "待核"),
    "集藏/小说/天凑巧.txt": ("明佚名", "待核"),
    "集藏/小说/天女散花.txt": ("近人佚名", "待核"),
    "集藏/小说/天妃娘妈传.txt": ("明佚名", "待核"),
    "集藏/小说/天豹图.txt": ("清佚名", "待核"),
    "集藏/小说/女仙外史.txt": ("清吕熊", "已核"),
    "集藏/小说/女娲石.txt": ("近人佚名", "待核"),
    "集藏/小说/女开科传.txt": ("明佚名", "待核"),
    "集藏/小说/女界鬼域记.txt": ("近人佚名", "待核"),
    "集藏/小说/好逑传.txt": ("清名教中人", "已核"),
    "集藏/小说/如此京华.txt": ("近人佚名", "待核"),
    "集藏/小说/妆钿铲传.txt": ("清佚名", "待核"),
    "集藏/小说/妖狐艳史.txt": ("清佚名", "待核"),
    "集藏/小说/姑妄言.txt": ("清佚名", "待核"),
    "集藏/小说/娱目醒心编.txt": ("清佚名", "待核"),
    "集藏/小说/婆罗岸全传.txt": ("清佚名", "待核"),
    "集藏/小说/媚史.txt": ("明佚名", "待核"),
    "集藏/小说/孝感天.txt": ("清佚名", "待核"),
    "集藏/小说/孤山再梦.txt": ("清佚名", "待核"),
    "集藏/小说/孽海花.txt": ("清曾朴", "已核"),
    "集藏/小说/守宫砂.txt": ("清佚名", "待核"),
    "集藏/小说/宋公明排九宫八卦阵.txt": ("元佚名", "待核"),
    "集藏/小说/宋太祖三下南唐.txt": ("清佚名", "待核"),
    "集藏/小说/官场现行记.txt": ("清李宝嘉", "已核"),
    "集藏/小说/定情人.txt": ("清佚名", "待核"),
    "集藏/小说/定鼎奇闻.txt": ("明佚名", "待核"),
    "集藏/小说/宛如约.txt": ("清佚名", "待核"),
    "集藏/小说/宦海升沉录.txt": ("近人佚名", "待核"),
    "集藏/小说/宦海钟.txt": ("近人佚名", "待核"),
    "集藏/小说/富翁醒世录.txt": ("清佚名", "待核"),
    "集藏/小说/寻芳雅集.txt": ("明佚名", "待核"),
    "集藏/小说/山水情.txt": ("清佚名", "待核"),
    "集藏/小说/岭南逸史.txt": ("清佚名", "待核"),
    "集藏/小说/巧冤家.txt": ("清佚名", "待核"),
    "集藏/小说/巧联珠.txt": ("清佚名", "待核"),
    "集藏/小说/市声.txt": ("近人佚名", "待核"),
    "集藏/小说/希夷梦海国春秋.txt": ("清佚名", "待核"),
    "集藏/小说/常言道.txt": ("清佚名", "待核"),
    "集藏/小说/平山冷燕.txt": ("清荻岸散人", "已核"),
    "集藏/小说/平金川.txt": ("清佚名", "待核"),
    "集藏/小说/幻中游.txt": ("清佚名", "待核"),
    "集藏/小说/康熙侠义传.txt": ("清佚名", "待核"),
    "集藏/小说/廿载繁华梦.txt": ("清吴趼人", "已核"),
    "集藏/小说/引凤萧.txt": ("清佚名", "待核"),
    "集藏/小说/张文祥刺马案.txt": ("近人佚名", "待核"),
    "集藏/小说/归莲梦.txt": ("清佚名", "待核"),
    "集藏/小说/快士传.txt": ("清佚名", "待核"),
    "集藏/小说/快心编传奇三集.txt": ("清天花藏主人", "待核"),
    "集藏/小说/快心编传奇二集.txt": ("清天花藏主人", "待核"),
    "集藏/小说/快心编传奇初集.txt": ("清天花藏主人", "待核"),
    "集藏/小说/恨海.txt": ("清吴趼人", "已核"),
    "集藏/小说/情变.txt": ("清吴趼人", "已核"),
    "集藏/小说/情梦柝.txt": ("清佚名", "待核"),
    "集藏/小说/情楼迷史霞笺记.txt": ("清佚名", "待核"),
    "集藏/小说/戏中戏.txt": ("佚名", "待核"),
    "集藏/小说/戏蛾记.txt": ("佚名", "待核"),
    "集藏/小说/扫迷帚.txt": ("清佚名", "待核"),
    "集藏/小说/扫魅敦伦东度记.txt": ("明佚名", "待核"),
    "集藏/小说/斩鬼传.txt": ("清刘璋", "已核"),
    "集藏/小说/断鸿零雁记.txt": ("近人苏曼殊", "已核"),
    "集藏/小说/斯文变相.txt": ("近人佚名", "待核"),
    "集藏/小说/新世鸿勋.txt": ("清佚名", "待核"),
    "集藏/小说/新水浒.txt": ("明佚名", "待核"),
    "集藏/小说/新石头记.txt": ("清吴趼人", "已核"),
    "集藏/小说/新纪元.txt": ("近人佚名", "待核"),
    "集藏/小说/新茶花.txt": ("近人佚名", "待核"),
    "集藏/小说/新西游记.txt": ("近人佚名", "待核"),
    "集藏/小说/新镌绣像麴头陀济颠全传.txt": ("清佚名", "待核"),
    "集藏/小说/无声戏.txt": ("清李渔", "已核"),
    "集藏/小说/无耻奴.txt": ("清佚名", "待核"),
    "集藏/小说/明代宫闱史.txt": ("近人佚名", "待核"),
    "集藏/小说/明月台.txt": ("清佚名", "待核"),
    "集藏/小说/明珠缘.txt": ("明佚名", "待核"),
    "集藏/小说/春秋配.txt": ("清佚名", "待核"),
    "集藏/小说/春阿氏谋夫案.txt": ("近人佚名", "待核"),
    "集藏/小说/最近官场秘密史.txt": ("近人佚名", "待核"),
    "集藏/小说/木兰奇女传.txt": ("清佚名", "待核"),
    "集藏/小说/杀子报.txt": ("清佚名", "待核"),
    "集藏/小说/杨乃武与小白菜.txt": ("近人佚名", "待核"),
    "集藏/小说/枕上晨钟.txt": ("清佚名", "待核"),
    "集藏/小说/林公案.txt": ("清佚名", "待核"),
    "集藏/小说/林兰香.txt": ("清佚名", "待核"),
    "集藏/小说/林黛玉笔记.txt": ("近人佚名", "待核"),
    "集藏/小说/柳非烟.txt": ("近人佚名", "待核"),
    "集藏/小说/桃花女阴阳斗传.txt": ("清佚名", "待核"),
    "集藏/小说/案中冤案.txt": ("佚名", "待核"),
    "集藏/小说/梁山五虎大劫牢.txt": ("元佚名", "待核"),
    "集藏/小说/梅兰佳话.txt": ("清佚名", "待核"),
    "集藏/小说/梦中缘.txt": ("清佚名", "待核"),
    "集藏/小说/梼杌萃编.txt": ("清佚名", "待核"),
    "集藏/小说/梼杌闲评.txt": ("明佚名（题李清）", "待核"),
    "集藏/小说/歇浦潮.txt": ("近人佚名", "待核"),
    "集藏/小说/武则天四大奇案.txt": ("清佚名", "待核"),
    "集藏/小说/武则天外史.txt": ("近人佚名", "待核"),
    "集藏/小说/歧路灯.txt": ("清李绿园", "已核"),
    "集藏/小说/残水浒.txt": ("近人程善之", "待核"),
    "集藏/小说/比目鱼.txt": ("清佚名", "待核"),
    "集藏/小说/水浒传.txt": ("元施耐庵（罗贯中编次一说）", "已核"),
    "集藏/小说/水浒古本.txt": ("元施耐庵", "已核"),
    "集藏/小说/水浒后传.txt": ("清陈忱", "已核"),
    "集藏/小说/水浒新传.txt": ("近人佚名", "待核"),
    "集藏/小说/水石缘.txt": ("清佚名", "待核"),
    "集藏/小说/永庆升平前传.txt": ("清佚名", "待核"),
    "集藏/小说/永庆升平后传.txt": ("清佚名", "待核"),
    "集藏/小说/汉代宫廷艳史.txt": ("近人佚名", "待核"),
    "集藏/小说/江湖奇侠传.txt": ("近人平江不肖生", "待核"),
    "集藏/小说/泣红亭.txt": ("清佚名", "待核"),
    "集藏/小说/泪珠缘.txt": ("清陈蝶仙", "待核"),
    "集藏/小说/活地狱.txt": ("清李宝嘉", "已核"),
    "集藏/小说/济公全传.txt": ("清佚名", "待核"),
    "集藏/小说/济颠大师醉菩提全传.txt": ("清佚名", "待核"),
    "集藏/小说/浓情快史.txt": ("清佚名", "待核"),
    "集藏/小说/海上尘天影.txt": ("近人佚名", "待核"),
    "集藏/小说/海上花魅影.txt": ("近人佚名", "待核"),
    "集藏/小说/海上魂.txt": ("近人佚名", "待核"),
    "集藏/小说/海外扶余.txt": ("近人佚名", "待核"),
    "集藏/小说/海游记.txt": ("明佚名", "待核"),
    "集藏/小说/海角遗编.txt": ("清佚名", "待核"),
    "集藏/小说/淞隐漫录.txt": ("清王韬", "已核"),
    "集藏/小说/清代宫廷艳史.txt": ("近人佚名", "待核"),
    "集藏/小说/炎凉岸.txt": ("清佚名", "待核"),
    "集藏/小说/热血痕.txt": ("清佚名", "待核"),
    "集藏/小说/照世杯.txt": ("清佚名", "待核"),
    "集藏/小说/熊龙峰小说四种.txt": ("明佚名辑", "待核"),
    "集藏/小说/熙朝快史.txt": ("清佚名", "待核"),
    "集藏/小说/燕子笺.txt": ("清佚名", "待核"),
    "集藏/小说/牛郎织女传.txt": ("明佚名", "待核"),
    "集藏/小说/狐狸缘全传.txt": ("清佚名", "待核"),
    "集藏/小说/玉佛缘.txt": ("近人佚名", "待核"),
    "集藏/小说/玉娇梨.txt": ("清荑秋散人", "已核"),
    "集藏/小说/玉楼春.txt": ("清佚名", "待核"),
    "集藏/小说/玉燕姻缘全传.txt": ("清佚名", "待核"),
    "集藏/小说/珍珠舶.txt": ("清佚名", "待核"),
    "集藏/小说/瑶华传.txt": ("清佚名", "待核"),
    "集藏/小说/瓜分惨祸预言记.txt": ("近人佚名", "待核"),
    "集藏/小说/生绡剪.txt": ("清佚名", "待核"),
    "集藏/小说/生花梦.txt": ("清佚名", "待核"),
    "集藏/小说/画图缘.txt": ("清佚名", "待核"),
    "集藏/小说/留东外史.txt": ("近人不肖生", "待核"),
    "集藏/小说/留东外史续集.txt": ("近人不肖生", "待核"),
    "集藏/小说/痛史.txt": ("清吴趼人", "已核"),
    "集藏/小说/痴人福.txt": ("清佚名", "待核"),
    "集藏/小说/痴人说梦记.txt": ("近人佚名", "待核"),
    "集藏/小说/白圭志.txt": ("清佚名", "待核"),
    "集藏/小说/百花野史.txt": ("清佚名", "待核"),
    "集藏/小说/皇清秘史.txt": ("近人佚名", "待核"),
    "集藏/小说/瞎骗奇闻.txt": ("清吴趼人", "已核"),
    "集藏/小说/石点头.txt": ("明天然痴叟", "已核"),
    "集藏/小说/祁生天缘奇遇.txt": ("明佚名", "待核"),
    "集藏/小说/禅真后史.txt": ("明方汝浩", "已核"),
    "集藏/小说/禅真逸史.txt": ("明方汝浩", "已核"),
    "集藏/小说/禽海石.txt": ("近人佚名", "待核"),
    "集藏/小说/秦王逸史.txt": ("明佚名", "待核"),
    "集藏/小说/立宪万岁.txt": ("近人佚名", "待核"),
    "集藏/小说/章台柳.txt": ("清佚名", "待核"),
    "集藏/小说/笏山记.txt": ("近人佚名", "待核"),
    "集藏/小说/笔梨园.txt": ("清佚名", "待核"),
    "集藏/小说/第一奇女.txt": ("清佚名", "待核"),
    "集藏/小说/简本水浒传水浒忠义志传.txt": ("元施耐庵", "已核"),
    "集藏/小说/粉妆楼全传.txt": ("清佚名", "待核"),
    "集藏/小说/红楼圆梦.txt": ("清佚名", "待核"),
    "集藏/小说/红楼复梦.txt": ("清佚名", "待核"),
    "集藏/小说/红楼幻梦.txt": ("清佚名", "待核"),
    "集藏/小说/红楼春梦.txt": ("清佚名", "待核"),
    "集藏/小说/红楼梦.txt": ("清曹雪芹（高鹗续，题署待核）", "已核"),
    "集藏/小说/红楼梦影.txt": ("清佚名", "待核"),
    "集藏/小说/红楼梦补.txt": ("清佚名", "待核"),
    "集藏/小说/红风传.txt": ("清佚名", "待核"),
    "集藏/小说/终须梦.txt": ("清佚名", "待核"),
    "集藏/小说/绘芳录红闺春梦.txt": ("清佚名", "待核"),
    "集藏/小说/绣云阁.txt": ("清佚名", "待核"),
    "集藏/小说/绣像红灯记.txt": ("清佚名", "待核"),
    "集藏/小说/绣球缘.txt": ("清佚名", "待核"),
    "集藏/小说/绣鞋记.txt": ("清佚名", "待核"),
    "集藏/小说/续水浒传.txt": ("佚名", "待核"),
    "集藏/小说/续济公传.txt": ("清佚名", "待核"),
    "集藏/小说/续红楼梦.txt": ("清佚名", "待核"),
    "集藏/小说/续红楼梦新编.txt": ("清佚名", "待核"),
    "集藏/小说/续红楼梦未竟稿二十回.txt": ("清佚名", "待核"),
    "集藏/小说/续西游记.txt": ("清佚名", "待核"),
    "集藏/小说/续金瓶梅.txt": ("清丁耀亢", "已核"),
    "集藏/小说/续镜花缘.txt": ("近人佚名", "待核"),
    "集藏/小说/绮楼重梦.txt": ("清佚名", "待核"),
    "集藏/小说/绿牡丹.txt": ("清佚名", "待核"),
    "集藏/小说/绿野仙踪.txt": ("清李百川", "已核"),
    "集藏/小说/罂粟花.txt": ("近人佚名", "待核"),
    "集藏/小说/美人书.txt": ("清佚名辑", "待核"),
    "集藏/小说/老残游记.txt": ("清刘鹗", "已核"),
    "集藏/小说/老残游记续集.txt": ("清刘鹗", "已核"),
    "集藏/小说/聊斋志异.txt": ("清蒲松龄", "已核"),
    "集藏/小说/聚仙亭.txt": ("清佚名", "待核"),
    "集藏/小说/胡涂世界.txt": ("清吴趼人", "已核"),
    "集藏/小说/胡雪岩外传.txt": ("清陈蝶仙", "待核"),
    "集藏/小说/脂砚斋全评石头记.txt": ("清曹雪芹撰（脂砚斋评）", "已核"),
    "集藏/小说/花月痕.txt": ("清魏秀仁", "已核"),
    "集藏/小说/花案奇闻.txt": ("清佚名", "待核"),
    "集藏/小说/苗宫夜合花.txt": ("近人佚名", "待核"),
    "集藏/小说/英云梦三生姻缘.txt": ("清佚名", "待核"),
    "集藏/小说/英雄泪.txt": ("清佚名", "待核"),
    "集藏/小说/荡寇志.txt": ("清俞万春", "已核"),
    "集藏/小说/萨真人得道咒枣记.txt": ("明邓志谟", "待核"),
    "集藏/小说/蕉叶帕.txt": ("清佚名", "待核"),
    "集藏/小说/蜃楼外史.txt": ("清佚名", "待核"),
    "集藏/小说/蜃楼志.txt": ("清佚名", "待核"),
    "集藏/小说/蜗触蛮三国争地记.txt": ("近人佚名", "待核"),
    "集藏/小说/蜜蜂计.txt": ("清佚名", "待核"),
    "集藏/小说/蝴蝶缘.txt": ("清佚名", "待核"),
    "集藏/小说/蟫史.txt": ("清屠绅", "待核"),
    "集藏/小说/补红楼梦.txt": ("清佚名", "待核"),
    "集藏/小说/西太后艳史演义.txt": ("近人佚名", "待核"),
    "集藏/小说/西游记.txt": ("明吴承恩", "已核"),
    "集藏/小说/西游记传.txt": ("明吴承恩（题）", "待核"),
    "集藏/小说/西游记百回详注.txt": ("明吴承恩撰（清注）", "待核"),
    "集藏/小说/西游记补.txt": ("明董说", "已核"),
    "集藏/小说/西湖二集.txt": ("明周清源", "已核"),
    "集藏/小说/观音菩萨传奇.txt": ("近人佚名", "待核"),
    "集藏/小说/警世阴阳梦.txt": ("明佚名", "待核"),
    "集藏/小说/警富新书.txt": ("清佚名", "待核"),
    "集藏/小说/警寤钟.txt": ("清佚名", "待核"),
    "集藏/小说/豆棚闲话.txt": ("清艾衲居士", "已核"),
    "集藏/小说/负曝闲谈.txt": ("清佚名", "待核"),
    "集藏/小说/贪欣误.txt": ("明佚名", "待核"),
    "集藏/小说/赛红丝.txt": ("清佚名", "待核"),
    "集藏/小说/走马春秋.txt": ("清佚名", "待核"),
    "集藏/小说/赵太祖三下南唐.txt": ("清佚名", "待核"),
    "集藏/小说/跻云楼.txt": ("清佚名", "待核"),
    "集藏/小说/跻春台.txt": ("清佚名", "待核"),
    "集藏/小说/轰天雷.txt": ("清佚名", "待核"),
    "集藏/小说/载阳堂意外缘.txt": ("清佚名", "待核"),
    "集藏/小说/近世社会龌龊史.txt": ("清吴趼人", "已核"),
    "集藏/小说/返生香.txt": ("清佚名", "待核"),
    "集藏/小说/连城壁.txt": ("清李渔", "已核"),
    "集藏/小说/连城璧外编.txt": ("清李渔", "已核"),
    "集藏/小说/邻女语.txt": ("近人佚名", "待核"),
    "集藏/小说/醉翁谈录.txt": ("宋佚名辑", "待核"),
    "集藏/小说/醉醒石.txt": ("明东鲁古狂生", "已核"),
    "集藏/小说/醒世姻缘传.txt": ("题西周生（清）", "已核"),
    "集藏/小说/醒名花.txt": ("清佚名", "待核"),
    "集藏/小说/醒梦骈言.txt": ("清佚名", "待核"),
    "集藏/小说/醒风流.txt": ("清佚名", "待核"),
    "集藏/小说/野叟曝言.txt": ("清夏敬渠", "已核"),
    "集藏/小说/金台全传.txt": ("清佚名", "待核"),
    "集藏/小说/金圣叹批评本水浒传.txt": ("元施耐庵撰（清金圣叹评）", "已核"),
    "集藏/小说/金屋梦.txt": ("清佚名", "待核"),
    "集藏/小说/金瓶梅.txt": ("明兰陵笑笑生", "已核"),
    "集藏/小说/金瓶梅词话万历本.txt": ("明兰陵笑笑生", "已核"),
    "集藏/小说/金石缘.txt": ("清佚名", "待核"),
    "集藏/小说/金莲仙史.txt": ("清佚名", "待核"),
    "集藏/小说/金谷怀春.txt": ("清佚名", "待核"),
    "集藏/小说/金钟传正明集.txt": ("清佚名", "待核"),
    "集藏/小说/金陵秋.txt": ("近人林纾", "待核"),
    "集藏/小说/铁冠图.txt": ("清佚名", "待核"),
    "集藏/小说/铁树记.txt": ("明邓志谟", "待核"),
    "集藏/小说/铁花仙史.txt": ("清佚名", "待核"),
    "集藏/小说/银瓶梅.txt": ("清佚名", "待核"),
    "集藏/小说/锦绣衣.txt": ("清佚名辑", "待核"),
    "集藏/小说/锦香亭.txt": ("清佚名", "待核"),
    "集藏/小说/锲唐代吕纯阳得道飞剑记.txt": ("明邓志谟", "待核"),
    "集藏/小说/镜花缘.txt": ("清李汝珍", "已核"),
    "集藏/小说/闪电窗.txt": ("明佚名", "待核"),
    "集藏/小说/阴阳显报水鬼升城隍全传鬼神传.txt": ("清佚名", "待核"),
    "集藏/小说/隋代宫闱史.txt": ("近人佚名", "待核"),
    "集藏/小说/隋炀帝艳史.txt": ("明佚名", "待核"),
    "集藏/小说/雅观楼.txt": ("清佚名", "待核"),
    "集藏/小说/雨花香.txt": ("清佚名", "待核"),
    "集藏/小说/雪月梅.txt": ("清佚名", "待核"),
    "集藏/小说/雪鸿泪史.txt": ("近人佚名", "待核"),
    "集藏/小说/雷峰塔奇传.txt": ("清佚名", "待核"),
    "集藏/小说/青城山隐者记.txt": ("近人佚名", "待核"),
    "集藏/小说/青楼梦.txt": ("清佚名", "待核"),
    "集藏/小说/青龙传.txt": ("清佚名", "待核"),
    "集藏/小说/韩湘子全传.txt": ("明佚名", "待核"),
    "集藏/小说/风月梦.txt": ("清佚名", "待核"),
    "集藏/小说/风月鉴.txt": ("清佚名", "待核"),
    "集藏/小说/飞剑记.txt": ("明邓志谟", "待核"),
    "集藏/小说/飞花咏.txt": ("清佚名", "待核"),
    "集藏/小说/飞跎全传.txt": ("清佚名", "待核"),
    "集藏/小说/飞龙全传.txt": ("清佚名", "待核"),
    "集藏/小说/驻春园小史.txt": ("清佚名", "待核"),
    "集藏/小说/鬼神传.txt": ("清佚名", "待核"),
    "集藏/小说/魏忠贤小说斥奸书.txt": ("明佚名", "待核"),
    "集藏/小说/魏阉全传.txt": ("佚名", "待核"),
    "集藏/小说/麟儿报.txt": ("清佚名", "待核"),
    "集藏/小说/麹头陀传.txt": ("清佚名", "待核"),
    "集藏/小说/黄绣球.txt": ("清颐琐", "待核"),
    "集藏/小说/黄金世界.txt": ("近人佚名", "待核"),
    "集藏/小说/黑籍冤魂.txt": ("清吴趼人", "待核"),
    "集藏/小说/鼓掌绝尘.txt": ("明佚名", "待核"),
    "集藏/小说/龙凤再生缘.txt": ("清佚名", "待核"),
}

# 阙卷/残卷/节本实况（据卷端卷尾题识与书首说明；不假定全文）。
NOTES = {
    "集藏/小说/笔梨园.txt": "评注题「前缺」，开篇残缺，评语与正文拼合。",
    "集藏/小说/续红楼梦未竟稿二十回.txt": "未竟稿，止二十回（张曜孙），非全帙。",
    "集藏/小说/痴人福.txt": "编者叙言称于残卷抄本中拣出，传抄残本。",
    "集藏/小说/禅真后史.txt": "文本内题清代删节本，五十三回，节本。",
}

CHAPTER_RE = re.compile(r"第[0-9０-９一二三四五六七八九十百零〇]+回")
JUAN_RE = re.compile(r"卷[一二三四五六七八九十百千零〇\d]+|巻[一二三四五六七八九十百千零〇\d]+")
# 书首「《书名》作者：X」「聊斋志异 蒲松龄 著」两类署名行的机械兜底抽取。
AUTHOR_BY_RE = re.compile(r"作者[：:]\s*([一-龥·]{2,10})")
AUTHOR_ZHU_RE = re.compile(r"^[一-龥]{2,8}\s*著\s*$")


def git(*args, input_bytes=None):
    p = subprocess.run(["git", "-C", CACHE, "-c", "gc.auto=0", *args],
                       input=input_bytes, capture_output=True, check=True)
    return p.stdout


def tree_entries(prefix):
    out = git("ls-tree", "HEAD:" + prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        rows.append((meta.split()[2], prefix + "/" + os.path.basename(path)))
    return rows


def git_blob_sha1(raw: bytes) -> str:
    """复算 git blob 对象 id：sha1("blob <size>\\0" + content)。"""
    h = hashlib.sha1()
    h.update(b"blob %d\0" % len(raw))
    h.update(raw)
    return h.hexdigest()


def sha256_bytes(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def tsv_escape(v) -> str:
    return str(v).replace("\t", " ").replace("\n", " ").strip()


def load_catalog():
    with open(CATALOG, encoding="utf-8") as f:
        raw = [ln.rstrip("\n") for ln in f if ln.strip()]
    header = raw[0].split("\t")
    assert header == COLUMNS, "catalog 表头漂移：%s" % header
    return header, [ln.split("\t") for ln in raw[1:]]


def is_batch_row(cols) -> bool:
    return BATCH_MARKER in cols[9]


def extract_author(head):
    for line in head[:12]:
        m = AUTHOR_BY_RE.search(line)
        if m:
            return m.group(1)
    for line in head[:12]:
        m = AUTHOR_ZHU_RE.match(line)
        if m:
            return m.group(0)
    return None


def main():
    existing_on_disk = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    header, old_rows = load_catalog()
    old_batch_files = {r[0] for r in old_rows if is_batch_row(r)}
    catalog_files = {r[0] for r in old_rows}

    fetched, skipped, pending = [], [], []

    for tree_sha, path in tree_entries(DIR):
        name = os.path.basename(path)
        try:
            raw = git("cat-file", "blob", "HEAD:" + path)
        except subprocess.CalledProcessError as e:
            pending.append({"path": path, "reason": "blob 取件失败: %s" % e})
            continue
        if git_blob_sha1(raw) != tree_sha:
            pending.append({"path": path, "reason": "sha1 不符 树=%s 实=%s"
                            % (tree_sha, git_blob_sha1(raw))})
            continue
        try:
            text = raw.decode("utf-8")
        except UnicodeDecodeError as e:
            pending.append({"path": path, "reason": "UTF-8 解码失败: %s" % e})
            continue
        lines = text.splitlines()
        nonempty = [ln.strip() for ln in lines if ln.strip()]
        if not nonempty:
            pending.append({"path": path, "reason": "空文本"})
            continue

        stem = os.path.splitext(name)[0]
        chars = sum(1 for c in text if not c.isspace())
        author, status = AUTHOR_MAP.get(path, ("旧题佚名", "待核"))
        mech = extract_author(nonempty[:12])
        chapters = [ln.strip() for ln in nonempty if CHAPTER_RE.search(ln)]
        juans = [ln.strip() for ln in nonempty if JUAN_RE.search(ln)]
        fetched.append({
            "path": path, "name": name, "raw": raw, "bytes": len(raw),
            "chars": chars, "lines": len(nonempty), "sha256": sha256_bytes(raw),
            "title": stem, "author": author, "status": status, "mech_author": mech,
            "head": nonempty[0][:60], "tail": nonempty[-1][:60],
            "chapter_first": chapters[0][:60] if chapters else "",
            "chapter_last": chapters[-1][:60] if chapters else "",
            "juan_first": juans[0][:60] if juans else "",
            "juan_last": juans[-1][:60] if juans else "",
            "note": NOTES.get(path, ""),
        })

    total_bytes = sum(e["bytes"] for e in fetched)
    over_cap = total_bytes > BYTES_CAP
    # 体量闸门：超上限则按字节升序先入前 COUNT_CAP 部，余者下一单续。
    fetched.sort(key=lambda e: (e["bytes"], e["path"]))
    if over_cap and len(fetched) > COUNT_CAP:
        selected = fetched[:COUNT_CAP]
        next_batch = fetched[COUNT_CAP:]
    else:
        selected, next_batch = fetched, []

    entries = []
    for e in selected:
        name = e["name"]
        if name in existing_on_disk:
            with open(os.path.join(BOOKS, name), "rb") as f:
                disk_raw = f.read()
            if disk_raw == e["raw"]:
                # 内容相同：已在既有库登记（非本单）则跳过不覆盖；否则为本单上一轮产物，
                # 复用原文件名重新登记，保证幂等重建不丢行、不二次消歧。
                if name in catalog_files and name not in old_batch_files:
                    skipped.append({"path": e["path"], "file": name,
                                    "reason": "既有书目已在库，内容相同，跳过不覆盖"})
                    continue
                out_name = name
            else:
                # 同名异本：消歧双存；避开非本单已占用名。
                stem = os.path.splitext(name)[0]
                out_name = stem + "（集藏别本）.txt"
                idx = 2
                while out_name in existing_on_disk and out_name not in old_batch_files:
                    out_name = "%s（集藏别本%d）.txt" % (stem, idx)
                    idx += 1
        else:
            out_name = name

        full = os.path.join(BOOKS, out_name)
        with open(full, "wb") as f:
            f.write(e["raw"])
        source = "殆知阁 sparse 克隆 · %s · %s" % (e["path"], SOURCE_URL)
        entries.append({
            "file": out_name, "bytes": e["bytes"], "chars": e["chars"],
            "lines": e["lines"], "sha256": e["sha256"], "title": e["title"],
            "author": e["author"], "底本(版本)": EDITION, "许可": LICENSE,
            "来源": source, "status": e["status"], "git_path": e["path"],
            "head": e["head"], "tail": e["tail"],
            "chapter_first": e["chapter_first"], "chapter_last": e["chapter_last"],
            "juan_first": e["juan_first"], "juan_last": e["juan_last"],
            "note": e["note"],
        })

    entries.sort(key=lambda e: e["file"])

    # 清理上一轮本单落盘、本轮已不再纳入的孤儿 txt（只删批次标记名下文件）。
    new_files = {e["file"] for e in entries}
    for orphan in old_batch_files - new_files:
        op = os.path.join(BOOKS, orphan)
        if os.path.isfile(op):
            os.remove(op)

    # 幂等重建 catalog：保留非本单旧行，追入本单新行。
    kept = [r for r in old_rows if not is_batch_row(r)]
    new_rows = [[e[c] for c in COLUMNS] for e in entries]
    all_rows = sorted(kept + new_rows, key=lambda r: r[0])
    with open(CATALOG, "w", encoding="utf-8") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for r in all_rows:
            f.write("\t".join(tsv_escape(x) for x in r) + "\n")

    # 续 SOURCES.md 第十五节：先剥掉上一轮本单写出的同节，再重写（幂等）。
    with open(SOURCES, encoding="utf-8") as f:
        md = f.read()
    sec_start = md.find(SECTION)
    if sec_start >= 0:
        md = md[:sec_start].rstrip() + "\n"
    md += "\n## 十五、小说\n\n"
    md += ("底本均出自殆知阁 sparse 克隆 git 对象树（`git cat-file blob HEAD:<路径>` 直取），"
           "源仓 %s ，公版古籍整理本，整理层无现代版权声明。本单为明清长篇/短篇通俗小说与"
           "笔记小说语料，备人物名、名物、地名与典故抽证，为人物/名物/社会史料层铺底。\n\n"
           % SOURCE_URL)
    for e in entries:
        md += "- %s — %s — %s — PD（古籍原文，整理本无版权声明） — %s ｜ 取件 %s ｜ sha256 %s\n" % (
            e["title"], e["author"], EDITION, e["git_path"], FETCH_TS,
            e["sha256"][:12])
    md += "\n"
    notes = ["《%s》%s" % (e["title"], e["note"].rstrip("。；"))
             for e in entries if e["note"]]
    if notes:
        md += ("残阙实况（不假定全文）：" + "；".join(notes) + "。\n")
    with open(SOURCES, "w", encoding="utf-8") as f:
        f.write(md)

    # 更新 EXPECTED_TOTAL 为磁盘实测总数（只改常量与其注释，不动其余逻辑）。
    total_on_disk = len([n for n in os.listdir(BOOKS) if n.endswith(".txt")])
    with open(BUILD_PY, encoding="utf-8") as f:
        bp = f.read()
    bp = re.sub(r"^# 2026-12-03：集藏小说.*\n", "", bp, flags=re.M)
    bp = re.sub(
        r"EXPECTED_TOTAL = \d+",
        "# 2026-12-03：集藏小说（明清小说与笔记小说）入库 %d 部（与既有书目按文件名差集；"
        "同名异本消歧双存），506 → %d。\nEXPECTED_TOTAL = %d"
        % (len(entries), total_on_disk, total_on_disk),
        bp, count=1)
    with open(BUILD_PY, "w", encoding="utf-8") as f:
        f.write(bp)

    manifest = {
        "total_on_disk": total_on_disk,
        "candidate_count": len(fetched) + len(pending),
        "fetched_count": len(fetched),
        "new_count": len(entries),
        "skipped": skipped,
        "pending": pending,
        "over_bytes_cap": over_cap,
        "bytes_cap": BYTES_CAP,
        "count_cap": COUNT_CAP,
        "sum_bytes": sum(e["bytes"] for e in entries),
        "sum_chars": sum(e["chars"] for e in entries),
        "sum_lines": sum(e["lines"] for e in entries),
        "next_batch": [{"path": e["path"], "file": e["name"],
                        "bytes": e["bytes"]} for e in next_batch],
        "entries": [{k: e[k] for k in
                     ("file", "title", "author", "status", "git_path",
                      "bytes", "chars", "lines", "sha256", "head", "tail",
                      "chapter_first", "chapter_last", "juan_first",
                      "juan_last", "note")} for e in entries],
    }
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2, sort_keys=True)

    print("IMPORT: 取件 %d / 新增 %d / 跳过 %d / pending %d / 余量下一单 %d / 磁盘总数 %d"
          % (len(fetched), len(entries), len(skipped), len(pending),
             len(next_batch), total_on_disk))
    print("BYTES: 候选总字节 %d（上限 %d，超闸=%s）；本单落盘字节 %d"
          % (total_bytes, BYTES_CAP, over_cap, manifest["sum_bytes"]))
    return 0


if __name__ == "__main__":
    sys.exit(main())
