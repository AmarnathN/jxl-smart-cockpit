package dev.jxl.hardware;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

public final class HardwareChecks {
    private static void expect(Class<? extends Exception> type, Runnable action) {
        try {
            action.run();
            throw new AssertionError("Expected " + type.getSimpleName());
        } catch (Exception error) {
            if (!type.isInstance(error)) throw error;
        }
    }

    public static void main(String[] args) throws Exception {
        assert XtWire.transaction(Operations.VOLUME) == 46;
        assert XtWire.transaction(Operations.FM_TUNE) == 15;
        assert XtWire.transaction(Operations.BT_STATUS) == 28;
        assert XtWire.fmArgument(875) == 8750 && XtWire.fmArgument(1080) == 10800;
        expect(IllegalArgumentException.class, () -> XtWire.fmArgument(874));
        expect(IllegalArgumentException.class, () -> XtWire.fmArgument(1081));
        expect(UnsupportedOperationException.class, () -> XtWire.transaction(Operations.MUTE));

        VolumePair pair = new VolumePair();
        assert !pair.add(2, 1) && pair.add(1, 7);
        HardwareState baseline = pair.state(1000);
        assert !baseline.muted && baseline.level == 7;
        assert baseline.isFresh(16000) && !baseline.isFresh(16001) && !baseline.isFresh(999);
        expect(IllegalStateException.class, () -> pair.add(1, 8));
        expect(IllegalStateException.class, () -> new VolumePair().add(2, 10));
        expect(IllegalStateException.class, () -> new VolumePair().add(1, -1));

        VolumeTrial trial = new VolumeTrial();
        expect(IllegalStateException.class, () -> trial.approve(baseline, 20000));
        trial.approve(baseline, 1000);
        expect(IllegalStateException.class, () -> trial.target(Operations.STEP_UP, new HardwareState(6, 1, 1000)));
        HardwareState target = trial.target(Operations.STEP_UP, baseline);
        assert target.level == 8;
        trial.verified(Operations.STEP_UP, target);
        expect(IllegalStateException.class, () -> trial.target(Operations.STEP_UP, target));
        assert trial.target(Operations.RESTORE, target).matches(baseline);
        trial.verified(Operations.RESTORE, baseline);
        expect(IllegalStateException.class, () -> trial.target(Operations.RESTORE, target));
        trial.approve(baseline, 1000);
        HardwareState muted = trial.target(Operations.MUTE, baseline);
        assert muted.muted && muted.level == 7;
        trial.verified(Operations.MUTE, muted);
        assert !trial.target(Operations.RESTORE, muted).muted;

        VolumeTrial recovered = new VolumeTrial();
        expect(IllegalStateException.class, () -> recovered.recover(7, Operations.STEP_UP, baseline, 1000));
        expect(IllegalStateException.class, () -> recovered.recover(7, Operations.STEP_UP, target, 18000));
        recovered.recover(7, Operations.STEP_UP, target, 1000);
        assert recovered.target(Operations.RESTORE, target).matches(baseline);
        expect(IllegalStateException.class, () -> recovered.target(Operations.RESTORE, muted));
        expect(IllegalStateException.class, () -> recovered.acknowledgeBaseline(7, target, 1000));
        recovered.acknowledgeBaseline(7, baseline, 1000);
        recovered.approve(baseline, 1000);
        assert !VolumeTrial.matchesJournal(7, null, muted, 1000);
        assert VolumeTrial.matchesJournal(7, Operations.MUTE, muted, 1000);
        RequestGate gate = new RequestGate();
        assert !gate.begin(Operations.FM_NEXT);
        gate.approve(Operations.FM_NEXT);
        assert !gate.begin(Operations.BT_NEXT);
        assert gate.begin(Operations.FM_NEXT);
        assert !gate.begin(Operations.VOLUME);
        expect(IllegalStateException.class, () -> gate.approve(Operations.FM_NEXT));
        gate.complete();
        assert !gate.begin(Operations.FM_NEXT);
        gate.approve(Operations.MUTE);
        gate.close();
        assert !gate.begin(Operations.MUTE) && !gate.begin(Operations.VOLUME);
        assert new RequestGate().begin(Operations.VOLUME);

        ArrayBlockingQueue<Integer> events = new ArrayBlockingQueue<>(1);
        events.add(7);
        assert CallbackWait.until(events, System.nanoTime() + TimeUnit.SECONDS.toNanos(1), "timeout") == 7;
        try {
            CallbackWait.until(events, System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(10), "expected timeout");
            throw new AssertionError("Callback timeout missing");
        } catch (IllegalStateException error) {
            assert "expected timeout".equals(error.getMessage());
        }
        System.out.println("Hardware library contract, bounds, state, admission, freshness and timeout checks passed.");
    }
}
