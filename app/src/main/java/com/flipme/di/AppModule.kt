package com.flipme.di

import android.content.Context
import com.flipme.data.local.FlipMeDatabase
import com.flipme.data.preferences.ThemePreferences
import com.flipme.domain.fsrs.FsrsScheduler
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FlipMeDatabase =
        FlipMeDatabase.create(context)

    @Provides
    @Singleton
    fun provideFsrsScheduler(): FsrsScheduler = FsrsScheduler()

    @Provides
    @Singleton
    fun provideThemePreferences(@ApplicationContext context: Context): ThemePreferences =
        ThemePreferences(context)
}
