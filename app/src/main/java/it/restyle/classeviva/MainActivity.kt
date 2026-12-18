package it.restyle.classeviva

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = Store(applicationContext)
        if (store.notifEnabled) Background.schedule(applicationContext)
        // aprire l'app aggiorna anche il widget (se ce n'è uno sulla Home)
        WidgetProvider.render(applicationContext)
        if (store.has()) Background.refreshWidgetData(applicationContext)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var mode by remember { mutableStateOf(store.themeMode) } // "system" | "light" | "dark"
            val dark = when (mode) { "dark" -> true; "light" -> false; else -> systemDark }
            // le icone della barra di stato seguono il tema dell'app, non quello di sistema
            LaunchedEffect(dark) {
                val t = android.graphics.Color.TRANSPARENT
                val style = if (dark) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            androidx.compose.runtime.CompositionLocalProvider(
                LocalToggleTheme provides { mode = if (dark) "light" else "dark"; store.themeMode = mode },
            ) {
                AppTheme(dark) { Root(store) }
            }
        }
    }
}

@Composable
private fun Root(store: Store) {
    var session by remember { mutableStateOf(Api.session) }
    var booting by remember { mutableStateOf(store.has() && Api.session == null) }
    var bootError by remember { mutableStateOf<String?>(null) }

    // Accesso automatico con le credenziali salvate
    LaunchedEffect(Unit) {
        if (booting) {
            try {
                session = Api.login(store.uid, store.pass)
            } catch (e: ApiException) {
                bootError = if (e.code == 422) "Credenziali non più valide" else e.message
                if (e.code == 422) store.clear()
            } catch (e: Exception) {
                bootError = "Nessuna connessione"
            }
            booting = false
        }
    }

    when {
        booting -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
        session == null -> LoginScreen(initialError = bootError, lastUid = store.uid) { uid, pass, remember ->
            val s = Api.login(uid, pass)
            if (remember) { store.uid = uid; store.pass = pass } else store.clear()
            session = s
        }
        else -> MainScreen(session!!, store) {
            Api.logout(); store.clear(); session = null; bootError = null
        }
    }
}
