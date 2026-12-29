package com.cucno.core.data

import androidx.room.*
import com.cucno.core.domain.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.Json

@Entity(tableName = "people", primaryKeys = ["id"])
data class PersonEntity(@Embedded val value: Person)

@Entity(tableName = "sessions", primaryKeys = ["id"])
data class CollectionSessionEntity(@Embedded val value: CollectionSession)

@Entity(tableName = "obligations", primaryKeys = ["id"], indices = [Index("sessionId"), Index("personId")],
    foreignKeys = [
        ForeignKey(CollectionSessionEntity::class, ["id"], ["sessionId"]),
        ForeignKey(PersonEntity::class, ["id"], ["personId"])
    ])
data class ObligationEntity(@Embedded val value: Obligation)

@Entity(tableName = "payments", primaryKeys = ["id"],
    indices = [Index("sessionId"), Index("bankPackage", "accountMask", "txnCode", unique = true), Index("amountVnd")],
    foreignKeys = [ForeignKey(CollectionSessionEntity::class, ["id"], ["sessionId"])])
data class PaymentEntity(@Embedded val value: Payment)

@Entity(tableName = "allocations", primaryKeys = ["id"],
    indices = [Index("paymentId", "version"), Index("obligationId")],
    foreignKeys = [
        ForeignKey(PaymentEntity::class, ["id"], ["paymentId"]),
        ForeignKey(ObligationEntity::class, ["id"], ["obligationId"])
    ])
data class AllocationEntity(@Embedded val value: Allocation)

@Entity(tableName = "processed_actions")
data class ProcessedActionEntity(@PrimaryKey val actionId: String)

@Entity(tableName = "ledger_events", primaryKeys = ["id"], indices = [Index("sessionId")])
data class LedgerEventEntity(@Embedded val value: LedgerEvent)

@Entity(tableName = "reminder_drafts", primaryKeys = ["id"], indices = [Index("sessionId")])
data class ReminderDraftEntity(@Embedded val value: ReminderDraft)

@Entity(tableName = "face_templates", indices = [Index("personId"), Index("modelVersion")],
    foreignKeys = [ForeignKey(PersonEntity::class, ["id"], ["personId"])])
data class FaceTemplateEntity(
    @PrimaryKey val id: String, val personId: String, val modelVersion: String,
    val encryptedEmbedding: ByteArray, val createdAtMillis: Long
)

@Entity(tableName = "notification_drafts", primaryKeys = ["id"], indices = [
    Index("notificationKey", unique = true), Index("bankPackage", "accountMask", "txnCode"), Index("amountVnd")
])
data class NotificationDraftEntity(@Embedded val value: NotificationDraft)

class AliasConverter {
    @TypeConverter fun encode(aliases: List<String>): String = Json.encodeToString(aliases)
    @TypeConverter fun decode(data: String): List<String> = Json.decodeFromString(data)
}

@Dao
interface LedgerDao {
    @Upsert suspend fun save(person: PersonEntity)
    @Insert suspend fun insert(session: CollectionSessionEntity)
    @Insert suspend fun insertItems(items: List<ObligationEntity>)
    @Update suspend fun update(item: ObligationEntity)
    @Insert suspend fun insert(payment: PaymentEntity)
    @Update suspend fun update(payment: PaymentEntity)
    @Insert suspend fun insertAllocations(links: List<AllocationEntity>)
    @Insert suspend fun insert(action: ProcessedActionEntity)
    @Insert suspend fun insert(event: LedgerEventEntity)
    @Insert suspend fun insert(reminder: ReminderDraftEntity)

