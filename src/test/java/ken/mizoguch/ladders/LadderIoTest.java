package ken.mizoguch.ladders;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link LadderIo}.
 */
class LadderIoTest {

    @Test
    void addressAndCommentAccessors() {
        LadderIo io = new LadderIo("address");

        assertEquals("address", io.getAddress());
        assertEquals("", io.getComment());
        io.setComment("comment");
        assertEquals("comment", io.getComment());
        io.setAddress("other");
        assertEquals("other", io.getAddress());
        assertEquals(0.0, io.getValue());
    }

    @Test
    void setValueMakesARisingEdge() {
        LadderIo io = new LadderIo("rising");

        assertFalse(io.isLd());
        assertTrue(io.setValue(1.0));
        assertTrue(io.isLd());
        assertTrue(io.isLdRising());
        assertFalse(io.isLdFalling());
        // the edge is only answered by the cycle which makes it
        io.checkEdge();
        assertFalse(io.isLdRising());
        assertFalse(io.isLdFalling());
    }

    @Test
    void setValueMakesAFallingEdge() {
        LadderIo io = new LadderIo("falling");

        io.setValue(1.0);
        assertFalse(io.setValue(0.0));
        assertFalse(io.isLd());
        assertFalse(io.isLdRising());
        assertTrue(io.isLdFalling());
        io.checkEdge();
        assertFalse(io.isLdFalling());
    }

    @Test
    @SuppressWarnings("deprecation")
    void deprecatedCheckEdgeUsesTheSameEdge() {
        LadderIo io = new LadderIo("edge");

        io.setValue(1.0);
        assertTrue(io.isLdRising());
        io.chehckEdge();
        assertFalse(io.isLdRising());

        io.setValue(0.0);
        assertTrue(io.isLdFalling());
        io.checkEdge();
        assertFalse(io.isLdFalling());
    }

    @Test
    void setValueNotUsesTheDefaultValueOfLd() {
        LadderIo io = new LadderIo("not");

        io.setValueNot(1.0);
        assertTrue(io.isLd());
        io.resetValue();
        assertTrue(io.isLd());
        assertEquals(0.0, io.getValue());
        // a value made by setValue uses false as the default value of ld
        io.setValue(2.0);
        io.resetValue();
        assertFalse(io.isLd());
    }

    @Test
    void counterIsResetByAZeroValue() {
        LadderIo io = new LadderIo("counter");

        assertFalse(io.setValueCounter(1.0, 3.0));
        assertEquals(1.0, io.getCumulativeValue());
        assertFalse(io.setValueCounter(1.0, 3.0));
        assertTrue(io.setValueCounter(1.0, 3.0));
        assertEquals(3.0, io.getCumulativeValue());
        assertFalse(io.setValueCounter(0.0, 3.0));
        assertEquals(0.0, io.getCumulativeValue());
        // the count starts again
        assertFalse(io.setValueCounter(1.0, 3.0));
        assertEquals(1.0, io.getCumulativeValue());
    }

    @Test
    void timerIsResetByAZeroValue() {
        LadderIo io = new LadderIo("timer");

        assertFalse(io.setValueTimer(1.0, 10.0, 5000000L));
        assertTrue(io.setValueTimer(1.0, 10.0, 5000000L));
        assertFalse(io.setValueTimer(0.0, 10.0, 5000000L));
        assertEquals(0.0, io.getCumulativeValue());
    }

    @Test
    void setScriptWithoutWebEngineIsRefused() {
        LadderIo io = new LadderIo("script");

        assertFalse(io.setScript("value();"));
        assertFalse(io.setScript(null));
        io.setWebEngineState(null, null);
        assertFalse(io.setScript("value();"));
        assertEquals(0.0, io.getValue());
    }

    @Test
    void scriptLengthGuard() {
        assertTrue(LadderIo.isScriptLengthAcceptable(0, 0));
        assertTrue(LadderIo.isScriptLengthAcceptable(0, LadderIo.LADDER_IO_SCRIPT_MAX_LENGTH - 1));
        assertFalse(LadderIo.isScriptLengthAcceptable(0, LadderIo.LADDER_IO_SCRIPT_MAX_LENGTH));
        assertFalse(LadderIo.isScriptLengthAcceptable(LadderIo.LADDER_IO_SCRIPT_MAX_LENGTH, 1));
    }

    @Test
    void cycledFlag() {
        LadderIo io = new LadderIo("cycled");

        assertFalse(io.isCycled());
        io.setCycled(true);
        assertTrue(io.isCycled());
    }

