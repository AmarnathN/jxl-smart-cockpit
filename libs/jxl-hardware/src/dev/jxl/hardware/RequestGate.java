package dev.jxl.hardware;

/** Main-thread admission and one-shot write authorization for a connection. */
final class RequestGate {
    private boolean closed, busy;
    private Operations approval;

    boolean isBusy() { return busy; }

    void approve(Operations operation) {
        if (closed || busy || !operation.changesState) {
            throw new IllegalStateException("Operation unavailable");
        }
        approval = operation;
    }

    boolean begin(Operations operation) {
        if (closed || busy || (operation.changesState && approval != operation)) return false;
        approval = null;
        busy = true;
        return true;
    }

    void complete() { busy = false; }

    void close() {
        closed = true;
        busy = false;
        approval = null;
    }
}
