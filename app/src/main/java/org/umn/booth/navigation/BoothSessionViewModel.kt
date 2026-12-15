package org.umn.booth.navigation

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

// Holds in-progress signup objects across configuration changes without putting bitmaps in saved state.
class BoothSessionViewModel : ViewModel() {
    var userProfileBitmap by mutableStateOf<Bitmap?>(null)
    var pendingSignupPhoto by mutableStateOf<Bitmap?>(null)
    var pendingSignupPassword by mutableStateOf("")
    var isCompletingRegistration by mutableStateOf(false)
    var completionError by mutableStateOf<String?>(null)
}
