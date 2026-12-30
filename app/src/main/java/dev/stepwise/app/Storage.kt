package dev.stepwise.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties.*
import android.util.Base64
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

val Context.settings by preferencesDataStore("settings")

@Entity
data class Entry(
    val tool: String, val input: String, val result: String = "",
    val tree: String = "[]", @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val updated: Long = System.currentTimeMillis()
) {
    fun steps() = decode(JSONArray(tree))
}

@Dao
interface Entries {
    @Query("SELECT * FROM Entry WHERE tool = :name ORDER BY updated DESC")
    fun history(name: String): Flow<List<Entry>>
    @Upsert suspend fun save(entry: Entry)
    @Delete suspend fun delete(entry: Entry)
    @Query("DELETE FROM Entry WHERE tool = :name")
    suspend fun clear(name: String)
}

@Database(entities = [Entry::class], version = 1, exportSchema = false)
abstract class Store : RoomDatabase() {
    abstract fun entries(): Entries
}

object Vault {
    private fun key(): SecretKey {
        val alias = "stepwise.provider"
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return store.getKey(alias, null) as? SecretKey ?: KeyGenerator
            .getInstance(KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(alias, PURPOSE_ENCRYPT or PURPOSE_DECRYPT)
                    .setBlockModes(BLOCK_MODE_GCM).setEncryptionPaddings(ENCRYPTION_PADDING_NONE).build())
            }.generateKey()
    }

    fun encrypt(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(value.toByteArray()), Base64.NO_WRAP)
    }

    fun decrypt(value: String): String {
        val bytes = Base64.decode(value, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return cipher.doFinal(bytes.copyOfRange(12, bytes.size)).decodeToString()
    }
}
