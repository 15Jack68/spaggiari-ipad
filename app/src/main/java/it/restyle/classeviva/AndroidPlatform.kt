package it.restyle.classeviva

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

/**
 * Ponte tra l'interfaccia condivisa e Android: notifiche in background (WorkManager) e permesso per mostrarle.
 * Va creata in onCreate, perché registra il launcher del permesso.
 */
class AndroidPlatform(private val activity: ComponentActivity) : Platform {
    private val ctx: Context = activity.applicationContext
    private var pending: ((Boolean) -> Unit)? = null

    private val askPermission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) Background.schedule(ctx)
        pending?.invoke(granted)
        pending = null
    }

    override val supportsNotifications = true

    override fun enableNotifications(onResult: (Boolean) -> Unit) {
        // dal 13 in su serve il permesso per mostrare le notifiche
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            pending = onResult
            askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            Background.schedule(ctx)
            onResult(true)
        }
    }

    override fun disableNotifications() = Background.cancel(ctx)
}
