package com.loggym.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.ZoneId

/**
 * S15: fuso usado para agrupar treinos por dia local (calendário, histórico). Separado do [java.time.Clock]
 * injetado (UTC) e sem escopo, para refletir mudanças de fuso do aparelho em novas telas.
 */
@Module
@InstallIn(SingletonComponent::class)
object TimeZoneModule {
    @Provides
    fun provideZoneId(): ZoneId = ZoneId.systemDefault()
}
