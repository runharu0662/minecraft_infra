package net.runharu.rankings;
import org.junit.Test;
import static org.junit.Assert.*;
public class TickTelemetryTest {
    @Test public void realIntervalsReportLagAndRollingWindowRecovers() {
        TickTelemetry t = new TickTelemetry();
        long now = 0;
        t.record(now);
        for (int i=0;i<100;i++) t.record(now += 100_000_000);
        assertEquals(10, t.tps(), 0.00001);
        for (int i=0;i<100;i++) t.record(now += 50_000_000);
        assertEquals(20, t.tps(), 0.00001);
    }
    @Test public void shortCatchupBurstsDoNotClaimMoreThanTwentyTps() {
        TickTelemetry t = new TickTelemetry();
        t.record(100);t.record(100_000_100);
        assertEquals(10,t.tps(),0.00001);
        t.reset();t.record(100);t.record(1_000_100);
        assertEquals(20,t.tps(),0.00001);
    }
    @Test public void msptUsesWorkTimeNotTickSpacingAndSkipsUnusedSlots() {
        assertEquals(15,TickTelemetry.mspt(new long[]{10_000_000,20_000_000,0}),0.00001);
        assertEquals(0,TickTelemetry.mspt(new long[]{0,0}),0.00001);
    }
}
