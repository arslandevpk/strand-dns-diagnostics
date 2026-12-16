package app.strand.dns;

import android.app.job.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import java.util.concurrent.*;

public final class WidgetCheck extends JobService {
    private final ConcurrentMap<Integer,FutureTask<Void>> active = new ConcurrentHashMap<>();
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);

    static void enqueue(Context c,int id) {
        String key = StrandWidget.key(c,id,new Store(c).load());
        if (StrandWidget.parse(key)==null) return;
        PersistableBundle data = new PersistableBundle();
        data.putString("key",key);
        JobInfo job = new JobInfo.Builder(id,new ComponentName(c,WidgetCheck.class))
                .setExtras(data).setOverrideDeadline(0).build();
        int result = c.getSystemService(JobScheduler.class).schedule(job);
        Toast.makeText(c,result==JobScheduler.RESULT_SUCCESS?"Checking resolver…":"Could not schedule check",Toast.LENGTH_SHORT).show();
    }
    @Override public boolean onStartJob(JobParameters params) {
        int id=params.getJobId();
        Models.Session s=new Store(this).load();
        String key=params.getExtras().getString("key");
        Endpoints.Parsed p=StrandWidget.parse(key);
        if (p==null || StrandWidget.size(this,id)<0 || !key.equals(StrandWidget.key(this,id,s))) return false;
        FutureTask<Void> work=new FutureTask<Void>(() -> {
            Models.ProbeResult result;
            try {
                result=Probe.run(new Models.CheckInput(p.protocol,p.endpoint,s.name,s.qtype,true,8000));
            } catch (RuntimeException failure) { result=null; }
            String label=StrandWidget.summary(result);
            StrandWidget.MAIN.post(() -> complete(params,key,s,label));
            return null;
        });
        active.put(id,work);
        running.put(id,params);
        pool.execute(work);
        return true;
    }
    private final java.util.Map<Integer,JobParameters> running=new java.util.HashMap<>();
    private void complete(JobParameters params,String key,Models.Session s,String label) {
        int id=params.getJobId();
        if (running.get(id)!=params) return;
        running.remove(id);
        active.remove(id);
        if (StrandWidget.size(this,id)>=0 && key.equals(StrandWidget.key(this,id,new Store(this).load()))) {
            StrandWidget.prefs(this,id).edit().putString("lastKey",key)
                .putString("lastResult",label).putString("query",s.qtype+"  "+s.name)
                .putString("appStamp",StrandWidget.stamp(s,key)).apply();
            StrandWidget.render(this,id);
        }
        jobFinished(params,false);
    }
    @Override public boolean onStopJob(JobParameters params) {
        int id=params.getJobId();
        running.remove(id);
        FutureTask<Void> job=active.remove(id);
        if(job!=null) job.cancel(true);
        return false;
    }
}
