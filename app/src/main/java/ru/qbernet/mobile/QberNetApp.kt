package ru.qbernet.mobile

import android.app.Application
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.SetupOptions

class QberNetApp : Application() {
    override fun onCreate() {
        super.onCreate()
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
