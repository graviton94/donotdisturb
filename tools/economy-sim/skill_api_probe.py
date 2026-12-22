"""Check dev API only, on an isolated server without a save target."""
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import tempfile
import time
from urllib.request import urlopen
from urllib.error import URLError

links = '--mutation-links' in sys.argv[1:]
lib = Path(__file__).resolve().parent/'build/install/economy-sim/lib/*'
java = str(Path(os.environ['JAVA_HOME'])/'bin/java') if 'JAVA_HOME' in os.environ else 'java'
with socket.socket() as sock:
    sock.bind(('127.0.0.1',0))
    port=sock.getsockname()[1]

def read(path,offset=0):
    sep='&' if '?' in path else '?'
    with urlopen(f'http://127.0.0.1:{port}/api/{path}{sep}now={8640000000+offset}',timeout=5) as resp:
        return json.load(resp)

with tempfile.TemporaryDirectory() as root:
    p=subprocess.Popen([java,'-cp',str(lib),'com.graviton94.notificationcleaner.core.ExamplesKt',
                        'serve',str(port),root,'--mutation-links' if links else '--skill-play'])
    try:
        for _ in range(120):
            if p.poll() is not None:
                raise RuntimeError('Dev server exited')
            try:
                read('new?seed=5')
                break
            except URLError:
                time.sleep(.1)
        for kind,app,partner in [('linkMedia','game_blocks','ott'),('linkDaily','game_monster','weather')]:
            state=read('growthFixture?kind='+kind)
            if not links:
                assert state.get('reason')=='invalid_fixture'
                continue
            expected={'app':app,'partner':partner,'rowId':3,'matchIds':[2,4]}
            assert expected in state['mutationLinks']
            out=read('swipe?id=3')
            assert out['ok'] and out['mutationLink']==expected
            print(kind,out['mutationLink'])
        pair=read('growthFixture?kind=relayPair')
        assert pair['setPlay']['relayPair'] and pair['setPlay']['cascadeReady']
        paired=read('swipe?id=4')
        receipt=next(x for x in paired['effectSources'] if x['id']=='relay')
        assert paired['forecastHit'] and receipt['extraDrops']==2
        print('relayPair',receipt)
        read('growthFixture?kind=plan')
        first=read('swipe?id=2')
        second=read('swipe?id=3',100)
        assert first['judge']['comboAction']=='hold'
        assert 'layer' in second['judge']['techniques'] and 'nested' not in second['judge']['techniques']
        assert second['judge']['techniqueBonusPermille']==150 and second['planBonusPermille']==750
        assert second['judge']==second['state']['judge']
        print('plan',first['judge'],second['judge'])
        read('growthFixture?kind=relayPlay')
        assert read('fever')['ok']
        move=read('swipe?id=4&playback=1',100)
        token=move['feverPlaybackToken']
        active=move['state']['fever']['activeMs']
        assert read('swipe?id=1&playback=1',200)['reason']=='playback'
        assert read('snapshot',1100)['fever']['activeMs']==active
        endpoint='feverInputReady?token='+token
        ack=read(endpoint,2200)
        assert ack=={'ok':True,'pausedMs':2100,'activeMs':active}
        assert not read(endpoint,2300)['ok']
        assert read('snapshot',2300)['fever']['activeMs']==active-100
        print('fever',ack)
        assert read('challengeStartV2',2400)['ok']
        row=read('hint',2500)['id']
        ranked=read(f'swipe?id={row}&playback=1',2600)
        assert ranked['ok'] and 'judge' not in ranked and 'feverPlaybackToken' not in ranked
        assert 'mutationLinks' not in ranked['state'] and 'mutationLink' not in ranked
        print('challenge isolated')
    finally:
        p.terminate()
        p.wait()
