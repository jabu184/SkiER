package com.skier.app

import android.app.Application
import com.skier.app.data.db.SkiDatabase
import com.skier.app.routing.HomeLocationRepository
import com.skier.app.routing.NavGraphRepository
import com.skier.app.routing.ResortStatusRepository
import com.skier.app.update.AppUpdateManager
import com.skier.app.wear.WearSyncManager
import org.maplibre.android.MapLibre

class SkiErApplication : Application() {

    lateinit var database: SkiDatabase
        private set

    lateinit var navGraphRepository: NavGraphRepository
        private set

    lateinit var resortStatusRepository: ResortStatusRepository
        private set

    lateinit var homeLocationRepository: HomeLocationRepository
        private set

    lateinit var wearSyncManager: WearSyncManager
        private set

    lateinit var appUpdateManager: AppUpdateManager
        private set

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        database = SkiDatabase.getInstance(this)
        navGraphRepository = NavGraphRepository(this)
        resortStatusRepository = ResortStatusRepository(this)
        homeLocationRepository = HomeLocationRepository(this)
        wearSyncManager = WearSyncManager(this)
        appUpdateManager = AppUpdateManager(this)
    }
}
