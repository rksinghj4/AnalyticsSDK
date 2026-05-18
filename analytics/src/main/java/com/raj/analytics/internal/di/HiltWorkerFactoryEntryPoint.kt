package com.raj.analytics.internal.di

import androidx.hilt.work.HiltWorkerFactory
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * EntryPoint hosts can use to obtain the [HiltWorkerFactory] required by [FlushWorker]
 * when they wire WorkManager via [androidx.work.Configuration.Provider].
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface HiltWorkerFactoryEntryPoint {
    fun workerFactory(): HiltWorkerFactory
}