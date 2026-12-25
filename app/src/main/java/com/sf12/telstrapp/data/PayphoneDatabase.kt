package com.sf12.telstrapp.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(
    tableName = "payphones",
    primaryKeys = ["cabinetId"],
    indices = [
        Index(value = ["normalizedFnn"]),
        Index(value = ["normalizedCli"]),
        Index(value = ["postcode"])
    ]
)
data class PayphoneEntity(
    val cabinetId: String,
    val fnn: String,
    val cli: String,
    val normalizedFnn: String,
    val normalizedCli: String,
    val address: String,
    val state: String,
    val postcode: Int?,
    val latitude: Double,
    val longitude: Double,
    val phoneAttributes: String,
    val type: String,
    val distanceMeters: Int?,
    val lastSeenAt: String
)

@Dao
interface PayphoneDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(payphones: List<PayphoneEntity>)

    @Query(
        """
        SELECT * FROM payphones
        WHERE (
            :digits != '' AND (
                normalizedFnn LIKE '%' || :digits || '%'
                OR normalizedCli LIKE '%' || :digits || '%'
            )
        )
        OR lower(address) LIKE '%' || lower(:text) || '%'
        OR lower(cabinetId) LIKE '%' || lower(:text) || '%'
        OR CAST(postcode AS TEXT) LIKE '%' || :text || '%'
        ORDER BY address COLLATE NOCASE
        LIMIT 250
        """
    )
    suspend fun search(digits: String, text: String): List<PayphoneEntity>

    @Query(
        """
        SELECT * FROM payphones
        WHERE :digits != ''
          AND (normalizedFnn = :digits OR normalizedCli = :digits)
        ORDER BY address COLLATE NOCASE
        LIMIT 10
        """
    )
    suspend fun findByPhoneExact(digits: String): List<PayphoneEntity>

    @Query("SELECT COUNT(*) FROM payphones")
    suspend fun count(): Int
}

@Database(
    entities = [PayphoneEntity::class],
    version = 3,
    exportSchema = false
)
abstract class PayphoneDatabase : RoomDatabase() {
    abstract fun payphoneDao(): PayphoneDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    UPDATE payphones
                    SET normalizedFnn = CASE
                        WHEN substr(normalizedFnn, 1, 2) = '61' AND length(normalizedFnn) >= 10
                        THEN '0' || substr(normalizedFnn, 3)
                        ELSE normalizedFnn
                    END
                """.trimIndent())
                db.execSQL("""
                    UPDATE payphones
                    SET normalizedCli = CASE
                        WHEN substr(normalizedCli, 1, 2) = '61' AND length(normalizedCli) >= 10
                        THEN '0' || substr(normalizedCli, 3)
                        ELSE normalizedCli
                    END
                """.trimIndent())
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS payphones_new (
                        cabinetId TEXT NOT NULL,
                        fnn TEXT NOT NULL,
                        cli TEXT NOT NULL,
                        normalizedFnn TEXT NOT NULL,
                        normalizedCli TEXT NOT NULL,
                        address TEXT NOT NULL,
                        state TEXT NOT NULL,
                        postcode INTEGER,
                        latitude REAL NOT NULL,
                        longitude REAL NOT NULL,
                        phoneAttributes TEXT NOT NULL,
                        type TEXT NOT NULL,
                        distanceMeters INTEGER,
                        lastSeenAt TEXT NOT NULL,
                        PRIMARY KEY(cabinetId)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO payphones_new (
                        cabinetId, fnn, cli, normalizedFnn, normalizedCli,
                        address, state, postcode, latitude, longitude,
                        phoneAttributes, type, distanceMeters, lastSeenAt
                    )
                    SELECT
                        cabinetId, fnn, cli, normalizedFnn, normalizedCli,
                        address, state, postcode, latitude, longitude,
                        phoneAttributes, type, distanceMeters, lastSeenAt
                    FROM payphones
                    ORDER BY lastSeenAt ASC
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE payphones")
                db.execSQL("ALTER TABLE payphones_new RENAME TO payphones")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payphones_normalizedFnn ON payphones(normalizedFnn)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payphones_normalizedCli ON payphones(normalizedCli)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payphones_postcode ON payphones(postcode)")
            }
        }

        @Volatile
        private var instance: PayphoneDatabase? = null

        fun getInstance(context: Context): PayphoneDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PayphoneDatabase::class.java,
                    "telstra_payphones.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}

fun String.onlyDigits(): String = filter(Char::isDigit)

/** Convert an Australian international +61 number to its domestic 0-prefixed form. */
fun String.phoneSearchDigits(): String {
    val digits = onlyDigits()
    return if (digits.startsWith("61") && digits.length >= 10) "0${digits.drop(2)}" else digits
}

fun PayphoneFeature.toEntity(updatedAt: String): PayphoneEntity {
    val safeFnn = fnn.orEmpty().ifBlank { "UNKNOWN" }
    val safeCabinet = cabinetId.orEmpty().ifBlank {
        "${latitude}_${longitude}_$safeFnn"
    }
    val safeCli = cli.orEmpty()
    return PayphoneEntity(
        cabinetId = safeCabinet,
        fnn = safeFnn,
        cli = safeCli,
        normalizedFnn = safeFnn.phoneSearchDigits(),
        normalizedCli = safeCli.phoneSearchDigits(),
        address = address.orEmpty(),
        state = state.orEmpty(),
        postcode = postcode,
        latitude = latitude,
        longitude = longitude,
        phoneAttributes = phoneAttributes.orEmpty(),
        type = type.orEmpty(),
        distanceMeters = distance,
        lastSeenAt = updatedAt
    )
}
