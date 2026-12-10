package dev.jxl.companion;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import dev.jxl.protocol.LocalHttp;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class SetupActivity extends Activity {
    private final Handler main = new Handler();
    private TextView status, guide, manual, localIdentity, pinLabel, report;
    private final LinearLayout[] pages = new LinearLayout[3];
    private final Button[] tabs = new Button[3];
    private ScrollView scroll;
    private Spinner interfaces;
    private android.widget.CheckBox engineering, simulation;
    private Button start, stop, regenerate, refresh;
    private String buildLabel;
    private int page;
    private static final int BACK = 0xff151b1d, SURFACE = 0xff242d30, ACCENT = 0xff96d9c9;
    private android.widget.ImageView qr;
    private SecureApi issuer;
    private TextView browserStatus;
    private String displayedCode;
    private Button copyIp, copyPin, copyCode;


    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(BACK);
        getWindow().setNavigationBarColor(BACK);
        try {
            buildLabel = "JXL Companion " + getPackageManager().getPackageInfo(getPackageName(),0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { buildLabel="JXL Companion"; }
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0) buildLabel += " · Developer";
        LinearLayout shell = column();
        shell.setBackgroundColor(BACK);
        shell.setPadding(dp(16),dp(8),dp(16),0);
        setContentView(shell);
        text(shell,buildLabel,18).setTextColor(ACCENT);
        LinearLayout nav = new LinearLayout(this);
        shell.addView(nav);
        String[] titles = {"Overview","Pairing","Diagnostics"};
        for (int i=0;i<titles.length;i++) {
            final int index=i;
            Button tab = new Button(this, null, android.R.attr.borderlessButtonStyle);
            tab.setText(titles[i]); tab.setAllCaps(false); tab.setMinWidth(0); tab.setMinimumWidth(0);
            tab.setPadding(dp(2),0,dp(2),0);
            tab.setOnClickListener(v -> showPage(index));
            nav.addView(tab,new LinearLayout.LayoutParams(0,dp(48),1));
            tabs[i]=tab;
        }
        scroll=new ScrollView(this);
        shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout body=column();
        scroll.addView(body);
        for (int i=0;i<pages.length;i++) { pages[i]=column(); body.addView(pages[i]); }

        LinearLayout overview=pages[0];
        boolean wide=getResources().getConfiguration().screenWidthDp>=720;
        if (wide) overview.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout summary=card(overview);
        status=text(summary,"Service status",24);
        guide=text(summary,"",16);
        button(summary,"Connection diagnostics",()->showPage(2));
        LinearLayout network=card(overview);
        if (wide) {
            LinearLayout.LayoutParams left=new LinearLayout.LayoutParams(0,-2,1);
            left.setMarginEnd(dp(12));
            summary.setLayoutParams(left);
            network.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        }
        text(network,"Private network",20);
        interfaces=spinner(network,addresses());
        interfaces.setContentDescription("Private interface address");
        selectSavedInterface();
        refresh=button(network,"Refresh addresses",()->{
            interfaces.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,addresses()));
            selectSavedInterface();
        });
        simulation=new android.widget.CheckBox(this);
        simulation.setText("Use simulated car for paired Smart Cockpit");
        simulation.setChecked(getSharedPreferences("startup",MODE_PRIVATE).getBoolean("simulation",(getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0));
        network.addView(simulation);
        engineering=new android.widget.CheckBox(this);
        engineering.setText("Enable parked audio qualification");
        engineering.setChecked(getSharedPreferences("startup",MODE_PRIVATE).getBoolean("qualification",false));
        network.addView(engineering);
        simulation.setOnCheckedChangeListener((button,checked)->engineering.setEnabled(!checked && !CompanionService.running));
        LinearLayout enrollment=card(pages[1]);
        text(enrollment,"Pair Smart Cockpit",22);
        text(enrollment,"While parked, scan the code from Settings → Connection on your controller.",16);
        regenerate=button(enrollment,"Generate / regenerate code",()-> new AlertDialog.Builder(this)
            .setTitle("Parked pairing").setMessage("Confirm the vehicle is parked or this is a bench setup.")
            .setNegativeButton("Cancel",null).setPositiveButton("Generate",(dialog,id)->generate()).show());
        qr = new android.widget.ImageView(this);
        qr.setMaxHeight(dp(280)); qr.setAdjustViewBounds(true); qr.setContentDescription("Companion enrollment QR code");
        enrollment.addView(qr,new LinearLayout.LayoutParams(-1,-2));
        localIdentity=text(enrollment,"",16);
        copyIp=button(enrollment,"Copy private IP",()->copyIdentity(false));
        pinLabel=text(enrollment,"",16);
        copyPin=button(enrollment,"Copy SHA-256 fingerprint",()->copyIdentity(true));
        manual=text(enrollment,"",16);
        copyCode=button(enrollment,"Copy one-time code",()->{
            String pin = codeAvailable() ? issuer.authority.manualCode(android.os.SystemClock.elapsedRealtime()) : null;
            if (pin != null) copy("One-time code",pin);
        });
        button(enrollment,"Copy token for mobile manual setup",()-> {
            if (codeAvailable()) copy("Mobile setup token",displayedCode);
        });
        copyIp.setEnabled(false);
        copyPin.setEnabled(false);
        copyCode.setEnabled(false);
        browserStatus=text(enrollment,"Browser access",16);
        button(enrollment,"Export public JXL certificate",()-> new AlertDialog.Builder(this)
            .setTitle("Parked browser setup").setMessage("Save the public certificate for offline browser provisioning?")
            .setNegativeButton("Cancel",null).setPositiveButton("Export",(d,w)->startActivityForResult(
                new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_TITLE,"jxl-identity.cer"),731)).show());
        button(enrollment,"Import browser server certificate",()-> new AlertDialog.Builder(this)
            .setTitle("Parked browser setup").setMessage("Choose the signed server certificate for this JXL and the selected private IP. Restart Companion to apply.")
            .setNegativeButton("Cancel",null).setPositiveButton("Choose",(d,w)->startActivityForResult(
                new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),732)).show());
        LinearLayout diagnostics=card(pages[2]);
        text(diagnostics,"Connection diagnostics",22);
        report=text(diagnostics,"",16);
        report.setLineSpacing(dp(4),1);
        button(diagnostics,"Copy status report",()->{
            android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);
            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("JXL status",diagnosticReport()));
            notice("Status report copied");
        });

        start=button(network, "Start Companion", () -> {
            Object ip = interfaces.getSelectedItem();
            if (ip == null) {
                notice("Join the private hotspot, then refresh addresses.");
                return;
            }
            if (CompanionService.running) return;
            try {
                NetworkInterface selected = NetworkInterface.getByInetAddress(InetAddress.getByName(ip.toString()));
                if (selected != null && getSharedPreferences("startup", MODE_PRIVATE).edit()
                        .putString("interface", selected.getName()).putString("address", ip.toString())
                        .putBoolean("simulation", simulation.isChecked())
                        .putBoolean("qualification", !simulation.isChecked() && engineering.isChecked()).commit()) {
                    startForegroundService(new Intent(this, CompanionService.class));
                } else notice("Could not save the selected interface");
            } catch (java.io.IOException unavailable) {
                notice("Selected private interface is unavailable.");
            }
        });
        stop=button(network, "Stop Companion", () -> new AlertDialog.Builder(this)
            .setTitle("Stop Companion?").setMessage("This also turns off automatic startup until you start Companion again.")
            .setNegativeButton("Cancel",null).setPositiveButton("Stop",(dialog,id)->{
            if (!getSharedPreferences("startup", MODE_PRIVATE).edit().clear().commit()) {
                notice("Could not turn off automatic startup. Companion is still active.");
                return;
            }
            stopService(new Intent(this, CompanionService.class));
        }).show());
        button(diagnostics, "Offline sound studio", () -> new AlertDialog.Builder(this)
                .setTitle("Offline sound setup")
                .setMessage("Use while parked or away from the car. All settings in this studio are simulated.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open studio", (dialog, which) ->
                        startActivity(new Intent(this, OfflineSoundActivity.class))).show());
        button(enrollment, "Revoke saved pairing", () -> {
            if (CompanionService.running) {
                new AlertDialog.Builder(this).setMessage("Stop the companion before revoking pairing.")
                        .setPositiveButton("OK", null).show();
                return;
            }
            new AlertDialog.Builder(this).setTitle("Revoke saved pairing?")
                    .setMessage("Previously paired controllers will need a new token.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Revoke", (dialog, id) -> notice(
                            PairingStore.revoke(this) ? "Saved pairing revoked" : "Pairing could not be revoked"))
                    .show();
        });
        showPage(state==null ? 0 : state.getInt("page",0));
    }

    private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density*n); }
    private LinearLayout column() {
        LinearLayout layout=new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    private LinearLayout card(LinearLayout parent) {
        LinearLayout layout=column();
        layout.setPadding(dp(16),dp(12),dp(16),dp(12));
        android.graphics.drawable.GradientDrawable surface=new android.graphics.drawable.GradientDrawable();
        surface.setColor(SURFACE); surface.setCornerRadius(dp(12)); layout.setBackground(surface);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.setMargins(0,0,0,dp(12)); parent.addView(layout,params);
        return layout;
    }
    private TextView text(LinearLayout parent,String label,int size) {
        TextView view=new TextView(this); view.setText(label); view.setTextSize(size);
        view.setTextColor(0xffedf3f2); view.setPadding(0,dp(3),0,dp(5));
        parent.addView(view); return view;
    }
    private void update(TextView view,String text) {
        if (!android.text.TextUtils.equals(view.getText(),text)) view.setText(text);
    }
    private void notice(String message) {
        android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();
    }
    private void selectSavedInterface() {
        String ip=getSharedPreferences("startup",MODE_PRIVATE).getString("address",null);
        for(int i=0;i<interfaces.getCount();i++)
            if(interfaces.getItemAtPosition(i).equals(ip)) interfaces.setSelection(i);
    }
    private void showPage(int selected) {
        page=selected;
        for(int i=0;i<pages.length;i++) {
            pages[i].setVisibility(i==page ? android.view.View.VISIBLE : android.view.View.GONE);
            tabs[i].setSelected(i==page);
            tabs[i].setTextColor(i==page ? ACCENT : 0xffe1e7e6);
        }
        scroll.scrollTo(0,0);
    }
    private String diagnosticReport() {
        long now=android.os.SystemClock.elapsedRealtime();
        return buildLabel+" · Android API "+android.os.Build.VERSION.SDK_INT+"\n"
            +CompanionService.health.report(now,PairingStore.enrolled(this))
            + "\n\nRecent service events" + CompanionService.trace.report(now);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putInt("page",page);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if ((request!=731 && request!=732) || result!=RESULT_OK || data==null || data.getData()==null) return;
        try {
            TlsIdentity identity=TlsIdentity.load(this);
            if (request==731) {
                try (java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) {
                    out.write(identity.certificate.getEncoded());
                }
                notice("Public certificate exported");
            } else {
                String ip=(String)interfaces.getSelectedItem();
                if (ip==null) { notice("Select the private network interface first"); return; }
                try (java.io.InputStream input=getContentResolver().openInputStream(data.getData())) {
                    BrowserProvisioning.install(this,identity,ip,input);
                }
                notice("Browser certificate saved. Stop and start Companion to apply.");
            }
        } catch (Exception unavailable) { notice("Certificate operation failed. Check certificate, selected IP and file access."); }
    }

    private void copyIdentity(boolean fingerprint) {
        SecureApi live=CompanionService.enrollmentListener;
        if (live==null || !live.authority.canEnroll()) {
            notice("Pairing details unavailable");
            return;
        }
        copy(fingerprint ? "Fingerprint" : "Private IP", fingerprint ? live.fingerprint : live.privateIp);
    }

    private void copy(String label,String value) {
        android.content.ClipData clip=android.content.ClipData.newPlainText(label,value);
        android.os.PersistableBundle flags=new android.os.PersistableBundle();
        flags.putBoolean("android.content.extra.IS_SENSITIVE",true);
        clip.getDescription().setExtras(flags);
        getSystemService(android.content.ClipboardManager.class).setPrimaryClip(clip);
        notice(label+" copied");
    }

    private boolean codeAvailable() {
        return issuer!=null && issuer==CompanionService.enrollmentListener &&
                issuer.authority.isActiveCode(displayedCode,android.os.SystemClock.elapsedRealtime());
    }

    private void closeCode(String message) {
        issuer=null;
        displayedCode=null;
        copyCode.setEnabled(false);
        qr.setImageDrawable(null);
        manual.setText(message);
    }

    private void generate() {
        SecureApi listener = CompanionService.enrollmentListener;
        if (listener == null) { closeCode("Start the companion first."); return; }
        long now = android.os.SystemClock.elapsedRealtime();
        String code = listener.authority.regenerate(now);
        if (code == null) { closeCode("Controller already enrolled."); return; }
        long expires = System.currentTimeMillis() + TrustProtocol.ENROLLMENT_MS;
        try {
            com.google.zxing.common.BitMatrix matrix = EnrollmentQr.encode(listener.endpoint,
                    listener.fingerprint, code, expires);
            int[] pixels = new int[360 * 360];
            for (int y = 0; y < 360; y++) for (int x = 0; x < 360; x++)
                pixels[y * 360 + x] = matrix.get(x,y) ? 0xff000000 : 0xffffffff;
            qr.setImageBitmap(android.graphics.Bitmap.createBitmap(pixels,360,360,android.graphics.Bitmap.Config.ARGB_8888));
            issuer = listener;
            displayedCode = code;
            copyCode.setEnabled(codeAvailable());
            manual.setText("Browser pairing code: " + listener.authority.manualCode(now) + "\nExpires " + java.text.DateFormat.getTimeInstance().format(new java.util.Date(expires)));
        } catch (Exception failure) {
            closeCode("Could not generate code. Generate another code.");
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean running=CompanionService.running;
            SecureApi webListener=CompanionService.enrollmentListener;
            update(browserStatus,webListener==null ? "Start Companion to check browser access" : webListener.webStatus);
            boolean paired=PairingStore.enrolled(SetupActivity.this);
            ServiceHealth health=CompanionService.health;
            update(status,health.headline());
            update(guide,health.guidance(paired));
            interfaces.setEnabled(!running);
            refresh.setEnabled(!running);
            simulation.setEnabled(!running);
            engineering.setEnabled(!running && !simulation.isChecked());
            start.setEnabled(!running && interfaces.getCount()>0);
            stop.setEnabled(running);
            SecureApi listener=CompanionService.enrollmentListener;
            regenerate.setEnabled(listener!=null && !paired);
            if (page==1) {
                boolean available=listener!=null && !paired;
                update(localIdentity,available ? "Private IP: "+listener.privateIp :
                        paired ? "Trusted controller enrolled." : "Start Companion on the private network.");
                update(pinLabel,available ? "SHA-256 fingerprint: "+listener.fingerprint : "");
                copyIp.setEnabled(available);
                copyPin.setEnabled(available);
            }
            if (page==2) update(report,diagnosticReport());
            if (issuer!=null && !codeAvailable()) closeCode("Enrollment code closed.");
            if (issuer!=null && issuer.authority.manualCode(android.os.SystemClock.elapsedRealtime())==null) {
                copyCode.setEnabled(false);
                update(manual,"Manual code locked. Generate a new code or scan the QR.");
            }
            main.postDelayed(this, 1000);
        }
    };

    @Override protected void onStart() { super.onStart(); main.post(tick); }
    @Override protected void onStop() { main.removeCallbacks(tick); super.onStop(); }

    private List<String> addresses() {
        List<String> addresses = new ArrayList<>();
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (LocalHttp.privateAddress(address)) addresses.add(address.getHostAddress());
                }
            }
        } catch (Exception ignored) {}
        return addresses;
    }

    private <T> Spinner spinner(LinearLayout body, List<T> values) {
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, values));
        body.addView(spinner);
        return spinner;
    }

    private Button button(LinearLayout body, String label, Runnable action) {
        Button button = new Button(this);
        button.setText(label); button.setAllCaps(false); button.setMinHeight(dp(48));
        button.setOnClickListener(view -> action.run());
        body.addView(button); return button;
    }
}
