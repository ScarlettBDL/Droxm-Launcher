package com.droxm.launcher

import android.content.ComponentName
import android.content.Context
import android.provider.Settings as SystemSettings
import android.service.notification.NotificationListenerService

/**
 * Android solo deja ver qué música suena a apps con acceso a notificaciones.
 * Este servicio existe para eso: no lee ni guarda ninguna notificación.
 */
class MediaAccess : NotificationListenerService() {
    companion object {
        fun component(context: Context) = ComponentName(context, MediaAccess::class.java)

        fun granted(context: Context): Boolean {
            val enabled = SystemSettings.Secure.getString(
                context.contentResolver, "enabled_notification_listeners"
            ) ?: return false
            val own = component(context)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}
