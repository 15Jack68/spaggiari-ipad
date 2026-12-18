package it.restyle.classeviva

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** Punto d'ingresso comune a Android e iPad. */
@Composable
fun App(store: Store, platform: Platform, onDarkChanged: (Boolean) -> Unit = {}) {
    val systemDark = isSystemInDarkTheme()
    var mode by remember { mutableStateOf(store.themeMode) } // "system" | "light" | "dark"
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> systemDark }
    LaunchedEffect(dark) { onDarkChanged(dark) }
    CompositionLocalProvider(
        LocalToggleTheme provides { mode = if (dark) "light" else "dark"; store.themeMode = mode },
        LocalPlatform provides platform,
    ) {
        AppTheme(dark) { Root(store) }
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
