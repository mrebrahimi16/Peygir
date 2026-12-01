package com.mrebrahimi.peygir

import android.app.Application
import com.mrebrahimi.peygir.data.PeygirDatabase

class PeygirApp : Application() {
    val database: PeygirDatabase by lazy { PeygirDatabase.getInstance(this) }
}