    @Test
    void edgeCoilMethodsKeepValueAlignedWithLdAndAvoidStartupFallingNotPulse() {
        LadderIo rising = new LadderIo("rising_coil");
        assertFalse(rising.setValueRising(0.0));
        assertFalse(rising.isLd());
        assertEquals(0.0, rising.getValue());
        assertTrue(rising.setValueRising(1.0));
        assertTrue(rising.isLd());
        assertEquals(1.0, rising.getValue());
        assertFalse(rising.setValueRising(1.0));
        assertFalse(rising.isLd());
        assertEquals(0.0, rising.getValue());

        LadderIo risingNot = new LadderIo("rising_not_coil");
        assertFalse(risingNot.setValueRisingNot(0.0));
        assertFalse(risingNot.isLd());
        assertEquals(0.0, risingNot.getValue());
        assertTrue(risingNot.setValueRisingNot(0.0));
        assertTrue(risingNot.isLd());
        assertEquals(1.0, risingNot.getValue());

        LadderIo falling = new LadderIo("falling_coil");
        assertFalse(falling.setValueFalling(1.0));
        assertFalse(falling.isLd());
        assertEquals(0.0, falling.getValue());
        falling.setValueFalling(0.0);
        assertTrue(falling.isLd());
        assertEquals(1.0, falling.getValue());
        assertTrue(falling.setValueFalling(0.0));
        assertFalse(falling.isLd());
        assertEquals(0.0, falling.getValue());

        LadderIo fallingNot = new LadderIo("falling_not_coil");
        assertFalse(fallingNot.setValueFallingNot(0.0));
        assertTrue(fallingNot.isLd());
        assertEquals(1.0, fallingNot.getValue());
        assertTrue(fallingNot.setValueFallingNot(1.0));
        assertFalse(fallingNot.isLd());
        assertEquals(0.0, fallingNot.getValue());
    }

    @Test
    void nonFiniteValuesNeverEnergizeLd() {
        LadderIo io = new LadderIo("non_finite");

        io.setValue(1.0);
        assertTrue(io.isLd());
        assertFalse(io.setValue(Double.NaN));
        assertFalse(io.isLd());

        io.setValue(1.0);
        assertFalse(io.setValue(Double.POSITIVE_INFINITY));
        assertFalse(io.isLd());

        io.setValue(1.0);
        assertFalse(io.setValue(Double.NEGATIVE_INFINITY));
        assertFalse(io.isLd());
    }

    @Test
    void timerAndCounterCumulativeValueClampsAtPreset() {
        LadderIo tim = new LadderIo("T0");
        assertFalse(tim.setValueTimer(1.0, 100.0, 60_000_000L));
        assertEquals(60.0, tim.getCumulativeValue(), 1e-6);
        assertTrue(tim.setValueTimer(1.0, 100.0, 80_000_000L));
        assertEquals(100.0, tim.getCumulativeValue(), 1e-6);
        assertTrue(tim.setValueTimer(1.0, 100.0, 500_000_000L));
        assertEquals(100.0, tim.getCumulativeValue(), 1e-6);
        assertFalse(tim.setValueTimer(0.0, 100.0, 10_000_000L));
        assertEquals(0.0, tim.getCumulativeValue(), 1e-6);

        LadderIo timNot = new LadderIo("T1");
        assertTrue(timNot.setValueTimerNot(1.0, 50.0, 20_000_000L));
        assertEquals(20.0, timNot.getCumulativeValue(), 1e-6);
        assertFalse(timNot.setValueTimerNot(1.0, 50.0, 90_000_000L));
        assertEquals(50.0, timNot.getCumulativeValue(), 1e-6);
        assertFalse(timNot.setValueTimerNot(1.0, 50.0, 90_000_000L));
        assertEquals(50.0, timNot.getCumulativeValue(), 1e-6);

        LadderIo cnt = new LadderIo("C0");
        assertFalse(cnt.setValueCounter(1.0, 2.0));
        assertEquals(1.0, cnt.getCumulativeValue(), 1e-6);
        assertTrue(cnt.setValueCounter(1.0, 2.0));
        assertEquals(2.0, cnt.getCumulativeValue(), 1e-6);
        assertTrue(cnt.setValueCounter(1.0, 2.0));
        assertEquals(2.0, cnt.getCumulativeValue(), 1e-6);

        LadderIo cntNot = new LadderIo("C1");
        assertTrue(cntNot.setValueCounterNot(1.0, 2.0));
        assertEquals(1.0, cntNot.getCumulativeValue(), 1e-6);
        assertFalse(cntNot.setValueCounterNot(1.0, 2.0));
        assertEquals(2.0, cntNot.getCumulativeValue(), 1e-6);
        assertFalse(cntNot.setValueCounterNot(1.0, 2.0));
        assertEquals(2.0, cntNot.getCumulativeValue(), 1e-6);
    }

