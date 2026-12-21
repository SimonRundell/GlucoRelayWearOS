package uk.org.rundell.glucorelaywearos

import android.app.Application
import uk.org.rundell.glucorelaywearos.settings.AppSettings
import uk.org.rundell.glucorelaywearos.worker.ComplicationRefreshWorker

class GlucoRelayWearOSApp : Application() {

    val settings: AppSettings by lazy { AppSettings(this) }

    override fun onCreate() {
        super.onCreate()
        ComplicationRefreshWorker.ensureScheduled(this)
    }
}
