package com.cputoasters.moviebiker

import android.app.Application
import com.cputoasters.moviebiker.data.PulseSessionRepository

class MovieBikerApp : Application() {
    val sessionRepository: PulseSessionRepository by lazy {
        PulseSessionRepository(this)
    }
}