    @Query("SELECT * FROM people ORDER BY createdAtMillis, rowid") fun people(): Flow<List<PersonEntity>>
    @Query("SELECT * FROM people WHERE id=:id") suspend fun person(id: String): PersonEntity?
    @Query("SELECT * FROM people WHERE id IN (SELECT personId FROM obligations WHERE sessionId=:sessionId UNION SELECT creditorId FROM obligations WHERE sessionId=:sessionId UNION SELECT assignedPersonId FROM payments WHERE sessionId=:sessionId UNION SELECT receiverId FROM payments WHERE sessionId=:sessionId) ORDER BY createdAtMillis, rowid")
    suspend fun participants(sessionId: String): List<PersonEntity>
    @Query("SELECT * FROM sessions ORDER BY createdAtMillis DESC") fun sessions(): Flow<List<CollectionSessionEntity>>
    @Query("SELECT * FROM sessions WHERE id=:id") suspend fun session(id: String): CollectionSessionEntity?
    @Query("UPDATE sessions SET revision=:revision WHERE id=:id") suspend fun revise(id: String, revision: Long)
    @Query("SELECT EXISTS(SELECT 1 FROM processed_actions WHERE actionId=:id)") suspend fun processed(id: String): Boolean
    @Query("SELECT * FROM obligations WHERE sessionId=:sessionId ORDER BY createdAtMillis, rowid")
    suspend fun items(sessionId: String): List<ObligationEntity>
    @Query("SELECT * FROM payments WHERE sessionId=:sessionId") suspend fun payments(sessionId: String): List<PaymentEntity>
    @Query("SELECT * FROM payments WHERE verificationStatus NOT IN ('REVERSED','DUPLICATE_MERGED') ORDER BY receivedAtMillis DESC")
    fun livePayments(): Flow<List<PaymentEntity>>
    @Query("SELECT * FROM payments WHERE id=:id") suspend fun payment(id: String): PaymentEntity?
    @Query("SELECT * FROM payments WHERE substr(id,1,length(:start))=:start ORDER BY rowid") suspend fun paymentsFrom(start: String): List<PaymentEntity>
    @Query("SELECT * FROM allocations WHERE paymentId IN (SELECT id FROM payments WHERE sessionId=:sessionId)")
    suspend fun allocations(sessionId: String): List<AllocationEntity>
    @Query("UPDATE allocations SET status='REVERSED', reversedAtMillis=:time WHERE paymentId=:id AND status='ACTIVE'")
    suspend fun reverse(id: String, time: Long)
    @Query("SELECT * FROM ledger_events WHERE sessionId=:sessionId ORDER BY rowid DESC")
    fun events(sessionId: String): Flow<List<LedgerEventEntity>>
    @Query("SELECT * FROM reminder_drafts WHERE sessionId=:sessionId ORDER BY rowid DESC")
    fun reminders(sessionId: String): Flow<List<ReminderDraftEntity>>
    @Query("UPDATE reminder_drafts SET isInvalidated=1 WHERE sessionId=:sessionId")
    suspend fun invalidate(sessionId: String)

    @Query("UPDATE sessions SET title=:title WHERE id=:id") suspend fun rename(id: String, title: String)
    @Query("SELECT EXISTS(SELECT 1 FROM obligations WHERE personId=:id OR creditorId=:id UNION ALL SELECT 1 FROM payments WHERE assignedPersonId=:id OR receiverId=:id)")
    suspend fun referenced(id: String): Boolean
    @Query("DELETE FROM people WHERE id=:id") suspend fun deletePerson(id: String)

    // A session's rows, deleted in this order to satisfy the foreign keys.
    @Query("DELETE FROM reminder_drafts WHERE sessionId=:id") suspend fun deleteReminders(id: String)
    @Query("DELETE FROM ledger_events WHERE sessionId=:id") suspend fun deleteEvents(id: String)
    @Query("DELETE FROM allocations WHERE paymentId IN (SELECT id FROM payments WHERE sessionId=:id)")
    suspend fun deleteAllocations(id: String)
    @Query("DELETE FROM payments WHERE sessionId=:id") suspend fun deletePayments(id: String)
    @Query("DELETE FROM obligations WHERE sessionId=:id") suspend fun deleteItems(id: String)
    @Query("DELETE FROM sessions WHERE id=:id") suspend fun deleteSession(id: String)

    // Backup: insertion order (rowid) is kept because some screens sort by it.
    @Query("SELECT * FROM people ORDER BY rowid") suspend fun allPeople(): List<PersonEntity>
    @Query("SELECT * FROM sessions ORDER BY rowid") suspend fun allSessions(): List<CollectionSessionEntity>
    @Query("SELECT * FROM obligations ORDER BY rowid") suspend fun allItems(): List<ObligationEntity>
    @Query("SELECT * FROM payments ORDER BY rowid") suspend fun allPayments(): List<PaymentEntity>
    @Query("SELECT * FROM allocations ORDER BY rowid") suspend fun allAllocations(): List<AllocationEntity>
    @Query("SELECT * FROM ledger_events ORDER BY rowid") suspend fun allEvents(): List<LedgerEventEntity>
    @Query("DELETE FROM processed_actions") suspend fun clearProcessed()
}

