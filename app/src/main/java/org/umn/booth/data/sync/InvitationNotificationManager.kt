package org.umn.booth.data.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.umn.booth.MainActivity
import org.umn.booth.R
import org.umn.booth.data.model.TableInvitation

object InvitationNotificationManager {
    private const val channelId = "table_invitations"
    private const val preferencesName = "booth_invitation_notifications"

    fun notifyPending(context: Context, invitations: List<TableInvitation>) {
        if (invitations.isEmpty() || !canNotify(context)) return
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(channelId, "Table invitations", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val preferences = appContext.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)
        val editor = preferences.edit()
        val intent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            4201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        invitations.forEach { invitation ->
            if (preferences.getBoolean(invitation.id, false)) return@forEach
            val sender = invitation.hostName.ifBlank { "A friend" }
            val place = invitation.venueName.ifBlank { "a venue" }
            val table = invitation.tableLabel.ifBlank { "a table" }
            NotificationManagerCompat.from(appContext).notify(
                invitation.id.hashCode(),
                NotificationCompat.Builder(appContext, channelId)
                    .setSmallIcon(R.drawable.ic_booth_logo_white)
                    .setContentTitle("New table invitation")
                    .setContentText("$sender invited you to $table at $place.")
                    .setStyle(NotificationCompat.BigTextStyle().bigText("$sender invited you to join $table at $place."))
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .build()
            )
            editor.putBoolean(invitation.id, true)
        }
        editor.apply()
    }

    private fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}
