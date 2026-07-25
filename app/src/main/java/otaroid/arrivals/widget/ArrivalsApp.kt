package otaroid.arrivals.widget

import android.app.Application
import otaroid.arrivals.widget.di.Graph

class ArrivalsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
