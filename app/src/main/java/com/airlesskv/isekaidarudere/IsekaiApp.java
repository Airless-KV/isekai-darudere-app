package com.airlesskv.isekaidarudere;

import android.app.Application;

import com.airlesskv.isekaidarudere.notifications.IsekaiNotifications;
import com.airlesskv.isekaidarudere.notifications.PremiereReminders;
import com.airlesskv.isekaidarudere.sync.SyncScheduler;

/** Application entry point: initializes notification channels, periodic sync, and premiere reminders. */
public class IsekaiApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        IsekaiNotifications.createChannels(this);
        SyncScheduler.start(this);
        PremiereReminders.schedule(this);
    }
}
