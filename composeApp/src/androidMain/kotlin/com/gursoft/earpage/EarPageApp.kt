package com.gursoft.earpage

import android.app.Activity
import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.lang.ref.WeakReference

class EarPageApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AndroidContext.app = this
        PDFBoxResourceLoader.init(applicationContext)
    }
}

object AndroidContext {
    lateinit var app: Application
    var activityRef: WeakReference<Activity>? = null
    val activity: Activity? get() = activityRef?.get()
}
