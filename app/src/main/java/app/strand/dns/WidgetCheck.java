package app.strand.dns;

import android.app.job.*;
import android.content.*;
import android.os.*;
import android.widget.Toast;
import java.util.concurrent.*;

public final class WidgetCheck extends JobService {
    private final ConcurrentMap<Integer,FutureTask<Void>> active = new ConcurrentHashMap<>();
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);

    // Negative IDs keep periodic jobs separate from one-off checks.
    static void scheduleMini(Context c,int id) {
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        if(id<=0 || scheduler.getPendingJob(-id)!=null) return;
        JobInfo job=new JobInfo.Builder(-id,new ComponentName(c,WidgetCheck.class))
                .setPeriodic(TimeUnit.MINUTES.toMillis(15))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true).build();
        if(scheduler.schedule(job)!=JobScheduler.RESULT_SUCCESS)
            Toast.makeText(c,"Could not schedule automatic checks",Toast.LENGTH_SHORT).show();
    }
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
        int jobId=params.getJobId();
        int id=Math.abs(jobId);
        Models.Session s=new Store(this).load();
        if(jobId<0 && (StrandWidget.size(this,id)!=StrandWidget.MINI ||
                !StrandWidget.prefs(this,id).getBoolean("ready",false))) {
            getSystemService(JobScheduler.class).cancel(jobId);
            return false;
        }
        String key=jobId<0 ? StrandWidget.key(this,id,s) : params.getExtras().getString("key");
        Endpoints.Parsed p=StrandWidget.parse(key);
        if (p==null || StrandWidget.size(this,id)<0 || !key.equals(StrandWidget.key(this,id,s))) return false;
        FutureTask<Void> work=new FutureTask<Void>(() -> {
            Models.ProbeResult result;
            try {
                result=Probe.run(new Models.CheckInput(p.protocol,p.endpoint,s.name,s.qtype,true,8000));
            } catch (RuntimeException failure) { result=null; }
            String label=StrandWidget.summary(result);
            StrandWidget.MAIN.post(() -> complete(params,key,label));
            return null;
        });
        active.put(jobId,work);
        running.put(jobId,params);
        pool.execute(work);
        return true;
    }
    private final java.util.Map<Integer,JobParameters> running=new java.util.HashMap<>();
    private void complete(JobParameters params,String key,String label) {
        int jobId=params.getJobId();
        int id=Math.abs(jobId);
        if (running.get(jobId)!=params) return;
        running.remove(jobId);
        active.remove(jobId);
        if (StrandWidget.size(this,id)>=0 && key.equals(StrandWidget.key(this,id,new Store(this).load()))) {
            WidgetHistory.record(this,key,label);
            StrandWidget.sessionChanged(getApplicationContext());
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
