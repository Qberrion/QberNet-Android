package ru.qbernet.mobile

import android.app.Application
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions
import ru.qbernet.mobile.i18n.Translator

class QberNetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Translator.load(this)
        runCatching {
            Libbox.setup(
                SetupOptions().apply {
                    basePath = filesDir.path
                    workingPath = filesDir.path
                    tempPath = cacheDir.path
                    fixAndroidStack = true
                },
            )
        }
    }
}
