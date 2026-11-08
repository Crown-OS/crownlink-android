package com.crownos.link

import android.app.Application
import com.crownos.link.service.AppVisibility
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class CrownLinkApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppVisibility.install()
    }
}
