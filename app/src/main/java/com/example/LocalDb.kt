package com.example

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "contacts")
data class UserContact(
    @PrimaryKey val id: String,
    val name: String,
    val avatarColorIdx: Int, // Local generated color index for beautiful avatars
    val status: String,      // "Online", "Offline", "Typing..."
    val lastMessage: String = "",
    val encryptionKey: String, // Chat-specific unique E2E cryptography key!
    val phoneNumber: String = "", // Mobile number like WhatsApp!
    val lastUpdated: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_messages")
data class CachedMessage(
    @PrimaryKey val id: String,
    val roomId: String,
    val senderId: String,
    val senderName: String,
    val ciphertext: String,
    val iv: String,
    val timestamp: Long,
    val mediaType: String?,
    val mediaData: String?,
    val decryptedText: String
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM contacts ORDER BY lastUpdated DESC")
    fun getAllContacts(): Flow<List<UserContact>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: UserContact)

    @Query("UPDATE contacts SET lastMessage = :lastMsg, lastUpdated = :timestamp WHERE id = :contactId")
    suspend fun updateLastMessage(contactId: String, lastMsg: String, timestamp: Long)

    @Query("SELECT * FROM cached_messages WHERE roomId = :roomId ORDER BY timestamp ASC")
    fun getMessagesForRoom(roomId: String): Flow<List<CachedMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<CachedMessage>)

    @Query("DELETE FROM cached_messages WHERE roomId = :roomId")
    suspend fun clearMessagesForRoom(roomId: String)
}

@Database(entities = [UserContact::class, CachedMessage::class], version = 2, exportSchema = false)
abstract class ChatDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: ChatDatabase? = null

        fun getDatabase(context: Context): ChatDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    ChatDatabase::class.java,
                    "chatme_offline_db"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class ChatRepository(private val chatDao: ChatDao) {
    val allContacts: Flow<List<UserContact>> = chatDao.getAllContacts()

    fun getMessagesForRoom(roomId: String): Flow<List<CachedMessage>> {
        return chatDao.getMessagesForRoom(roomId)
    }

    suspend fun insertContact(contact: UserContact) {
        chatDao.insertContact(contact)
    }

    suspend fun updateLastMessage(contactId: String, msg: String, timestamp: Long) {
        chatDao.updateLastMessage(contactId, msg, timestamp)
    }

    suspend fun insertMessages(messages: List<CachedMessage>) {
        chatDao.insertMessages(messages)
    }

    suspend fun clearRoom(roomId: String) {
        chatDao.clearMessagesForRoom(roomId)
    }
}
