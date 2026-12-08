package ru.qbernet.mobile

import android.app.Application
import ru.qbernet.mobile.i18n.Translator

class QberNetApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Translator.load(this)
    }
}
