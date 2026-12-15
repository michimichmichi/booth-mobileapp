package org.umn.booth.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class PreOrderViewModel : ViewModel() {
    val quantities = mutableStateMapOf<String, Int>()
    var selectedCategory by mutableStateOf("ALL")
}
