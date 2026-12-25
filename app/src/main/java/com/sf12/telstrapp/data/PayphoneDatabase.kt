package com.sf12.telstrapp.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

@Entity(
    tableName = "payphones",
    primaryKeys = ["cabinetId", "fnn"],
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

    @Query("SELECT COUNT(*) FROM payphones")
    suspend fun count(): Int
}

@Database(
    entities = [PayphoneEntity::class],
    version = 1,
    exportSchema = false
)
abstract class PayphoneDatabase : RoomDatabase() {
    abstract fun payphoneDao(): PayphoneDao

    companion object {
        @Volatile
        private var instance: PayphoneDatabase? = null

        fun getInstance(context: Context): PayphoneDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PayphoneDatabase::class.java,
                    "telstra_payphones.db"
                ).build().also { instance = it }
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
        normalizedFnn = safeFnn.onlyDigits(),
        normalizedCli = safeCli.onlyDigits(),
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
