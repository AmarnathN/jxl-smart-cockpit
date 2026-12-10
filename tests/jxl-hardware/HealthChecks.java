package dev.jxl.companion;

public final class HealthChecks {
    public static void main(String[] args) {
        ServiceHealth live=new ServiceHealth(true,false,true,true,true,2,0,5000);
        assert live.headline().equals("JXL connected");
        assert live.report(8200,true).contains("Last callback · 3 s ago");
        assert ServiceHealth.STOPPED.report(0,false).contains("Last callback · None");
        assert new ServiceHealth(true,true,false,true,false,0,0,-1).headline().contains("Simulated");
        ServiceTrace trace=new ServiceTrace();
        trace.add(ServiceTrace.Event.PORT,100);
        trace.add(ServiceTrace.Event.PORT,200);
        assert trace.report(1200).contains("1 s ago · Listener port in use ×2");
        for(int i=0;i<16;i++) trace.add(i%2==0?ServiceTrace.Event.BIND:ServiceTrace.Event.FAILURE,2000+i);
        assert !trace.report(3000).contains("Listener port");
        assert trace.report(3000).trim().split("\n").length==12;
        System.out.println("Health status and bounded diagnostic trace passed");
    }
}