    @Test
    void setValueClearsTimerAndCounterCumulativeProgress() {
        LadderIo cnt = new LadderIo("C0");
        assertFalse(cnt.setValueCounter(1.0, 5.0));
        assertFalse(cnt.setValueCounter(1.0, 5.0));
        assertEquals(2.0, cnt.getCumulativeValue(), 1e-6);
        assertFalse(cnt.setValue(0.0));
        assertEquals(0.0, cnt.getCumulativeValue(), 1e-6);

        LadderIo completed = new LadderIo("C2");
        completed.setValueCounter(1.0, 2.0);
        assertTrue(completed.setValueCounter(1.0, 2.0));
        assertEquals(2.0, completed.getCumulativeValue(), 1e-6);
        // Simulate double-click / F8 reset while stopped or running
        assertFalse(completed.setValue(0.0));
        assertEquals(0.0, completed.getValue(), 1e-6);
        assertEquals(0.0, completed.getCumulativeValue(), 1e-6);
        // Must require all 2 counts again
        assertFalse(completed.setValueCounter(1.0, 2.0));
        assertEquals(1.0, completed.getCumulativeValue(), 1e-6);
        assertTrue(completed.setValueCounter(1.0, 2.0));

        LadderIo cntNot = new LadderIo("C3");
        assertTrue(cntNot.setValueCounterNot(1.0, 3.0));
        assertTrue(cntNot.setValueCounterNot(1.0, 3.0));
        assertFalse(cntNot.setValueCounterNot(1.0, 3.0));
        assertEquals(3.0, cntNot.getCumulativeValue(), 1e-6);
        assertTrue(cntNot.setValueNot(1.0));
        assertEquals(0.0, cntNot.getCumulativeValue(), 1e-6);
    }

    @Test
    void offDelayAndRetentiveTimersBehaveCorrectly() {
        LadderIo tof = new LadderIo("T10");
        // Idle remains OFF with 0 elapsed
        assertFalse(tof.setValueTimerOff(0.0, 100.0, 20_000_000L));
        assertEquals(0.0, tof.getCumulativeValue(), 1e-6);
        // Rung TRUE turns output ON immediately and resets elapsed
        assertTrue(tof.setValueTimerOff(1.0, 100.0, 20_000_000L));
        assertEquals(0.0, tof.getCumulativeValue(), 1e-6);
        // Rung FALSE counts down while keeping output ON
        assertTrue(tof.setValueTimerOff(0.0, 100.0, 40_000_000L));
        assertEquals(40.0, tof.getCumulativeValue(), 1e-6);
        // Re-triggering TRUE resets elapsed countdown
        assertTrue(tof.setValueTimerOff(1.0, 100.0, 20_000_000L));
        assertEquals(0.0, tof.getCumulativeValue(), 1e-6);
        // Falling again expires after preset
        assertTrue(tof.setValueTimerOff(0.0, 100.0, 60_000_000L));
        assertFalse(tof.setValueTimerOff(0.0, 100.0, 60_000_000L));
        assertEquals(100.0, tof.getCumulativeValue(), 1e-6);
        assertEquals(0.0, tof.getValue(), 1e-6);

        LadderIo rto = new LadderIo("T11");
        // Accumulates while TRUE
        assertFalse(rto.setValueTimerRetentive(1.0, 100.0, 40_000_000L));
        assertEquals(40.0, rto.getCumulativeValue(), 1e-6);
        // Retains accumulated value when rung turns FALSE
        assertFalse(rto.setValueTimerRetentive(0.0, 100.0, 50_000_000L));
        assertEquals(40.0, rto.getCumulativeValue(), 1e-6);
        // Resumes accumulation and latches ON upon reaching preset
        assertTrue(rto.setValueTimerRetentive(1.0, 100.0, 80_000_000L));
        assertEquals(100.0, rto.getCumulativeValue(), 1e-6);
        assertEquals(1.0, rto.getValue(), 1e-6);
        // Retains ON output even after rung turns FALSE
        assertTrue(rto.setValueTimerRetentive(0.0, 100.0, 20_000_000L));
        // Only RES / resetValue clears RTO
        assertFalse(rto.resetValue());
        assertEquals(0.0, rto.getCumulativeValue(), 1e-6);
        assertEquals(0.0, rto.getValue(), 1e-6);
    }

