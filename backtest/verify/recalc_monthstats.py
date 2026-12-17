import json, os
import numpy as np
HERE=os.path.dirname(os.path.abspath(__file__))
REPO_ROOT=os.path.dirname(os.path.dirname(HERE))
rows=json.load(open(os.path.join(HERE,'..','data','sh000001.json')))
close={r['day']:float(r['close']) for r in rows}
# 按年-月末收盘价
from collections import defaultdict
monthend={}
for d,c in close.items():
    y,m=int(d[:4]),int(d[5:7])
    monthend[(y,m)]=(d,c)  # 遍历升序，最后一天即月末
# 每月收益 = 本月末/上月末-1
stats=defaultdict(list)
years=sorted({y for y,m in monthend})
for y in years:
    for m in range(1,13):
        if (y,m) not in monthend or (y,m-1) in monthend and m==1:
            pass
        pm=(y,m-1) if m>1 else (y-1,12)
        if (y,m) in monthend and pm in monthend:
            r=(monthend[(y,m)][1]/monthend[pm][1]-1)*100
            stats[m].append((y,r))
app=json.load(open(os.path.join(REPO_ROOT,'android','app','src','main','assets','static_data.json')))['backtest']['monthStats']
print(f'{"月":<4}{"App样本":>8}{"复算样本":>9}{"App胜率":>9}{"复算胜率":>9}{"App均值":>9}{"复算均值":>9} 一致')
for m in range(1,13):
    arr=[r for y,r in stats[m]]
    wr=round((np.array(arr)>0).mean()*100,1); av=round(np.mean(arr),2)
    a=app[str(m)]
    ok=abs(a['wr']-wr)<1.5 and abs(a['avg']-av)<0.5
    print(f'{m:<4}{a["n"]:>8}{len(arr):>9}{a["wr"]:>9}{wr:>9}{a["avg"]:>9}{av:>9}  {"✅" if ok else "⚠️"}')
