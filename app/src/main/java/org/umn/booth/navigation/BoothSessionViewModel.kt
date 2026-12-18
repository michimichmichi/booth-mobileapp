package org.umn.booth.navigation

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class BoothSessionViewModel : ViewModel() {
    var userProfileBitmap by mutableStateOf<Bitmap?>(null)
    var pendingSignupPhoto by mutableStateOf<Bitmap?>(null)
    var pendingSignupPassword by mutableStateOf("")
    var isCompletingRegistration by mutableStateOf(false)
    var completionError by mutableStateOf<String?>(null)
}