    @Test
    void pulseAndBlinkTimersBehaveCorrectly() {
        LadderIo tp = new LadderIo("T20");
        // Rising edge starts pulse even while rung drops immediately afterward
        assertTrue(tp.setValueTimerPulse(1.0, 100.0, 20_000_000L));
        assertEquals(20.0, tp.getCumulativeValue(), 1e-6);
        assertTrue(tp.setValueTimerPulse(0.0, 100.0, 30_000_000L));
        assertEquals(50.0, tp.getCumulativeValue(), 1e-6);
        // Non-retriggerable while active; expires at 100ms
        assertTrue(tp.setValueTimerPulse(1.0, 100.0, 30_000_000L));
        assertEquals(80.0, tp.getCumulativeValue(), 1e-6);
        assertFalse(tp.setValueTimerPulse(1.0, 100.0, 30_000_000L));
        assertEquals(100.0, tp.getCumulativeValue(), 1e-6);
        // Must go FALSE before a new rising edge can start another pulse
        assertFalse(tp.setValueTimerPulse(1.0, 100.0, 20_000_000L));
        assertFalse(tp.setValueTimerPulse(0.0, 100.0, 10_000_000L));
        assertTrue(tp.setValueTimerPulse(1.0, 100.0, 10_000_000L));
        assertEquals(10.0, tp.getCumulativeValue(), 1e-6);
        // setValue resets prevEdgeInput_ as well
        assertFalse(tp.setValue(0.0));
        assertEquals(0.0, tp.getCumulativeValue(), 1e-6);
        assertTrue(tp.setValueTimerPulse(1.0, 50.0, 10_000_000L));

        LadderIo blink = new LadderIo("T21");
        assertTrue(blink.setValueTimerBlink(1.0, 100.0, 50.0, 20_000_000L));
        assertEquals(0.0, blink.getCumulativeValue(), 1e-6);
        assertTrue(blink.setValueTimerBlink(1.0, 100.0, 50.0, 60_000_000L));
        assertEquals(60.0, blink.getCumulativeValue(), 1e-6);
        // Transitions into OFF phase at 100..150ms
        assertFalse(blink.setValueTimerBlink(1.0, 100.0, 50.0, 60_000_000L));
        assertEquals(120.0, blink.getCumulativeValue(), 1e-6);
        // Wraps back to ON phase
        assertTrue(blink.setValueTimerBlink(1.0, 100.0, 50.0, 40_000_000L));
        assertEquals(10.0, blink.getCumulativeValue(), 1e-6);
        // Rung FALSE resets cycle
        assertFalse(blink.setValueTimerBlink(0.0, 100.0, 50.0, 20_000_000L));
        assertEquals(0.0, blink.getCumulativeValue(), 1e-6);
    }

    @Test
    void downAndUpDownCountersBehaveCorrectly() {
        LadderIo ctd = new LadderIo("C20");
        assertFalse(ctd.setValueCounterDown(0.0, 1.0, 3.0));
        assertEquals(3.0, ctd.getCumulativeValue(), 1e-6);
        assertFalse(ctd.setValueCounterDown(1.0, 0.0, 3.0));
        assertEquals(2.0, ctd.getCumulativeValue(), 1e-6);
        assertFalse(ctd.setValueCounterDown(1.0, 0.0, 3.0));
        assertEquals(1.0, ctd.getCumulativeValue(), 1e-6);
        assertTrue(ctd.setValueCounterDown(1.0, 0.0, 3.0));
        assertEquals(0.0, ctd.getCumulativeValue(), 1e-6);
        // Remains clamped at 0
        assertTrue(ctd.setValueCounterDown(1.0, 0.0, 3.0));
        assertEquals(0.0, ctd.getCumulativeValue(), 1e-6);

        LadderIo ctud = new LadderIo("C21");
        assertFalse(ctud.setValueCounterUpDown(1.0, 0.0, 2.0));
        assertEquals(1.0, ctud.getCumulativeValue(), 1e-6);
        assertTrue(ctud.setValueCounterUpDown(1.0, 0.0, 2.0));
        assertEquals(2.0, ctud.getCumulativeValue(), 1e-6);
        // Count-down drops below preset and clamps at 0
        assertFalse(ctud.setValueCounterUpDown(0.0, 1.0, 2.0));
        assertEquals(1.0, ctud.getCumulativeValue(), 1e-6);
        assertFalse(ctud.setValueCounterUpDown(0.0, 1.0, 2.0));
        assertEquals(0.0, ctud.getCumulativeValue(), 1e-6);
        assertFalse(ctud.setValueCounterUpDown(0.0, 1.0, 2.0));
        assertEquals(0.0, ctud.getCumulativeValue(), 1e-6);
    }

