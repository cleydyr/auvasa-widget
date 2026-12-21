package io.github.cleydyr.auvasa

import android.app.Application
import io.github.cleydyr.auvasa.data.AuvasaRepository
import io.github.cleydyr.auvasa.data.GtfsDatabase
import io.github.cleydyr.auvasa.data.StaticDataWorker

class AuvasaApp : Application() {
    val database by lazy { GtfsDatabase(this) }
    val repository by lazy { AuvasaRepository(this, database) }

    override fun onCreate() {
        super.onCreate()
        StaticDataWorker.schedule(this)
    }
}

val android.content.Context.repository: AuvasaRepository
    get() = (applicationContext as AuvasaApp).repository
