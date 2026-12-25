package com.example.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class BasketItem(
    val file: File,
    val addedTimestamp: Long = System.currentTimeMillis()
)

object SelectionBasketManager {
    private val _basketItems = MutableStateFlow<List<BasketItem>>(emptyList())
    val basketItems: StateFlow<List<BasketItem>> = _basketItems.asStateFlow()

    fun add(file: File) {
        val current = _basketItems.value.toMutableList()
        if (current.none { it.file.absolutePath == file.absolutePath }) {
            current.add(BasketItem(file))
            _basketItems.value = current
        }
    }

    fun addAll(files: List<File>) {
        val current = _basketItems.value.toMutableList()
        var changed = false
        for (f in files) {
            if (current.none { it.file.absolutePath == f.absolutePath }) {
                current.add(BasketItem(f))
                changed = true
            }
        }
        if (changed) {
            _basketItems.value = current
        }
    }

    fun remove(file: File) {
        val current = _basketItems.value.toMutableList()
        val initialSize = current.size
        current.removeAll { it.file.absolutePath == file.absolutePath }
        if (current.size != initialSize) {
            _basketItems.value = current
        }
    }

    fun toggle(file: File) {
        if (contains(file)) {
            remove(file)
        } else {
            add(file)
        }
    }

    fun contains(file: File): Boolean {
        return _basketItems.value.any { it.file.absolutePath == file.absolutePath }
    }

    fun clear() {
        _basketItems.value = emptyList()
    }
}
