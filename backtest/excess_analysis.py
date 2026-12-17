#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
第二层：超额收益 + 显著性检验
对每层节点，计算各板块"相对上证指数"的超额收益，做 t 检验，
并严格按样本内选优→样本外验证，识别真正稳健的节点-板块策略。
"""
import json, os
import numpy as np
from scipy import stats
from node_strategy import load_all, window_return, INDEX, WINDOWS, SPLIT_YEAR, stats_of

DATA = os.path.dirname(__file__)


def build_excess():
    series = load_all()
    bench = series["sh000001"]  # 上证指数为基准
    excess = {}  # wid -> code -> {"in":[], "out":[]}
    for wid, (title, buy, sell, nature) in WINDOWS.items():
        # 基准逐年收益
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
            years = sorted({int(d[:4]) for d in s})
            din, dout = [], []
            for y in years:
                if y not in bench_ret:
                    continue
                r = window_return(s, y, buy, sell)
                if r is None:
                    continue
                ex = r - bench_ret[y]
                if y <= SPLIT_YEAR - 1:
                    din.append(ex)
                else:
                    dout.append(ex)
            if din or dout:
                excess[wid][code] = {"in": din, "out": dout}
    return excess


def main():
    excess = build_excess()
    out = {}
    print("=" * 104)
    print("节点 × 板块【超额收益】分析（相对上证指数，剔除市场beta） 样本内≤2015 / 样本外≥2016")
    print("=" * 104)

    for wid, (title, buy, sell, nature) in WINDOWS.items():
        per = excess[wid]
        # 样本内选超额均值最高的板块（≥6年）
        cand = []
        for code, d in per.items():
            if len(d["in"]) >= 6:
                cand.append((code, np.mean(d["in"]), d))
        cand.sort(key=lambda x: x[1], reverse=True)
        print(f"\n【{wid} {title}】建仓{buy[0]}/{buy[1]:02d}→平仓{sell[0]}/{sell[1]:02d}")
        if not cand:
            print("  样本内不足"); continue
        print(f"  {'板块':<10}{'指数':<10}{'内超额':>9}{'内胜率':>9}{'外超额':>9}{'外胜率':>9}{'外t检验p':>11}{'稳健?':>8}")
        recs = []
        for code, in_mean, d in cand[:5]:
            name, style = INDEX[code]
            a_in, a_out = np.array(d["in"]), np.array(d["out"])
            in_win = (a_in > 0).mean() * 100
            if len(a_out) >= 3:
                out_mean = a_out.mean(); out_win = (a_out > 0).mean() * 100
                t, p = stats.ttest_1samp(a_out, 0)
                p = float(p)
            else:
                out_mean = out_win = p = None
            # 稳健定义：样本外超额均值>0 且 胜率≥55% 且 样本外年数≥5
            robust = bool(out_mean is not None and out_mean > 0 and out_win >= 55 and len(a_out) >= 5)
            print(f"  {style:<10}{name:<10}{in_mean:>8.2f}%{in_win:>8.0f}%"
                  f"{(f'{out_mean:.2f}%' if out_mean is not None else 'NA'):>9}"
                  f"{(f'{out_win:.0f}%' if out_win is not None else 'NA'):>9}"
                  f"{(f'{p:.3f}' if p is not None else 'NA'):>11}"
                  f"{('✅稳健' if robust else '❌衰减'):>8}")
            recs.append({
                "code": code, "name": name, "style": style,
                "in_excess": round(in_mean, 2), "in_win": round(in_win, 1),
                "out_excess": round(out_mean, 2) if out_mean is not None else None,
                "out_win": round(out_win, 1) if out_win is not None else None,
                "out_p": round(p, 4) if p is not None else None,
                "out_n": len(a_out), "robust": robust,
            })
        out[wid] = {"title": title, "buy": list(buy), "sell": list(sell),
                    "nature": nature, "candidates": recs}

    json.dump(out, open(os.path.join(DATA, "excess_report.json"), "w"), ensure_ascii=False, indent=2)

    # 汇总真正稳健的节点策略
    print("\n" + "=" * 104)
    print("【样本外稳健的节点-板块策略汇总】")
    print("=" * 104)
    any_robust = False
    for wid, d in out.items():
        robusts = [r for r in d["candidates"] if r["robust"]]
        if robusts:
            any_robust = True
            for r in robusts:
                print(f"  ✅ {wid} {d['title']}: 样本内超额{r['in_excess']:+.2f}% → 样本外超额{r['out_excess']:+.2f}%"
                      f" (外胜率{r['out_win']:.0f}%, n={r['out_n']}, p={r['out_p']}) → 板块【{r['style']}·{r['name']}】")
    if not any_robust:
        print("  ⚠️ 没有任何板块在样本外保持稳健超额——说明月度季节效应在当前市场已大幅弱化")
    print("\n[OK] 明细写入 excess_report.json")


if __name__ == "__main__":
    main()
