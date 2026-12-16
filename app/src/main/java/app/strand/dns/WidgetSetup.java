package app.strand.dns;

import android.app.Activity;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class WidgetSetup extends Activity {
    private int id, ink, accent, surface;
    private RadioGroup modes;
    private Spinner saved;
    private EditText custom;
    private final List<String> keys = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}
    private void style(TextView v,int sp,int color) {
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setPadding(dp(12),dp(10),dp(12),dp(10));
    }
    private TextView text(String value,int sp,int color) {
        TextView v=new TextView(this);
        style(v,sp,color);
        v.setText(value);
        return v;
    }
    private void add(String key,String source) {
        Endpoints.Parsed p=StrandWidget.parse(key);
        if (p==null || keys.contains(key)) return;
        keys.add(key);
        labels.add(source+" · "+("doh".equals(p.protocol)?"DoH":"DoT")+"\n"+key.substring(4));
    }
    private SharedPreferences library() {
        return getSharedPreferences("strand-widget-resolvers",MODE_PRIVATE);
    }
    @Override public void onCreate(Bundle state) {
        boolean night=(getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        setTheme(night ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        if (id<=0 || StrandWidget.size(this,id)<0) {finish();return;}
        boolean dark=night;
        surface=getColor(R.color.sw_surface);
        ink=getColor(R.color.sw_ink);
        accent=getColor(R.color.sw_accent);
        getWindow().setStatusBarColor(surface);
        getWindow().setNavigationBarColor(surface);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR |
                (android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
        ScrollView scroll=new ScrollView(this);
        scroll.setBackgroundColor(surface);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),dp(24),dp(12),dp(24));
        scroll.addView(body);
        body.addView(text("STRAND DNS",13,accent));
        TextView title=text("Choose a resolver",26,ink);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(title);
        boolean mini=StrandWidget.size(this,id)==StrandWidget.MINI;
        body.addView(text(mini ? "Refreshes about every 15 minutes. Tap the widget to change resolver." : "Tap the hostname on this widget to change it later.",15,ink));
        Models.Session session=new Store(this).load();
        SharedPreferences pref=StrandWidget.prefs(this,id);
        String fixed=pref.getString("fixed",null);
        if (fixed!=null) add(fixed,"Current");
        for (String item:new TreeSet<>(library().getStringSet("saved",Collections.emptySet()))) add(item,"Saved");
        for (Models.ProbeResult r:session.history) add(r.protocol+" "+r.endpoint,"Recent");
        for (Endpoints.Preset p:Endpoints.PRESETS) {
            add("doh "+p.doh,p.name);
            add("dot "+p.dot,p.name);
        }
        modes=new RadioGroup(this);
        String[] choices={"Follow main app","Saved resolver","Custom resolver"};
        Endpoints.Parsed current=StrandWidget.parse(session.protocol+" "+session.endpoint);
        String[] details={
            current==null ? "Current: No resolver selected in the app" : "Current: "+StrandWidget.host(current),
            "Choose a saved endpoint, recent check or preset.",
            "Enter a DoH URL or DoT hostname."
        };
        int muted=dark?0xffbec6bb:0xff50594c;
        for (int i=0;i<choices.length;i++) {
            RadioButton option=new RadioButton(this);
            option.setId(i+1);
            SpannableString label=new SpannableString(choices[i]+"\n"+details[i]);
            int start=choices[i].length()+1;
            label.setSpan(new RelativeSizeSpan(0.82f),start,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            label.setSpan(new ForegroundColorSpan(muted),start,label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(i==0 && current!=null)
                label.setSpan(new ForegroundColorSpan(accent),start+"Current: ".length(),label.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            option.setSingleLine(false);
            option.setLineSpacing(dp(3),1f);
            option.setText(label);
            style(option,17,ink);
            option.setMinHeight(dp(72));
            option.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));
            modes.addView(option);
        }
        body.addView(modes);
        saved=new Spinner(this,Spinner.MODE_DIALOG);
        saved.setPrompt("Saved resolvers");
        saved.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,labels) {
            @Override public View getView(int pos,View view,ViewGroup parent) {
                return text(labels.get(pos),15,accent);
            }
            @Override public View getDropDownView(int pos,View view,ViewGroup parent) {
                TextView item=text(labels.get(pos),15,ink);
                item.setBackgroundColor(surface);
                return item;
            }
        });
        saved.setBackgroundColor(surface);
        saved.setContentDescription("Select saved resolver");
        modes.addView(saved,2);
        custom=new EditText(this);
        style(custom,16,ink);
        custom.setHint("https://dns.example/dns-query");
        custom.setHintTextColor(dark?0xffaaaaaa:0xff606060);
        custom.setSingleLine();
        custom.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);
        custom.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));
        modes.addView(custom);
        TextView note=text("Custom endpoints are saved on this device.",14,muted);
        body.addView(note);
        Button apply=new Button(this);
        apply.setText(pref.getBoolean("ready",false)?"Save changes":"Add widget");
        apply.setTextColor(surface);
        apply.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));
        apply.setOnClickListener(v->save());
        body.addView(apply);
        Button cancel=new Button(this);
        cancel.setText("Cancel");
        cancel.setTextColor(ink);
        cancel.setBackgroundColor(surface);
        cancel.setOnClickListener(v->finish());
        body.addView(cancel);
        modes.setOnCheckedChangeListener((group,mode)->{
            saved.setVisibility(mode==2?View.VISIBLE:View.GONE);
            note.setVisibility(mode==3?View.VISIBLE:View.GONE);
            custom.setVisibility(mode==3?View.VISIBLE:View.GONE);
        });
        String selected=state==null?fixed:state.getString("selection");
        if (keys.contains(selected)) saved.setSelection(keys.indexOf(selected));
        custom.setText(state==null?pref.getString("custom",""):state.getString("input",""));
        modes.check(state==null?(fixed==null?1:pref.contains("custom")?3:2):state.getInt("mode",1));
        setContentView(scroll);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if(modes==null)return;
        out.putInt("mode",modes.getCheckedRadioButtonId());
        out.putString("input",custom.getText().toString());
        int pos=saved.getSelectedItemPosition();
        if(pos>=0)out.putString("selection",keys.get(pos));
    }
    private void save() {
        int mode=modes.getCheckedRadioButtonId();
        String key=null;
        String raw=custom.getText().toString().trim();
        if(mode==2) {
            int pos=saved.getSelectedItemPosition();
            if(pos<0)return;
            key=keys.get(pos);
        } else if(mode==3) {
            boolean https=raw.regionMatches(true,0,"https://",0,8);
            if(!https && !raw.matches("[a-zA-Z0-9.-]+")) {
                custom.setError("Use an https:// URL or a DoT hostname without a path.");return;
            }
            key=(https?"doh ":"dot ")+raw;
            if(StrandWidget.parse(key)==null || raw.contains("#")) {
                custom.setError("Check the resolver address and port.");return;
            }
        }
        if(StrandWidget.size(this,id)<0){finish();return;}
        if(key!=null) {
            Set<String> all=new HashSet<>(library().getStringSet("saved",Collections.emptySet()));
            all.add(key);
            library().edit().putStringSet("saved",all).apply();
        }
        SharedPreferences.Editor e=StrandWidget.prefs(this,id).edit().clear().putBoolean("ready",true);
        if(key!=null)e.putString("fixed",key);
        if(mode==3)e.putString("custom",raw);
        e.apply();
        StrandWidget.render(this,id);
        if(StrandWidget.size(this,id)==StrandWidget.MINI) {
            WidgetCheck.scheduleMini(this,id);
            WidgetCheck.enqueue(this,id);
        }
        setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
        finish();
    }
}
