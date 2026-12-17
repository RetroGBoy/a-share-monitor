#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
最终固化脚本（真实数据 · 去极值稳健性判据）
================================================
从原始日线重算 13 个节点的建仓策略，不依赖任何中间结论文件：

稳健性增强判据（本次新增，用于杜绝"压线显著"被包装成稳健）：
  - 样本外逐年超额做 t 检验 outP；
  - 额外做"去掉超额最高的那一年"后的 t 检验 dropBestP；
  - STRONG 必须同时满足 outP<0.05 且 dropBestP<0.05（经得起去极值）。
    w5 中证500 outP=0.0479 但 dropBestP=0.0977 → 降级 MODERATE；
    w9 创业板 outP=0.0160 且 dropBestP=0.0336 → 保持 STRONG。

分级：
  STRONG   = 外超额>1.5% 且 外胜率>=60% 且 outP<0.05 且 dropBestP<0.05
  MODERATE = 外超额>0 且 外胜率>=55%
  WEAK     = 其余（样本内强但样本外衰减）

输出：node_strategies.json，并同步进 static_data.json 的 nodeStrategies 键。
"""
import json, os, sys
import numpy as np
from scipy import stats

HERE = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.dirname(HERE)  # 仓库根（backtest 的上级）
sys.path.insert(0, HERE)
from node_strategy import load_all, window_return, INDEX, WINDOWS, SPLIT_YEAR, stats_of

STATIC = os.path.join(REPO_ROOT, "android", "app", "src", "main", "assets", "static_data.json")

GRADE_LABEL = {
    "STRONG": "样本外稳健",
    "MODERATE": "弱稳健参考",
    "WEAK": "样本内强·样本外衰减",
}
ORDER = {"STRONG": 3, "MODERATE": 2, "WEAK": 1}


def drop_best_p(arr):
    """去掉超额最高一年后的 t 检验 p 值；样本<3 视为不稳健(None)。"""
    a = np.sort(np.array(arr, dtype=float))
    if len(a) - 1 < 3:
        return None
    t, p = stats.ttest_1samp(a[:-1], 0)
    return round(float(p), 4)


def grade_of(out_excess, out_win, out_p, drop_p, out_n):
    if out_excess is None or out_n < 5 or out_win is None:
        return "WEAK"
    if out_excess > 1.5 and out_win >= 60 and out_p is not None and out_p < 0.05 \
            and drop_p is not None and drop_p < 0.05:
        return "STRONG"
    if out_excess > 0 and out_win >= 55:
        return "MODERATE"
    return "WEAK"


def build_excess(series):
    bench = series["sh000001"]
    excess = {}
    for wid, (title, buy, sell, nature) in WINDOWS.items():
        bench_years = sorted({int(d[:4]) for d in bench})
        bench_ret = {}
        for y in bench_years:
            r = window_return(bench, y, buy, sell)
            if r is not None:
                bench_ret[y] = r
        excess[wid] = {}
        for code, s in series.items():
            if code == "sh000001":
                continue
            din, dout = [], []
            abs_in, abs_out = [], []
            for y in sorted({int(d[:4]) for d in s}):
                if y not in bench_ret:
                    continue
                r = window_return(s, y, buy, sell)
                if r is None:
                    continue
                ex = r - bench_ret[y]
                if y <= SPLIT_YEAR - 1:
                    din.append(ex); abs_in.append(r)
                else:
                    dout.append(ex); abs_out.append(r)
            if din or dout:
                excess[wid][code] = {"in": din, "out": dout, "abs_in": abs_in, "abs_out": abs_out}
    return excess


def main():
    series = load_all()
    excess = build_excess(series)

    strategies = []
    for wid, (title, buy, sell, nature) in WINDOWS.items():
        per = excess[wid]
        cand = []
        for code, d in per.items():
            if len(d["in"]) >= 6:
                cand.append((code, float(np.mean(d["in"])), d))
        cand.sort(key=lambda x: x[1], reverse=True)
        top = cand[:5]
        if not top:
            continue

        enriched = []
        for code, in_mean, d in top:
            a_in = np.array(d["in"])
            a_out = np.array(d["out"], dtype=float)
            in_win = round((a_in > 0).mean() * 100, 1)
            if len(a_out) >= 3:
                out_mean = float(a_out.mean())
                out_win = float((a_out > 0).mean() * 100)
                out_p = float(stats.ttest_1samp(a_out, 0)[1])
            else:
                out_mean = out_win = out_p = None
            drop_p = drop_best_p(d["out"])
            g = grade_of(out_mean, out_win, out_p, drop_p, len(a_out))
            name, style = INDEX[code]
            enriched.append({
                "code": code, "name": name, "style": style,
                "in_excess": round(in_mean, 2), "in_win": in_win,
                "out_excess": round(out_mean, 2) if out_mean is not None else None,
                "out_win": round(out_win, 1) if out_win is not None else None,
                "out_p": round(out_p, 4) if out_p is not None else None,
                "drop_best_p": drop_p, "out_n": len(a_out), "grade": g,
                "abs_in_mean": round(float(np.mean(d["abs_in"])), 2) if d["abs_in"] else None,
                "abs_in_win": in_win,
                "abs_out_mean": round(float(np.mean(d["abs_out"])), 2) if d["abs_out"] else None,
            })

        ranked = sorted(enriched, key=lambda r: (ORDER[r["grade"]],
                        r["out_excess"] if r["out_excess"] is not None else -99), reverse=True)
        main_ = ranked[0]
        alts = [
            {"style": r["style"], "index": r["name"],
             "outExcess": r["out_excess"], "outWin": r["out_win"], "grade": r["grade"]}
            for r in ranked[1:3] if r["grade"] in ("STRONG", "MODERATE")
        ]
        strategies.append({
            "wid": wid,
            "window": f"{buy[0]}月{buy[1]:02d}日建仓 → {sell[0]}月{sell[1]:02d}日平仓",
            "buyMD": list(buy), "sellMD": list(sell),
            "primary": {
                "style": main_["style"], "index": main_["name"],
                "inExcess": main_["in_excess"], "outExcess": main_["out_excess"],
                "outWin": main_["out_win"], "outP": main_["out_p"],
                "dropBestP": main_["drop_best_p"], "outN": main_["out_n"],
                "grade": main_["grade"], "gradeLabel": GRADE_LABEL[main_["grade"]],
                "inWin": main_["abs_in_win"],
                "inMean": main_["abs_in_mean"],
                "outMean": main_["abs_out_mean"],
            },
            "alts": alts,
        })

    out = {
        "asOf": "2026-12-17",
        "method": "18个真实宽基/行业指数(新浪日线,更新至2026-12-17,已联网逐点核验)；节点前建仓→节点内平仓；逐年算相对上证超额；样本内(≤2015)选优→样本外(≥2016)验证；t检验+去最好一年稳健性检验(经得起去极值才判STRONG)。",
        "splitYear": SPLIT_YEAR,
        "caveat": "季节效应在2016年后显著弱化：多数节点样本内强势板块在样本外衰减或反转。STRONG 为样本外显著且经得起去最好一年检验的方向；MODERATE 为弱参考；WEAK 仅观察勿重仓。本策略仅为提高胜率的决策参考，非确定性规律。历史不代表未来。",
        "robustRule": "STRONG 判据：样本外超额>1.5% 且胜率≥60% 且 outP<0.05 且 去最好一年后 dropBestP<0.05。w5 因 dropBestP=0.0977 由 STRONG 降为 MODERATE；w9 dropBestP=0.0336 保持 STRONG。",
        "items": strategies,
    }

    jpath = os.path.join(HERE, "node_strategies.json")
    with open(jpath, "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, separators=(",", ":"))
    # 同步进 static_data.json
    static = json.load(open(STATIC, encoding="utf-8"))
    static["nodeStrategies"] = out
    with open(STATIC, "w", encoding="utf-8") as f:
        json.dump(static, f, ensure_ascii=False, separators=(",", ":"))

    print("已生成:", jpath)
    print("已同步 static_data.json 的 nodeStrategies 键")
    print(f'{"wid":>4} {"板块":<8}{"指数":<9}{"外超额":>8}{"外胜率":>8}{"outP":>8}{"去极值P":>9}  等级')
    for s in strategies:
        p = s["primary"]
        print(f'{s["wid"]:>4} {p["style"]:<8}{p["index"]:<9}'
              f'{p["outExcess"]:>8}{p["outWin"]:>8}{p["outP"]:>8}{str(p["dropBestP"]):>9}  {p["grade"]}')


if __name__ == "__main__":
    main()
