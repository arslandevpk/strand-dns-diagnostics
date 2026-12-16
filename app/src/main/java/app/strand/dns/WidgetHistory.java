package app.strand.dns;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.net.*;
import android.widget.RemoteViews;
import java.util.*;

final class WidgetHistory {
    private static SharedPreferences data(Context c) {
        return c.getSharedPreferences("widget-history",Context.MODE_PRIVATE);
    }
    private static String id(Endpoints.Parsed p) {
        return p.protocol+" "+p.endpoint;
    }
    static void clear(Context c) { data(c).edit().clear().apply(); }

    static void record(Context c, Models.ProbeResult result) {
        if(result!=null) record(c,result.protocol+" "+result.endpoint,StrandWidget.summary(result));
    }
    static void record(Context c,String resolver,String value) {
        Endpoints.Parsed p=StrandWidget.parse(resolver);
        if(p==null) return;
        SharedPreferences db=data(c);
        String key=id(p);
        List<String> samples=new ArrayList<>(read(c,p));
        samples.add(value);
        while(samples.size()>12) samples.remove(0);
        SharedPreferences.Editor edit=db.edit();
        List<String> order=new ArrayList<>(Arrays.asList(db.getString("order","").split("\\n")));
        order.remove("");
        order.remove(key);
        order.add(key);
        while(order.size()>32) edit.remove(order.remove(0));
        edit.putString("order",android.text.TextUtils.join("\n",order))
            .putString(key,android.text.TextUtils.join("|",samples)).apply();
    }
    private static List<String> read(Context c, Endpoints.Parsed p) {
        String history=data(c).getString(id(p),"");
        return history.isEmpty()?Collections.emptyList():Arrays.asList(history.split("\\|"));
    }
    static List<String> samples(Context c,Endpoints.Parsed p,Models.Session s) {
        if(p==null) return Collections.emptyList();
        List<String> saved=read(c,p);
        if(!saved.isEmpty()) return saved;
        List<String> old=new ArrayList<>();
        for(Models.ProbeResult result:s.history) {
            Endpoints.Parsed endpoint=StrandWidget.parse(result.protocol+" "+result.endpoint);
            if(endpoint!=null && id(endpoint).equals(id(p))) old.add(StrandWidget.summary(result));
        }
        Collections.reverse(old);
        return old;
    }
    static String last(List<String> values,String fallback) {
        return values.isEmpty()?fallback:values.get(values.size()-1);
    }
    static void cards(Context c,RemoteViews v,Endpoints.Parsed p,Models.Session s) {
        Endpoints.Parsed doh=null,dot=null;
        if(p!=null) {
            Endpoints.Both pair=Endpoints.bothEndpoints(p.endpoint,p.protocol);
            if(pair.error==null) {
                doh=StrandWidget.parse("doh "+pair.doh);
                dot=StrandWidget.parse("dot "+pair.dot);
            }
            if("doh".equals(p.protocol)) doh=p;
            else dot=p;
        }
        v.setTextViewText(R.id.sw_doh,last(samples(c,doh,s),"—"));
        v.setTextViewText(R.id.sw_dot,last(samples(c,dot,s),"—"));
    }
    static void graph(Context c,RemoteViews v,Endpoints.Parsed p,List<String> samples) {
        int count=samples.size();
        String title=p==null?"Latency":("dot".equals(p.protocol)?"DoT":"DoH")+" latency";
        v.setTextViewText(R.id.sw_title,title);
        v.setTextViewText(R.id.sw_count,count==12?"LAST 12 TESTS":count+" / 12 TESTS");
        Bitmap graph=Bitmap.createBitmap(600,144,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(graph);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        float[] values=new float[count];
        float max=1;
        for(int i=0;i<count;i++) {
            String sample=samples.get(i);
            int end=sample.indexOf(" ms");
            values[i]=end<0?-1:Float.parseFloat(sample.substring(0,end));
            max=Math.max(max,values[i]);
        }
        for(int i=0;i<12;i++) {
            int index=i-(12-count);
            float left=11+50*i;
            paint.setColor(c.getColor(i==11?R.color.sw_accent:R.color.sw_mint));
            if(index<0) paint.setAlpha(55);
            else if(values[index]<0) paint.setColor(0xffe27665);
            float height=index<0?6:values[index]<0?12:Math.max(18,124*values[index]/max);
            canvas.drawRoundRect(left,134-height,left+28,134,14,14,paint);
        }
        v.setImageViewBitmap(R.id.sw_chart,graph);
        v.setContentDescription(R.id.sw_chart,count==0?"No results yet":
            title+", oldest first: "+android.text.TextUtils.join(", ",samples));
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        Network net=cm.getActiveNetwork();
        NetworkCapabilities caps=net==null?null:cm.getNetworkCapabilities(net);
        String network=caps==null?"Offline":caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN":
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"Mobile data":
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)?"Ethernet":"Connected";
        v.setTextViewText(R.id.sw_connection,network);
    }
}
