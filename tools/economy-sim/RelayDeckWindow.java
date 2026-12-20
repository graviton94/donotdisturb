import com.graviton94.notificationcleaner.core.*;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;

/** A fixed-time session with the earned deck or a legal smaller deck preserving relay. */
class RelayDeckWindow {
    // Probe one purchase at a time. Never spend the simulated player's wallet.
    static class Goal {
        String id="-";
        int count, hit=-1;
        BigInteger cost;
        void offer(String app, int n, BigInteger price) {
            if (cost!=null && cost.compareTo(price)<=0) return;
            id=app;
            count=n;
            cost=price;
        }
        void check(Engine e, GameState s, int move) {
            if (cost==null || hit>=0) return;
            if (count==0) {
                if (e.canBuy(s,id)) hit=move;
            } else if (s.getWallet().compareTo(e.upgradeCost(s,id,count))>=0
                    && e.upgradeMany(s,id,count).getSecond()==count) hit=move;
        }
        String csv() { return id+","+count+","+hit; }
    }
    static Goal[] goals(Engine e, GameState s) {
        var buy=new Goal();
        var rank=new Goal();
        for (var app:e.openShopApps$economy_sim(s)) {
            if (!e.canBuy(s,app.getId())) buy.offer(app.getId(),0,e.appPrice(s,app.getId()));
        }
        for (String id:s.getActive()) {
            int n=e.upgradeMax(s,id).getSecond()+1;
            if (n>e.rankCap(s)-s.getAppLevels().get(id)) continue;
            var cost=e.upgradeCost(s,id,n);
            if (cost.compareTo(s.getWallet())<=0) throw new IllegalStateException("Already affordable");
            rank.offer(id,n,cost);
        }
        return new Goal[]{buy,rank};
    }
    static void run(Path file) {
        try {
            var e = new Engine(RuleSet.Companion.growthV1(),new LiveTuning());
            var base=SaveCodec.INSTANCE.decode(Files.readString(file));
            var args=file.getFileName().toString().replace(".json","").split("-");
            long start=Long.parseLong(args[3]);
            if (Integer.parseInt(args[2])%7!=0) return;
            boolean goals=Boolean.getBoolean("goals");
            boolean ledger=goals || Boolean.getBoolean("ledger");
            boolean trace=Boolean.getBoolean("trace");
            if (trace && !Set.of("Free-154","Spend30-119","Spend100-126","Spend100-161").contains(args[0]+"-"+args[2])) return;
            var relay=StarEvolution.INSTANCE.getRelay();
            if (relay.tier(base)!=2) throw new IllegalArgumentException(file.toString());
            var small=new ArrayList<>(base.getActive());
            for (int j=small.size()-1;j>=0 && small.size()>e.minSlots(base);j--)
                if (!relay.getMembers().contains(small.get(j))) small.remove(j);
            for (var deck:List.of(base.getActive(),small)) {
                if (trace && deck==small) continue;
                var initial=e.setDeck(base,deck,base.getEquipped());
                if (initial==null || relay.tier(initial)!=2) throw new IllegalStateException();
                for (int reach:new int[]{0,2,3,4,5}) {
                    if ((trace || ledger) && reach!=0 && reach!=5) continue;
                    var s=initial;
                    long from=start;
                    for (int session=1;session<=(ledger?2:1);session++) {
                        var offline=BigInteger.ZERO;
                        if (session==2) {
                            from=start+21600000L;
                            var returned=e.settleOfflineWithBonus(s,from-start-900000L,from);
                            s=returned.getState();
                            offline=returned.getPaid();
                        }
                        var targets=goals?goals(e,s):null;
                        long now=from;
                        int moves=0, tried=0,won=0,steps=0,fever=0;
                        var paid=BigInteger.ZERO;
                        var wallet=BigInteger.ZERO;
                        var sources=new BigInteger[7];
                        Arrays.fill(sources,BigInteger.ZERO);
                        int releaseAt=0;
                        while (true) {
                            var previous=s;
                            now+=3000;
                            s=e.startFever(e.tick(s,now),now);
                            if (!e.canSwipe(s,now)) {now=Math.max(now,s.getNextChargeAt());s=e.tick(s,now);}
                            if (now>=from+900000) { s=previous; break; }
                            var choices=ForecastPlanKt.plans(e,s,now);
                            var pending=s.getRhythm().getPlan();
                            var action=e.bestTarget(s,now);
                            if (pending!=null && pending.valid(e,s)) action=pending.getGap();
                            else if (!choices.isEmpty() && choices.get(0).getSecond().getSourceSlot()<=reach && now+3000<from+900000) {
                                action=choices.get(0).getFirst();
                                tried++;
                            }
                            var result=e.swipe(s,action,now,trace);
                            if(ledger) {
                                BigInteger[] items={result.getCatchUpPaid(),result.getReserveAdded(),result.getReserveReleased(),
                                    result.getRecoveryPaid(),result.getLateChainPaid(),result.getFrontierChainPaid(),result.getPrestigeCarryPaid()};
                                for(int k=0;k<items.length;k++) sources[k]=sources[k].add(items[k]);
                                if(result.getReserveReleased().signum()>0) {
                                    if(releaseAt!=0) throw new IllegalStateException("Multiple releases");
                                    releaseAt=moves+1;
                                }
                                if(!s.getWallet().add(result.getWalletPaid()).equals(result.getState().getWallet()))
                                    throw new IllegalStateException("Unreconciled wallet: "+file);
                            }
                            if(trace) {
                                var burst = new ArrayList<String>();
                                for (var beat:result.getBeats()) if (beat instanceof Beat.Burst b) burst.add(b.getValueApp());
                                var row=s.getRows().get(0);
                                for(var r:s.getRows()) if (r.getId()==action) row=r;
                                System.err.printf("%s,%s,%d,%d,%d,%s,%s,%s,%s,%s,%s,%s,%s%n",args[0],args[2],reach,moves,
                                    result.getPlanBonusPermille(),row.getKind(),row.getEvent(),row.getApp(),String.join("+",burst),
                                    result.getEarned().subtract(result.getCatchUpPaid()),result.getWalletPaid(),
                                    result.getMegaBonusOffered(),String.join("+",result.getEffectSources()));
                            }
                            if (result.getPlanBonusPermille()>0) won++;
                            steps+=result.getRelaySteps();
                            if (result.getFever()) fever++;
                            wallet=wallet.add(result.getWalletPaid());
                            paid=paid.add(result.getEarned().subtract(result.getCatchUpPaid()));
                            s=result.getState();
                            moves++;
                            if (goals) for (var g:targets) g.check(e,s,moves);
                        }
                        if(ledger) {
                            var expected=paid.subtract(sources[1]);
                            for(int k=0;k<sources.length;k++) if(k!=1) expected=expected.add(sources[k]);
                            if(!wallet.equals(expected)) throw new IllegalStateException("Unreconciled totals");
                            if (goals) {
                                System.out.printf("%s,%s,%s,%d,%d,%d,%d,%s,%s,%s%n",args[0],args[2],
                                    deck==small?"small":"original",reach,session,moves,won,wallet,targets[0].csv(),targets[1].csv());
                                continue;
                            }
                            System.out.printf("%s,%s,%s,%d,%d,%d,%s,%s,%s,%s,%s,%s,%s,%s,%s,%d,%d,%s%n",
                                args[0],args[2],deck==small?"small":"original",reach,moves,won,paid,wallet,
                                sources[0],sources[1],sources[2],sources[3],sources[4],sources[5],sources[6],releaseAt,session,offline);
                            continue;
                        }
                        System.out.printf("%s,%s,%s,%d,%d,%d,%d,%d,%d,%d,%s,%s%n",args[0],args[2],
                            deck==small?"small":"original",deck.size(),reach,moves,tried,won,steps,fever,paid,wallet);
                    }
                }
            }
        } catch (Exception ex) { throw new RuntimeException(file.toString(),ex); }
    }
    public static void main(String[] args) throws Exception {
        try(var files=Files.list(Path.of(args[0]))) {
            files.filter(p->p.toString().endsWith(".json")).parallel().forEach(RelayDeckWindow::run);
        }
    }
}
