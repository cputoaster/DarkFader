package com.cputoasters.darkfader

import android.app.Application
import com.cputoasters.darkfader.data.PulseSessionRepository

class DarkFaderApp : Application() {
    val sessionRepository: PulseSessionRepository by lazy {
        PulseSessionRepository(this)
    }
}
