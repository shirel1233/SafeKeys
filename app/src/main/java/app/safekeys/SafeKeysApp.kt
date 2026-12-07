package app.safekeys

import android.app.Application
import app.safekeys.data.AppState

class SafeKeysApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppState.init(this)
    }
}
