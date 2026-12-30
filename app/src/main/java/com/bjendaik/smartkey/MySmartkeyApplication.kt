package com.bjendaik.smartkey

import android.app.Application
import com.bjendaik.smartkey.service.SmartkeyRuntimeCoordinator

class MySmartkeyApplication : Application() {
    lateinit var coordinator: SmartkeyRuntimeCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        coordinator = SmartkeyRuntimeCoordinator(this)
    }
}
