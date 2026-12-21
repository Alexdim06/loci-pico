package io.github.alexdim06.loci.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import io.github.alexdim06.loci.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
