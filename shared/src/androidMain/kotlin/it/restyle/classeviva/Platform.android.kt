package it.restyle.classeviva

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

actual fun createHttpClient(): HttpClient = HttpClient(OkHttp)

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = BackHandler(enabled, onBack)

class SharedPrefsKv(private val p: SharedPreferences) : Kv {
    override fun getString(k: String): String? = p.getString(k, null)
    override fun putString(k: String, v: String) = p.edit().putString(k, v).apply()
    override fun getStringSet(k: String): Set<String>? = p.getStringSet(k, null)
    override fun putStringSet(k: String, v: Set<String>) = p.edit().putStringSet(k, v).apply()
    override fun getBoolean(k: String, def: Boolean): Boolean = p.getBoolean(k, def)
    override fun putBoolean(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()
    override fun remove(k: String) = p.edit().remove(k).apply()
    override fun clear() = p.edit().clear().apply()
}

/** Stessi file e chiavi della versione solo-Android: "creds" cifrato, "local" normale. */
fun androidStore(context: Context): Store {
    val secure = EncryptedSharedPreferences.create(
        context,
        "creds",
        MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
    return Store(SharedPrefsKv(secure), SharedPrefsKv(context.getSharedPreferences("local", Context.MODE_PRIVATE)))
}
