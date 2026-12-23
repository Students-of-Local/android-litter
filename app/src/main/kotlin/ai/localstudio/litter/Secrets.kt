package ai.localstudio.litter

import ai.localstudio.kit.newIdentity
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object Secrets {
    private const val STORE = "AndroidKeyStore"
    private const val ALIAS = "identity"
    private const val CIPHER = "AES/GCM/NoPadding"
    private const val NONCE = 12
    private const val TAG_BITS = 128

    fun folder(context: Context): File = context.noBackupFilesDir.resolve("phone")

    fun identity(context: Context): ByteBuffer {
        val file = AtomicFile(sealed(context))
        val identity = if (file.baseFile.exists()) open(file.readFully()) else newIdentity().also { save(file, it) }
        val direct = ByteBuffer.allocateDirect(identity.size)
        direct.put(identity).flip()
        identity.fill(0)
        return direct
    }

    fun forget(context: Context) {
        sealed(context).delete()
        folder(context).deleteRecursively()
        KeyStore.getInstance(STORE).apply { load(null) }.deleteEntry(ALIAS)
    }

    private fun sealed(context: Context) = context.noBackupFilesDir.resolve("identity")

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    private fun save(file: AtomicFile, identity: ByteArray) {
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = cipher.iv + cipher.doFinal(identity)
        val stream = file.startWrite()
        stream.write(bytes)
        file.finishWrite(stream)
    }

    private fun open(bytes: ByteArray): ByteArray {
        val spec = GCMParameterSpec(TAG_BITS, bytes, 0, NONCE)
        val cipher = Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key(), spec) }
        return cipher.doFinal(bytes, NONCE, bytes.size - NONCE)
    }
}
