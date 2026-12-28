package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        MeshBroadcastEntity::class,
        MeshPacketEntity::class,
    ],
    version = 2,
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
    abstract fun meshBroadcastDao(): MeshBroadcastDao
    abstract fun meshPacketDao(): MeshPacketDao

    companion object {
        @Volatile
        private var INSTANCE: ZeroSignalDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE app_settings ADD COLUMN meshRelayEnabled INTEGER NOT NULL DEFAULT 1",
                )
                db.execSQL(
                    "ALTER TABLE app_settings ADD COLUMN backgroundMeshService INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mesh_broadcasts` (
                        `messageId` TEXT NOT NULL,
                        `channelTag` TEXT NOT NULL,
                        `senderDeviceId` TEXT NOT NULL,
                        `senderUsername` TEXT NOT NULL,
                        `senderAvatarId` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `hopCount` INTEGER NOT NULL,
                        `ttl` INTEGER NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `signatureVerified` INTEGER NOT NULL,
                        `direction` TEXT NOT NULL,
                        PRIMARY KEY(`messageId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_mesh_broadcasts_channelTag_timestamp` ON `mesh_broadcasts` (`channelTag`, `timestamp`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mesh_packets` (
                        `eventId` TEXT NOT NULL,
                        `packetType` TEXT NOT NULL,
                        `recipientDeviceId` TEXT,
                        `roomId` TEXT,
                        `envelopeJson` TEXT NOT NULL,
                        `ttl` INTEGER NOT NULL,
                        `hopCount` INTEGER NOT NULL,
                        `relayCount` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `expiresAt` INTEGER NOT NULL,
                        PRIMARY KEY(`eventId`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_mesh_packets_expiresAt` ON `mesh_packets` (`expiresAt`)",
                )
            }
        }

        fun getInstance(context: Context): ZeroSignalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZeroSignalDatabase::class.java,
                    "zerosignal_offline.db",
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
