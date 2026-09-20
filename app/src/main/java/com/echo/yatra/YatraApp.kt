package com.echo.yatra

import android.app.Application
import android.content.Context
import com.echo.yatra.utils.LocaleHelper
import com.echo.yatra.utils.ThemeHelper

class YatraApp : Application() {

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(LocaleHelper.onAttach(base))
    }

    override fun onCreate() {
        super.onCreate()
        ThemeHelper.applyTheme(this)
        com.echo.yatra.ai.SpotModeManager.init(this)
    }
}
