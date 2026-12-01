package com.phonebrowser.app.data.storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.phonebrowser.app.data.model.BrowserProfile
import com.phonebrowser.app.data.model.DynamicApiPool
import com.phonebrowser.app.data.model.DynamicProxyTemplate
import com.phonebrowser.app.data.model.ProxyNode
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class AppDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE profiles (
                id TEXT PRIMARY KEY,
                updated_at INTEGER NOT NULL,
                payload TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE proxy_nodes (
                id TEXT PRIMARY KEY,
                created_at INTEGER NOT NULL,
                payload TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE dynamic_templates (
                id TEXT PRIMARY KEY,
                payload TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE dynamic_api_pools (
                id TEXT PRIMARY KEY,
                payload TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema uses versioned JSON payloads; future columns can be added safely.
    }

    fun loadAllProfiles(): List<BrowserProfile> = readableDatabase.rawQuery(
        "SELECT payload FROM profiles ORDER BY updated_at DESC", null
    ).use { cursor ->
        val result = mutableListOf<BrowserProfile>()
        while (cursor.moveToNext()) {
            runCatching { json.decodeFromString<BrowserProfile>(cursor.getString(0)) }
                .onSuccess { result.add(it) }
        }
        result
    }

    fun upsertProfile(profile: BrowserProfile) {
        val cv = ContentValues().apply {
            put("id", profile.id)
            put("updated_at", profile.updatedAt)
            put("payload", json.encodeToString(profile))
        }
        writableDatabase.insertWithOnConflict("profiles", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteProfile(id: String) {
        writableDatabase.delete("profiles", "id = ?", arrayOf(id))
    }

    fun loadAllProxyNodes(): List<ProxyNode> = readableDatabase.rawQuery(
        "SELECT payload FROM proxy_nodes ORDER BY created_at DESC", null
    ).use { cursor ->
        val result = mutableListOf<ProxyNode>()
        while (cursor.moveToNext()) {
            runCatching { json.decodeFromString<ProxyNode>(cursor.getString(0)) }
                .onSuccess { result.add(it) }
        }
        result
    }

    fun upsertProxyNode(node: ProxyNode) {
        val cv = ContentValues().apply {
            put("id", node.id)
            put("created_at", node.createdAt)
            put("payload", json.encodeToString(node))
        }
        writableDatabase.insertWithOnConflict("proxy_nodes", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteProxyNode(id: String) {
        writableDatabase.delete("proxy_nodes", "id = ?", arrayOf(id))
    }

    fun loadAllDynamicTemplates(): List<DynamicProxyTemplate> = readableDatabase.rawQuery(
        "SELECT payload FROM dynamic_templates", null
    ).use { cursor ->
        val result = mutableListOf<DynamicProxyTemplate>()
        while (cursor.moveToNext()) {
            runCatching { json.decodeFromString<DynamicProxyTemplate>(cursor.getString(0)) }
                .onSuccess { result.add(it) }
        }
        result
    }

    fun upsertDynamicTemplate(template: DynamicProxyTemplate) {
        val cv = ContentValues().apply {
            put("id", template.id)
            put("payload", json.encodeToString(template))
        }
        writableDatabase.insertWithOnConflict("dynamic_templates", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteDynamicTemplate(id: String) {
        writableDatabase.delete("dynamic_templates", "id = ?", arrayOf(id))
    }

    fun loadAllDynamicApiPools(): List<DynamicApiPool> = readableDatabase.rawQuery(
        "SELECT payload FROM dynamic_api_pools", null
    ).use { cursor ->
        val result = mutableListOf<DynamicApiPool>()
        while (cursor.moveToNext()) {
            runCatching { json.decodeFromString<DynamicApiPool>(cursor.getString(0)) }
                .onSuccess { result.add(it) }
        }
        result
    }

    fun upsertDynamicApiPool(pool: DynamicApiPool) {
        val cv = ContentValues().apply {
            put("id", pool.id)
            put("payload", json.encodeToString(pool))
        }
        writableDatabase.insertWithOnConflict("dynamic_api_pools", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteDynamicApiPool(id: String) {
        writableDatabase.delete("dynamic_api_pools", "id = ?", arrayOf(id))
    }

    companion object {
        private const val DB_NAME = "phonebrowser.db"
        private const val DB_VERSION = 1
    }
}
