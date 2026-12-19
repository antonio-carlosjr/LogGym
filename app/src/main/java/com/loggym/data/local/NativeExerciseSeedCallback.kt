package com.loggym.data.local

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * RF-01/RF-02: carga dos exercícios nativos na criação do banco. S16: também sincroniza a cada abertura
 * ([NativeCatalogSync]), para que bancos existentes recebam os nativos e metadados novos do catálogo.
 */
class NativeExerciseSeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        NativeCatalogSync.sync(db)
    }

    override fun onOpen(db: SupportSQLiteDatabase) {
        super.onOpen(db)
        NativeCatalogSync.sync(db)
    }
}
