package com.loggym

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore

/**
 * Retém instâncias já construídas de [ViewModel] em um [ViewModelStore] real,
 * permitindo que `viewModelScope` e `onCleared()` executem o ciclo de vida padrão nos testes.
 */
class TestViewModelStore {
    private val store = ViewModelStore()
    private var nextKey = 0

    fun <T : ViewModel> retain(model: T): T {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <R : ViewModel> create(modelClass: Class<R>): R = model as R
        }
        return ViewModelProvider(store, factory)["test-vm-${nextKey++}", model.javaClass]
    }

    fun clear() {
        store.clear()
    }
}
