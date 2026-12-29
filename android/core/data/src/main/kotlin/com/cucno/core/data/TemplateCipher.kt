package com.cucno.core.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface TemplateCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(cipher: ByteArray): ByteArray
}

class KeystoreTemplateCipher : TemplateCipher {
    private var cached: AesTemplateCipher? = null

    @Synchronized
    private fun cipher(): AesTemplateCipher {
        cached?.let { return it }
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        val key = try {
            store.getKey(ALIAS, null) as? SecretKey
        } catch (_: UnrecoverableKeyException) {
            deleteQuietly(store)
            null
        } catch (_: KeyPermanentlyInvalidatedException) {
            deleteQuietly(store)
            null
        } ?: generateKey()
        return AesTemplateCipher(key).also { cached = it }
    }

    private fun generateKey(): SecretKey = KeyGenerator.getInstance("AES", PROVIDER).run {
        init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        generateKey()
    }

    private fun deleteQuietly(store: KeyStore) {
        runCatching { if (store.containsAlias(ALIAS)) store.deleteEntry(ALIAS) }
    }

    override fun encrypt(plain: ByteArray): ByteArray = try {
        cipher().encrypt(plain)
    } catch (_: KeyPermanentlyInvalidatedException) {
        synchronized(this) {
            cached = null
            runCatching { KeyStore.getInstance(PROVIDER).apply { load(null); deleteQuietly(this) } }
        }
        cipher().encrypt(plain)
    }

    override fun decrypt(cipher: ByteArray): ByteArray = cipher().decrypt(cipher)

    private companion object {
        const val ALIAS = "cucno.face.v1"
        const val PROVIDER = "AndroidKeyStore"
    }
}

internal class AesTemplateCipher(private val key: SecretKey) : TemplateCipher {
    override fun encrypt(plain: ByteArray): ByteArray {
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.ENCRYPT_MODE, key)
        return byteArrayOf(aes.iv.size.toByte()) + aes.iv + aes.doFinal(plain)
    }

    override fun decrypt(cipher: ByteArray): ByteArray {
        require(cipher.isNotEmpty())
        val size = cipher.first().toInt()
        require(size == 12 && cipher.size >= 1 + size + 16)
        val aes = Cipher.getInstance("AES/GCM/NoPadding")
        aes.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, cipher, 1, size))
        return aes.doFinal(cipher, 1 + size, cipher.size - size - 1)
    }
}
