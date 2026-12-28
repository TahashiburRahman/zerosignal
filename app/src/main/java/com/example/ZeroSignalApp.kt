package com.example

import android.app.Application
import com.example.core.bluetooth.BleTransportManager
import com.example.core.bluetooth.LocalNotificationHelper
import com.example.core.security.CryptoIdentityManager
import com.example.data.local.ZeroSignalDatabase
import com.example.data.repository.ZeroSignalRepository

class AppContainer(application: Application) {
    val database: ZeroSignalDatabase by lazy { ZeroSignalDatabase.getInstance(application) }
    val cryptoIdentityManager: CryptoIdentityManager by lazy { CryptoIdentityManager() }
    val bleTransportManager: BleTransportManager by lazy { BleTransportManager(application) }
    val notificationHelper: LocalNotificationHelper by lazy { LocalNotificationHelper(application) }
    val repository: ZeroSignalRepository by lazy {
        ZeroSignalRepository(
            context = application,
            db = database,
            crypto = cryptoIdentityManager,
            transport = bleTransportManager,
            notifications = notificationHelper,
        )
    }
}

class ZeroSignalApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
