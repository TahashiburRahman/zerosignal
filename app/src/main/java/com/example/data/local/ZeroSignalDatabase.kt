package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserProfileEntity::class,
        RoomEntity::class,
        RoomMemberEntity::class,
        RoomEventEntity::class,
        InvitationEntity::class,
        MessageEntity::class,
        DirectConversationEntity::class,
        BlockedUserEntity::class,
        AppSettingsEntity::class,
        SyncRecordEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ZeroSignalDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun roomDao(): RoomDao
    abstract fun roomMemberDao(): RoomMemberDao
    abstract fun roomEventDao(): RoomEventDao
    abstract fun invitationDao(): InvitationDao
    abstract fun messageDao(): MessageDao
    abstract fun directConversationDao(): DirectConversationDao
    abstract fun blockedUserDao(): BlockedUserDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun syncRecordDao(): SyncRecordDao

    companion object {
        @Volatile
        private var INSTANCE: ZeroSignalDatabase? = null

        fun getInstance(context: Context): ZeroSignalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZeroSignalDatabase::class.java,
                    "zerosignal_offline.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
