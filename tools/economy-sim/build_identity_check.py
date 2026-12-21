"""Paired 15-minute growth sessions. Never pool P across different starting accounts."""
import csv
import sys
from collections import defaultdict
from statistics import median

groups = defaultdict(lambda: defaultdict(dict))
with open(sys.argv[1]) as f:
    for row in csv.DictReader(f):
        profile = row.pop('profile')
        key = ('fixture' if profile == 'Fixture' else 'save',row.pop('id'),int(row.pop('tier')))
        batch = groups[key][profile,row.pop('day')]
        mode = row.pop('mode')
        assert mode not in batch
        values = {k:int(v) for k,v in row.items()}
        assert values['direct'] >= values['peak'] > 0
        assert values['visible'] == values['empty'] + values['conflicts']
        assert values['moves'] >= values['visible'] >= values['linked'] == values['linkBurst']
        batch[mode] = values

assert len(groups['save','relay',2]) == 40
for app in ('game_blocks','game_monster'):
    assert len(groups['fixture',app,1])==20
    assert all(g['link']['linked']>=1 for g in groups['fixture',app,1].values())
for (source,app,tier),batch in groups.items():
    if app.startswith('game_') and tier==0:
        assert all(g['link']==g['live'] for g in batch.values())
for key,group in sorted(groups.items()):
    modes = {'live','mute','zero'}
    if key[1]!='ignition':
        modes.add('focus')
    if key[1].startswith('game_'):
        modes.update(('link','prefer'))
    assert all(set(g)==modes for g in group.values())
    def ratio(m,n):
        return round(median(g[m]['direct']/g[n]['direct'] for g in group.values()),5)
    def delta(c,m='live',n='mute'):
        return median(g[m][c]-g[n][c] for g in group.values())
    def total(c,m='live'):
        return sum(g[m][c] for g in group.values())
    def same(m,n):
        return sum(g[m]['direct']==g[n]['direct'] for g in group.values())
    print(*key,len(group),'live/zero',ratio('live','zero'),'live/mute',ratio('live','mute'),
          'same',same('live','mute'),'moves+',delta('moves'),'fever+',delta('fever'),
          'moves,hits,follow,ready,aim,cells,steps,bp,cap',
          *(total(c) for c in 'moves hits follow offered aimed cells steps gauge capped'.split()),
          'focus/live,changes',*((ratio('focus','live'),total('changes','focus')) if 'focus' in modes else ()))
    for mode in ('link','prefer'):
        if mode not in modes:
            continue
        print(mode,'/live',ratio(mode,'live'),'moves visible empty linked triples',
              *(total(c,mode) for c in ('moves','visible','empty','linked','triples')),
              'at least once',sum(g[mode]['linked']>0 for g in group.values()),
              '1% wins/losses',sum(g[mode]['direct']*100>g['live']['direct']*101 for g in group.values()),
              sum(g[mode]['direct']*100<g['live']['direct']*99 for g in group.values()))
