package com.lumacontrol.cine;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Retry a queued local change when connectivity returns. Never launch permission dialogs here. */
public final class GoogleSyncJob extends JobService {
    @Override public boolean onStartJob(JobParameters job) {
        android.content.Context c = Profiles.capture(this);
        String id = GoogleStore.owner(c);
        if (id.isEmpty()) return false;
        GoogleStore.IO.execute(() -> {
            boolean retry = false;
            try {
                if (GoogleStore.load(c,id).dirty) GoogleStore.sync(c,id,null);
            } catch (Exception unavailable) { retry = Profiles.current(c) && id.equals(GoogleStore.owner(c)); }
            jobFinished(job,retry);
        });
        return true;
    }
    @Override public boolean onStopJob(JobParameters job) { return true; }
}