    @Test
    void pidRampAndLowPassFilterBehaveCorrectlyAndResetOnDisable() {
        LadderIo pid = new LadderIo("MV0");
        // Scan 1 (100ms = 0.1s): SV=10, PV=0, err=10; kp=2, ki=1, kd=0.5 (first scan D=0) -> 2*10 + 1*10*0.1 = 21.0
        assertTrue(pid.setValuePid(true, 0.0, 10.0, 2.0, 1.0, 0.5, 0.0, 100.0, true, 100_000_000L));
        assertEquals(21.0, pid.getValue(), 1e-6);
        // Scan 2: PV jumps to 5 -> err=5, P=10, I=1.0+0.5=1.5, D=0.5*(5-10)/0.1=-25 -> -13.5, clamped at 0.0
        assertFalse(pid.setValuePid(true, 5.0, 10.0, 2.0, 1.0, 0.5, 0.0, 100.0, true, 100_000_000L));
        assertEquals(0.0, pid.getValue(), 1e-6);
        // Disable resets PID integral & initialized state
        pid.setValuePid(false, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, false, 100_000_000L);
        assertTrue(pid.setValuePid(true, 0.0, 10.0, 2.0, 1.0, 0.5, 0.0, 100.0, true, 100_000_000L));
        assertEquals(21.0, pid.getValue(), 1e-6);
        // Manual setValue also resets PID internal state
        pid.setValue(0.0);
        assertTrue(pid.setValuePid(true, 0.0, 10.0, 2.0, 1.0, 0.5, 0.0, 100.0, true, 100_000_000L));
        assertEquals(21.0, pid.getValue(), 1e-6);

        LadderIo ramp = new LadderIo("RMP0");
        assertTrue(ramp.setValueRamp(true, 0.0, 100.0, 100.0, 25_000_000L));
        assertEquals(25.0, ramp.getValue(), 1e-6);
        assertTrue(ramp.setValueRamp(true, 0.0, 100.0, 100.0, 50_000_000L));
        assertEquals(75.0, ramp.getValue(), 1e-6);
        assertTrue(ramp.setValueRamp(true, 0.0, 100.0, 100.0, 50_000_000L));
        assertEquals(100.0, ramp.getValue(), 1e-6);
        ramp.setValueRamp(false, 0.0, 100.0, 100.0, 10_000_000L);
        assertEquals(0.0, ramp.getCumulativeValue(), 1e-6);

        LadderIo lpf = new LadderIo("LPF0");
        // First active sample seeds directly with input
        assertTrue(lpf.setValueLowPassFilter(true, 10.0, 90.0, 10_000_000L));
        assertEquals(10.0, lpf.getValue(), 1e-6);
        // Second sample: dt=10ms, tau=90ms -> alpha=0.1 -> 10 + 0.1*(110 - 10) = 20.0
        assertTrue(lpf.setValueLowPassFilter(true, 110.0, 90.0, 10_000_000L));
        assertEquals(20.0, lpf.getValue(), 1e-6);
        // Disabling LPF clears initialization so next active scan re-seeds cleanly
        lpf.setValueLowPassFilter(false, 0.0, 90.0, 10_000_000L);
        assertTrue(lpf.setValueLowPassFilter(true, 55.0, 90.0, 10_000_000L));
        assertEquals(55.0, lpf.getValue(), 1e-6);
    }

    @Test
    void readSnapshotReturnsMutuallyConsistentValueAndFlags() {
        LadderIo io = new LadderIo("SNAP0");
        io.setValue(1.0);
        LadderIo.Snapshot s1 = io.readSnapshot();
        assertEquals(1.0, s1.value(), 1e-9);
        assertTrue(s1.ld());
        assertTrue(s1.rising());
        assertFalse(s1.falling());

        io.setValue(0.0);
        LadderIo.Snapshot s2 = io.readSnapshot();
        assertEquals(0.0, s2.value(), 1e-9);
        assertFalse(s2.ld());
        assertFalse(s2.rising());
        assertTrue(s2.falling());
    }
}
