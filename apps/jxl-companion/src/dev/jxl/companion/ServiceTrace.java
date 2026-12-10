package dev.jxl.companion;

import java.util.ArrayDeque;

/** Runtime-only history. Raw exceptions, request targets and vendor strings never enter it. */
final class ServiceTrace {
    enum Event {
        START("Service started"), STOP("Service stopped"), NETWORK("Private interface unavailable"),
        LISTEN("TLS listener started"), LOST("TLS listener closed"), PORT("Listener port in use"),
        TLS("Secure listener setup failed"), BIND("Binding XT"), READY("XT callbacks registered"),
        FAILURE("XT operation or connection failed"), REJECT("Hardware request rejected"),
        ACCEPT("Binder accepted command"), MATCH("Vendor readback matched");
        final String label;
        Event(String label) { this.label=label; }
    }
    private static final class Entry {
        final Event event;
        final long first;
        int count=1;
        Entry(Event event,long first) { this.event=event; this.first=first; }
    }
    private final ArrayDeque<Entry> history=new ArrayDeque<>();
    synchronized void add(Event event,long now) {
        Entry last=history.peekLast();
        if (last!=null && last.event==event) { last.count++; return; }
        if (history.size()==12) history.removeFirst();
        history.addLast(new Entry(event,now));
    }
    synchronized String report(long now) {
        StringBuilder s=new StringBuilder();
        for (java.util.Iterator<Entry> it=history.descendingIterator();it.hasNext();) {
            Entry e=it.next();
            s.append("\n").append(Math.max(0,now-e.first)/1000).append(" s ago · ").append(e.event.label);
            if (e.count>1) s.append(" ×").append(e.count);
        }
        return s.toString();
    }
}
