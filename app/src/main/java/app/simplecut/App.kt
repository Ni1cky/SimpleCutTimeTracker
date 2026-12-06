package app.simplecut

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Store.autoStop(this)
        Surfaces.refresh(this)
        Alarms.scheduleAutoStop(this)
    }
}
