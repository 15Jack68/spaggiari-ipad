package it.restyle.classeviva

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = androidStore(applicationContext)
        val platform = AndroidPlatform(this)
        if (store.notifEnabled) Background.schedule(applicationContext)
        // aprire l'app aggiorna anche il widget (se ce n'è uno sulla Home)
        WidgetProvider.render(applicationContext)
        if (store.has()) Background.refreshWidgetData(applicationContext)
        setContent {
            App(store, platform) { dark ->
                // le icone della barra di stato seguono il tema dell'app, non quello di sistema
                val t = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
        }
    }
}
