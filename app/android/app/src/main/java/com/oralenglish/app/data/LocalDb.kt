package com.oralenglish.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * DB-L: on-device single source of truth.
 * DDL is loaded from assets/core/db_l.sqlite.sql (app/core/schema is the single source).
 * No audio bytes, voiceprints, transcripts or item-level traces are persisted here.
 */
class LocalDb(context: Context) : SQLiteOpenHelper(context.applicationContext, "db_l_encrypted.sqlite", null, 1) {
    private val appContext: Context = context.applicationContext

    init {
        ensureKeystoreKey()
    }

    private fun ensureKeystoreKey() {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias("oralenglish_dbl_key")) {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            gen.init(
                KeyGenParameterSpec.Builder(
                    "oralenglish_dbl_key",
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            gen.generateKey()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        val ddl = appContext.assets.open("core/db_l.sqlite.sql")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        ddl.split(";").map { it.trim() }.filter { it.isNotEmpty() }.forEach { db.execSQL(it) }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // W1: schema migration strategy to be defined in 23.5 before public release.
    }

    fun localUserId(): String {
        // Placeholder bound to first-launch generated local_user_id; never derived from device identifiers.
        return readOrCreateLocalId()
    }

    private fun readOrCreateLocalId(): String {
        readableDatabase.rawQuery("SELECT local_user_id FROM identity LIMIT 1", null).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        val id = "lu_" + java.util.UUID.randomUUID().toString().replace("-", "")
        writableDatabase.execSQL(
            "INSERT INTO identity (local_user_id, created_at, consent_version) VALUES (?, ?, ?)",
            arrayOf<Any>(id, System.currentTimeMillis(), "w1")
        )
        return id
    }
}
