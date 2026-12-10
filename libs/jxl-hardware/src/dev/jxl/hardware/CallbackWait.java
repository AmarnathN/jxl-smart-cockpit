package dev.jxl.hardware;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

final class CallbackWait {
    static <T> T until(BlockingQueue<T> events, long deadlineNanos, String timeout)
            throws InterruptedException {
        long remaining = deadlineNanos - System.nanoTime();
        T event = remaining > 0 ? events.poll(remaining, TimeUnit.NANOSECONDS) : null;
        if (event == null) throw new IllegalStateException(timeout);
        return event;
    }

    private CallbackWait() {}
}
