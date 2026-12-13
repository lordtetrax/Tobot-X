package com.tobot.x

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.tobot.x.actions.Notify
import com.tobot.x.ai.Brain
import com.tobot.x.data.CrashLog

class XApp : Application() {
    private var started = 0

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        Brain.init(this)
        Notify.createChannels(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                started++
                AppState.visible = true
            }

            override fun onActivityStopped(activity: Activity) {
                started = maxOf(0, started - 1)
                AppState.visible = started > 0
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
