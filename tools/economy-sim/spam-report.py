"""Compare guaranteed first-burst offers and unselected fixed-time exposure separately."""
import csv
import sys
from pathlib import Path
from statistics import median

root=Path(sys.argv[1])
with (root/'spam.csv').open() as f:
    data=list(csv.DictReader(f))
def key(r):
    return r['profile'],r['seed'],r['band']
def select(phase,mode,rank=-1):
    records=[r for r in data if (r['phase'],r['mode'],int(r['rank']))==(phase,mode,rank)]
    result={key(r):r for r in records}
    assert len(records)==len(result)
    return result
modes=['Save','Suppress','Clear','Combo']
base=select('session','Save')
assert len(base)==160
paid={m:select('active',m) for m in modes[1:]}
common=set.intersection(*(set(t) for t in paid.values()))
common={i for i in common if len({t[i]['start_ms'] for t in paid.values()})==1}
summary=[]
def report(group,mode,current,control,indices):
    assert indices
    def col(k):
        return [int(current[i][k]) for i in indices]
    def diff(k):
        return [int(current[i][k])-int(control[i][k]) for i in indices]
    delta=diff('p')
    gain=[100*(int(current[i]['p'])-int(control[i]['p']))/int(control[i]['p']) for i in indices if int(control[i]['p'])]
    row=dict(group=group,mode=mode,n=len(indices),p_base_nonzero=len(gain),p_pct=round(median(gain),3),
             up=sum(x>0 for x in delta),same=delta.count(0),down=sum(x<0 for x in delta))
    for k in ['swipes','cells','spam_cells','other_cells','spam_ends','auto_removed','bursts','four','six','nine','score4','score6','score9','fevers']:
        row[k]=sum(col(k))
    row['median_extra_bursts']=median(diff('bursts'))
    summary.append(row)
for mode,t in paid.items():
    s=select('session',mode)
    c=select('control',mode)
    assert set(t)==set(c)=={i for i,r in s.items() if r['start_ms']}
    assert not any(int(r['spam_ends']) for r in t.values())
    report('paid_active',mode,t,c,t.keys())
    report('paid_session',mode,s,base,t.keys())
for mode in modes:
    report('common_active',mode,paid.get(mode,select('control','Suppress')),select('control','Suppress'),common)
    report('common_session',mode,select('session',mode),base,common)
    for rank in [0,10,20,30]:
        trial=select('filter',mode,rank)
        assert trial.keys()==base.keys()
        report('rank'+str(rank),mode,trial,select('filter','Save',rank),base.keys())
        if rank:
            report('vs0_'+str(rank),mode,trial,select('filter',mode,0),base.keys())
with (root/'summary.csv').open('w',newline='') as f:
    w=csv.DictWriter(f,fieldnames=summary[0],lineterminator='\n')
    w.writeheader()
    w.writerows(summary)
