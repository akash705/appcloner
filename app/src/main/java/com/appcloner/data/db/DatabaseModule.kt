package com.appcloner.data.db

import android.content.Context
import androidx.room.Room
import com.appcloner.data.db.dao.CloneRecordDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppClonerDatabase {
        return Room.databaseBuilder(
            context,
            AppClonerDatabase::class.java,
            "appcloner.db"
        ).fallbackToDestructiveMigration().build()
    }

    @Provides
    fun provideCloneRecordDao(database: AppClonerDatabase): CloneRecordDao {
        return database.cloneRecordDao()
    }
}
