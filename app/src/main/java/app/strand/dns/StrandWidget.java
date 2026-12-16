package app.strand.dns;

import android.app.*;
import android.app.job.*;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.widget.RemoteViews;
import java.util.*;

public class StrandWidget extends AppWidgetProvider {
    public static final class Compact extends StrandWidget {}
    public static final class Standard extends StrandWidget {}
    public static final class Large extends StrandWidget {}
    static final Class<?>[] TYPES = {Compact.class, Standard.class, Large.class};
    static final String REFRESH = "app.strand.dns.REFRESH";
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static Runnable pending;

    static SharedPreferences prefs(Context c, int id) {
        return c.getSharedPreferences("strand-widget-" + id, Context.MODE_PRIVATE);
    }
    static int size(Context c, int id) {
        AppWidgetProviderInfo info = AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
        if (info != null) for (int i=0; i<TYPES.length; i++)
            if (info.provider.equals(new ComponentName(c,TYPES[i]))) return i;
        return -1;
    }
    static Endpoints.Parsed parse(String key) {
        if (key == null || !(key.startsWith("dot ") || key.startsWith("doh "))) return null;
        try {
            Endpoints.Parsed p = Endpoints.parseEndpoint(key.substring(4),key.substring(0,3));
            return p.ok ? p : null;
        } catch (IllegalArgumentException e) { return null; }
    }
    static String host(Endpoints.Parsed p) {
        return p.host != null ? p.host : p.servername != null ? p.servername : p.connectHost;
    }
    static String key(Context c, int id, Models.Session s) {
        return prefs(c,id).getString("fixed",s.protocol+" "+s.endpoint);
    }
    static String stamp(Models.Session s,String key) {
        Endpoints.Parsed p=parse(key);
        if(p!=null) for(Models.ProbeResult r:s.history) {
            Endpoints.Parsed old=parse(r.protocol+" "+r.endpoint);
            if(old!=null && p.protocol.equals(old.protocol) && p.endpoint.equals(old.endpoint))
                return String.valueOf(r.checkedAt);
        }
        return "";
    }
    static String summary(Models.ProbeResult r) {
        if (r == null || r.timing == null || "down".equals(r.verdict)) return "Failed";
        return r.timing.totalMs+" ms"+("up".equals(r.verdict) ? "" : " · Degraded");
    }
    static void sessionChanged(Context c) {
        if (pending != null) MAIN.removeCallbacks(pending);
        pending = () -> {
            AppWidgetManager mgr = AppWidgetManager.getInstance(c);
            for (Class<?> type : TYPES)
                for (int id : mgr.getAppWidgetIds(new ComponentName(c,type)))
                    if (prefs(c,id).getBoolean("ready",false)) render(c,id);
        };
        MAIN.postDelayed(pending,350);
    }
    static Intent intent(Context c, Class<?> target, int id) {
        return new Intent(c,target).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
    }
    static void render(Context c,int id) {
        int size = size(c,id);
        if (size < 0) return;
        SharedPreferences pref = prefs(c,id);
        Models.Session s = new Store(c).load();
        String key = key(c,id,s);
        Endpoints.Parsed p = parse(key);
        int[] layouts = {R.layout.strand_compact,R.layout.strand_standard,R.layout.strand_large};
        RemoteViews v = new RemoteViews(c.getPackageName(),layouts[size]);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent edit = PendingIntent.getActivity(c,id,intent(c,WidgetSetup.class,id),flags);
        PendingIntent app = PendingIntent.getActivity(c,id,new Intent(c,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP),flags);
        v.setOnClickPendingIntent(R.id.sw_host,edit);
        v.setTextViewText(R.id.sw_host,p == null ? "Choose resolver" : host(p)+"  ▾");
        v.setContentDescription(R.id.sw_host,(p == null ? "" : host(p)+". ")+"Change resolver");
        List<String> rows = new ArrayList<>();
        String latest = "Tap to test";
        if (p != null) {
            for (Models.ProbeResult r : s.history) {
                Endpoints.Parsed old = parse(r.protocol+" "+r.endpoint);
                if (old != null && p.protocol.equals(old.protocol) && p.endpoint.equals(old.endpoint))
                    rows.add(summary(r)+"  ·  "+r.qtype+"  "+r.queryName);
            }
            if (!rows.isEmpty()) latest = rows.get(0).split("  ·  ")[0];
            if (key.equals(pref.getString("lastKey",null))) {
                String manual = pref.getString("lastResult","Failed");
                String stamp = pref.getString("appStamp","");
                if (stamp.equals(stamp(s,key))) {
                    latest = manual;
                    rows.add(0,manual+"  ·  "+pref.getString("query",""));
                }
            }
            v.setOnClickPendingIntent(R.id.sw_result,PendingIntent.getBroadcast(c,id,
                intent(c,TYPES[size],id).setAction(REFRESH),flags));
            latest = ("dot".equals(p.protocol) ? "DoT" : "DoH")+" · "+latest;
        } else {
            latest = "Open app";
            v.setOnClickPendingIntent(R.id.sw_result,app);
        }
        v.setTextViewText(R.id.sw_result,latest);
        if (size > 0) {
            v.setOnClickPendingIntent(R.id.sw_open,app);
            v.setTextViewText(R.id.sw_status,pref.contains("fixed") ? "Pinned · Tap hostname to change" : "Following main app · Tap hostname to change");
            v.setOnClickPendingIntent(R.id.sw_status,edit);
        }
        if (size == 2) {
            int[] ids = {R.id.sw_recent0,R.id.sw_recent1,R.id.sw_recent2,R.id.sw_recent3};
            for (int i=0;i<ids.length;i++)
                v.setTextViewText(ids[i],i<rows.size()?rows.get(i):i==0?"No checks yet":"");
        }
        AppWidgetManager.getInstance(c).updateAppWidget(id,v);
    }
    @Override public void onUpdate(Context c,AppWidgetManager mgr,int[] ids) {
        for(int id:ids) render(c,id);
    }
    @Override public void onDeleted(Context c,int[] ids) {
        for(int id:ids) {
            c.getSystemService(JobScheduler.class).cancel(id);
            prefs(c,id).edit().clear().apply();
        }
    }
    @Override public void onReceive(Context c,Intent in) {
        if (!REFRESH.equals(in.getAction())) {super.onReceive(c,in); return;}
        int id = in.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        if (id<=0 || size(c,id)<0) return;
        WidgetCheck.enqueue(c,id);
    }
}
