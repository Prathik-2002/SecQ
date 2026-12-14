package com.secq.app

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.secq.app.security.AppAuth
import com.secq.app.ui.Theming

class SecQApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Theming.applyNightMode(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (activity is AppAuth.SecQScreen) AppAuth.screenStarted()
            }

            override fun onActivityStopped(activity: Activity) {
                if (activity is AppAuth.SecQScreen) AppAuth.screenStopped(activity.isChangingConfigurations)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}
