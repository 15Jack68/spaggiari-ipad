package it.restyle.classeviva

import androidx.compose.runtime.Composable
import com.russhwolf.settings.ExperimentalSettingsImplementation
import com.russhwolf.settings.KeychainSettings
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSUserDefaults

actual fun createHttpClient(): HttpClient = HttpClient(Darwin)

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Su iOS non c'è un tasto indietro di sistema.
}

/** Credenziali nel Keychain di iOS. */
@OptIn(ExperimentalSettingsImplementation::class)
class KeychainKv : Kv {
    private val s = KeychainSettings(service = "it.restyle.classeviva.creds")
    override fun getString(k: String): String? = s.getStringOrNull(k)
    override fun putString(k: String, v: String) = s.putString(k, v)
    override fun getStringSet(k: String): Set<String>? = null
    override fun putStringSet(k: String, v: Set<String>) {}
    override fun getBoolean(k: String, def: Boolean): Boolean = s.getBoolean(k, def)
    override fun putBoolean(k: String, v: Boolean) = s.putBoolean(k, v)
    override fun remove(k: String) = s.remove(k)
    override fun clear() = s.clear()
}

/** Preferenze non sensibili in NSUserDefaults. */
class UserDefaultsKv : Kv {
    private val d = NSUserDefaults.standardUserDefaults
    override fun getString(k: String): String? = d.stringForKey(k)
    override fun putString(k: String, v: String) = d.setObject(v, forKey = k)
    override fun getStringSet(k: String): Set<String>? =
        d.stringArrayForKey(k)?.filterIsInstance<String>()?.toSet()
    override fun putStringSet(k: String, v: Set<String>) = d.setObject(v.toList(), forKey = k)
    override fun getBoolean(k: String, def: Boolean): Boolean = if (d.objectForKey(k) == null) def else d.boolForKey(k)
    override fun putBoolean(k: String, v: Boolean) = d.setBool(v, forKey = k)
    override fun remove(k: String) = d.removeObjectForKey(k)
    override fun clear() {}
}
