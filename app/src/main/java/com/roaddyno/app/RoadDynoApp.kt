package com.roaddyno.app

import android.app.Application
import androidx.room.Room
import com.roaddyno.app.data.MeasurementRepository
import com.roaddyno.app.data.RoadDynoDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RoadDynoApp : Application() {

    val database by lazy {
        Room.databaseBuilder(this, RoadDynoDatabase::class.java, "portable_dyno.db")
            .addMigrations(RoadDynoDatabase.MIGRATION_1_2)
            .build()
    }

    val repository by lazy { MeasurementRepository(database) }

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            repository.recoverInterruptedSessions()
        }
    }
}
