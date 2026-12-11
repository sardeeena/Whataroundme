package com.example.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        TripEntity::class,
        TripDestinationEntity::class,
        TripDayEntity::class,
        ItineraryItemEntity::class,
        TripExpenseEntity::class,
        BookingEntity::class,
        TravelNoteEntity::class,
        TravelCompanionEntity::class,
        FavoriteEntity::class,
        SearchHistoryEntity::class,
        RecentViewEntity::class,
        CachedPlaceEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class WhatAroundMeDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao
    abstract fun bookingDao(): BookingDao
    abstract fun discoveryLocalDao(): DiscoveryLocalDao

    companion object {
        private const val DB_NAME = "what_around_me.db"

        @Volatile
        private var instance: WhatAroundMeDatabase? = null

        fun getInstance(context: Context): WhatAroundMeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WhatAroundMeDatabase::class.java,
                    DB_NAME
                )
                    // Never enable fallbackToDestructiveMigration so user trips are always preserved.
                    .build()
                    .also { instance = it }
            }
        }
    }
}
