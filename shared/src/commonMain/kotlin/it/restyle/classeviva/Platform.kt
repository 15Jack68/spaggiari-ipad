package it.restyle.classeviva

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf

/** Ciò che l'interfaccia chiede alla piattaforma: notifiche in background e tasto indietro. */
interface Platform {
    /** true se la piattaforma sa controllare le novità in background (su iPad per ora no). */
    val supportsNotifications: Boolean
    /** Attiva il controllo in background; chiede il permesso se serve e risponde con l'esito. */
    fun enableNotifications(onResult: (Boolean) -> Unit)
    fun disableNotifications()
}

object NoPlatform : Platform {
    override val supportsNotifications = false
    override fun enableNotifications(onResult: (Boolean) -> Unit) = onResult(false)
    override fun disableNotifications() {}
}

val LocalPlatform = staticCompositionLocalOf<Platform> { NoPlatform }

/** Gestisce il tasto/gesto "indietro" (solo Android; su iOS non fa nulla). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

