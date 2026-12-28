// Run with groovy and the economy-sim installDist lib/* on the classpath.
import com.graviton94.notificationcleaner.core.*
import java.lang.management.ManagementFactory

def codec = SaveCodec.INSTANCE
def cpu = ManagementFactory.threadMXBean
assert cpu.currentThreadCpuTimeSupported && cpu.threadCpuTimeEnabled
def initial = new Engine().newGame(86400000L,17L,new Backup())
def raw = codec.encode(initial,false,false)
def row = raw.indexOf('"rows":[') + 8
assert row >= 8
def end = raw.indexOf(']',row)
def entries = raw.substring(row,end)
for (int copies in [1,8]) {
    // Repeat a synthetic board to isolate parsing cost. Never play the repeated IDs.
    def sample = codec.decode(raw.substring(0,row) + ([entries]*copies).join(',') + raw.substring(end))
    for (boolean checked in [false,true]) {
        def data = codec.encode(sample,checked,false)
        assert codec.decode(data) == sample
        def times = []
        7.times { batch ->
            long t = cpu.currentThreadCpuTime
            100.times { codec.decode(data) }
            if (batch >= 2) times.add((cpu.currentThreadCpuTime-t)/100000.0)
        }
        println "rows=${sample.rows.size()} checked=$checked bytes=${data.bytes.length} medianCpuUs=${times.sort()[2]}"
    }
}
