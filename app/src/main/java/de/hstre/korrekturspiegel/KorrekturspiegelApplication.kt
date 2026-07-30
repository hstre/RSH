package de.hstre.korrekturspiegel

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class KorrekturspiegelApplication : Application() {

    lateinit var container: AppContainer
        private set

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        // Datenschutz: beim Start liegengebliebene Bilder aelterer Sitzungen
        // entfernen. Die aktuelle Sitzung bleibt erhalten, damit
        // "Letzte Sitzung fortsetzen" funktioniert.
        applicationScope.launch {
            container.sessionRepository.restore()
            container.sessionRepository.removeStaleFiles()
        }
    }
}