@Dao
interface NotificationDao {
    @Insert suspend fun insert(row: NotificationDraftEntity)
    @Update suspend fun update(row: NotificationDraftEntity)
    @Query("SELECT * FROM notification_drafts WHERE status='PENDING' ORDER BY receivedAtMillis DESC")
    fun pending(): Flow<List<NotificationDraftEntity>>
    /** Every draft from one Android notification key; reuses of the key are stored as "key#n". */
    @Query("SELECT * FROM notification_drafts WHERE notificationKey=:key OR substr(notificationKey,1,length(:key)+1)=:key||'#'")
    suspend fun byKey(key: String): List<NotificationDraftEntity>
    @Query("SELECT * FROM notification_drafts WHERE id=:id") suspend fun draft(id: String): NotificationDraftEntity?
    /** A side without bank or account (manual entry) matches any; exact matches win. */
    @Query("""SELECT * FROM payments WHERE txnCode=:code COLLATE NOCASE
        AND verificationStatus NOT IN ('OUT_OF_SCOPE', 'REVERSED')
        AND (bankPackage IS :bank OR bankPackage IS NULL OR :bank IS NULL)
        AND (accountMask IS :mask OR accountMask IS NULL OR :mask IS NULL)
        ORDER BY (bankPackage IS :bank)+(accountMask IS :mask) DESC, rowid LIMIT 1""")
    suspend fun payment(bank: String?, mask: String?, code: String): PaymentEntity?
    @Query("""SELECT * FROM notification_drafts WHERE bankPackage=:bank AND txnCode=:code COLLATE NOCASE
        AND (accountMask IS :mask OR accountMask IS NULL OR :mask IS NULL)
        AND dedupStatus!='CONFLICT' ORDER BY rowid LIMIT 1""")
    suspend fun matching(bank: String, mask: String?, code: String): NotificationDraftEntity?
    @Query("SELECT * FROM notification_drafts ORDER BY rowid") suspend fun all(): List<NotificationDraftEntity>
    @Query("DELETE FROM notification_drafts") suspend fun clear()
    @Query("UPDATE notification_drafts SET linkedPaymentId=NULL WHERE linkedPaymentId IN (SELECT id FROM payments WHERE sessionId=:sessionId)")
    suspend fun unlink(sessionId: String)
    /** Senders of near-identical transfers, compared in Kotlin since SQLite cannot fold accents.
     *  With a [code], only rows lacking one can be the same transfer; coded rows are compared by code. */
    @Query("""SELECT COALESCE(senderName,'') FROM payments WHERE amountVnd=:amount AND (:code IS NULL OR txnCode IS NULL)
          AND receiverId IS NULL AND verificationStatus!='REVERSED'
          AND ABS(COALESCE(occurredAtMillis,receivedAtMillis)-:time)<=600000
        UNION ALL SELECT COALESCE(senderName,'') FROM notification_drafts WHERE amountVnd=:amount AND (:code IS NULL OR txnCode IS NULL)
          AND ABS(COALESCE(occurredAtMillis,receivedAtMillis)-:time)<=600000""")
    suspend fun nearSenders(amount: Long, time: Long, code: String?): List<String>
}

data class TemplateCount(val personId: String, val count: Int)

@Dao
interface TemplateDao {
    @Insert suspend fun insert(row: FaceTemplateEntity)
    @Query("DELETE FROM face_templates WHERE id=:id") suspend fun deleteById(id: String): Int
    @Query("DELETE FROM face_templates WHERE personId=:id") suspend fun delete(id: String): Int
    /** What an earlier recogniser learned is of no use to this one, and faces are not kept for nothing. */
    @Query("DELETE FROM face_templates WHERE modelVersion<>:model") suspend fun deleteOthers(model: String)
    @Query("SELECT * FROM face_templates WHERE modelVersion=:model") suspend fun templates(model: String): List<FaceTemplateEntity>
    @Query("SELECT personId, COUNT(*) AS count FROM face_templates WHERE modelVersion=:model GROUP BY personId")
    fun counts(model: String): Flow<List<TemplateCount>>
}

@Database(entities = [PersonEntity::class, CollectionSessionEntity::class, ObligationEntity::class,
    PaymentEntity::class, AllocationEntity::class, ProcessedActionEntity::class, LedgerEventEntity::class,
    ReminderDraftEntity::class, FaceTemplateEntity::class, NotificationDraftEntity::class],
    version = 2, exportSchema = true, autoMigrations = [AutoMigration(from = 1, to = 2)])
@TypeConverters(AliasConverter::class)
abstract class CucNoDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun notificationDao(): NotificationDao
    abstract fun templateDao(): TemplateDao

    companion object {
        fun create(context: android.content.Context, dbName: String = "cucno.db"): CucNoDatabase =
            Room.databaseBuilder(context.applicationContext, CucNoDatabase::class.java, dbName).build()
    }
}
