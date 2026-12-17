# 完全独立复算：从原始日线JSON重新实现窗口收益+超额+t检验，不import任何原脚本
import json, os
from datetime import date
from scipy import stats
import numpy as np
HERE=os.path.dirname(os.path.abspath(__file__))
DATA=os.path.join(HERE,'..','data')
REPO_ROOT=os.path.dirname(os.path.dirname(HERE))
INDEX_NAME={'sh000001':'上证指数','sh000016':'上证50','sh000300':'沪深300','sh000905':'中证500','sh000852':'中证1000','sz399006':'创业板指','sh000688':'科创50','sh000685':'科创芯片','sh000819':'有色金属','sh000928':'中证能源','sh000933':'中证医药','sh000934':'中证金融','sh000036':'上证消费','sh000038':'上证金融','sz399808':'中证新能','sz399975':'证券公司','sz399986':'中证银行','sz399997':'中证白酒'}
WINDOWS={'w1':((11,20),(12,31)),'w2':((12,31),(1,15)),'w3':((1,5),(1,31)),'w4':((1,20),(2,28)),'w5':((2,1),(3,10)),'w6':((3,1),(3,31)),'w7':((4,1),(4,30)),'w8':((5,1),(5,31)),'w9':((6,1),(6,30)),'w10':((7,1),(7,31)),'w11':((8,1),(8,31)),'w12':((9,1),(9,30)),'w13':((10,8),(10,31))}
SPLIT=2016
series={}
for code in INDEX_NAME:
    series[code]={r['day']:float(r['close']) for r in json.load(open(f'{DATA}/{code}.json'))}
def pob(s,ds):
    c=[d for d in s if d<=ds]
    return (max(c),s[max(c)]) if c else (None,None)
def wret(s,y,buy,sell):
    bd=f'{y}-{buy[0]:02d}-{buy[1]:02d}'
    sy=y+1 if sell<buy else y
    sd=f'{sy}-{sell[0]:02d}-{sell[1]:02d}'
    db,pb=pob(s,bd); ds,ps=pob(s,sd)
    if not pb or not ps or db==ds: return None
    td=date(y,buy[0],buy[1]); bdreal=date(*map(int,db.split('-')))
    if (td-bdreal).days>20: return None
    return (ps/pb-1)*100
bench=series['sh000001']
app=json.load(open(os.path.join(REPO_ROOT,'android','app','src','main','assets','static_data.json')))['nodeStrategies']['items']
appmap={a['wid']:a for a in app}
print(f'{"wid":<5}{"主推指数":<10}{"App内超额":>10}{"复算内超额":>11}{"App外超额":>10}{"复算外超额":>11}{"App外胜率":>10}{"复算外胜率":>11}{"App p":>9}{"复算 p":>9}')
allok=True
for wid,(buy,sell) in WINDOWS.items():
    by={}
    for y in sorted({int(d[:4]) for d in bench}):
        r=wret(bench,y,buy,sell)
        if r is not None: by[y]=r
    exc={}
    for code,s in series.items():
        if code=='sh000001': continue
        din,dout=[],[]
        for y in sorted({int(d[:4]) for d in s}):
            if y not in by: continue
            r=wret(s,y,buy,sell)
            if r is None: continue
            e=r-by[y]
            (din if y<=SPLIT-1 else dout).append(e)
        exc[code]=(din,dout)
    # 样本内选超额均值最高(>=6年)
    cand=[(c, np.mean(v[0])) for c,v in exc.items() if len(v[0])>=6]
    if not cand: continue
    cand.sort(key=lambda x:x[1],reverse=True)
    top=cand[:5]
    # 复现gen逻辑：按grade优先+外超额排序选主推
    def grade(code):
        din,dout=exc[code]
        if len(dout)<5: return 1
        oe=np.mean(dout); ow=(np.array(dout)>0).mean()*100
        t,p=stats.ttest_1samp(dout,0); p=float(p)
        if oe>1.5 and ow>=60 and p<0.05: return 3
        if oe>0 and ow>=55: return 2
        return 1
    ranked=sorted(top,key=lambda x:(grade(x[0]), np.mean(exc[x[0]][1]) if exc[x[0]][1] else -99),reverse=True)
    topcode=ranked[0][0]
    din,dout=exc[topcode]
    a=np.array(dout); t,p=stats.ttest_1samp(a,0)
    recal=(round(np.mean(din),2),round(a.mean(),2),round((a>0).mean()*100,1),round(float(p),4))
    ap=appmap[wid]['primary']
    a_tu=(ap['inExcess'],ap['outExcess'],ap['outWin'],ap['outP'])
    ok=all(abs(x-y)<0.05 for x,y in zip(recal[:3],a_tu[:3])) and abs(recal[3]-a_tu[3])<0.002
    allok = allok and ok
    print(f'{wid:<5}{INDEX_NAME[topcode]:<10}{a_tu[0]:>10}{recal[0]:>11}{a_tu[1]:>10}{recal[1]:>11}{a_tu[2]:>10}{recal[2]:>11}{a_tu[3]:>9}{recal[3]:>9}  {"✅" if ok else "❌不一致"}')
print('\n总体:', '全部一致 — 数字来自真实复算' if allok else '存在不一致，需追查')
