package com.jyotishcalc

import android.app.Application
import com.jyotishcalc.data.CityDb
import com.jyotishcalc.data.ProfileStore
import com.jyotishcalc.data.SettingsStore
import com.jyotishcalc.engine.ChartCalculator
import com.jyotishcalc.engine.Ephemeris
import com.jyotishcalc.engine.SwissEphemeris
import com.jyotishcalc.engine.TransitCalculator
import java.io.File

/** Tiny manual DI container: everything is lazy, so app start does no work. */
class JyotishApp : Application() {
    val profiles by lazy { ProfileStore(this) }
    val settings by lazy { SettingsStore(this) }
    val cities by lazy { CityDb(this) }
    val chats by lazy { com.jyotishcalc.data.ChatStore(this) }

    /** First access copies the ~2 MB ephemeris files out of the APK once (off the main thread). */
    val ephemeris: Ephemeris by lazy { SwissEphemeris(installEphemeris().absolutePath) }
    val calculator by lazy { ChartCalculator(ephemeris) }
    val transits by lazy { TransitCalculator(ephemeris) }

    private fun installEphemeris(): File {
        val dir = File(filesDir, "ephe").apply { mkdirs() }
        for (name in assets.list("ephe").orEmpty()) {
            val target = File(dir, name)
            if (target.exists() && target.length() > 0) continue
            val tmp = File(dir, "$name.tmp")
            assets.open("ephe/$name").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(target)   // atomic: a half-copied file is never visible under the real name
        }
        // If copying ever fails, Swiss Ephemeris silently falls back to its built-in Moshier model.
        return dir
    }
}
