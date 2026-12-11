package com.workcrew.appblocker

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * The component Android records as App Blocker's device-admin role. Being an
 * active administrator is what makes the system refuse to uninstall or
 * force-stop the app; it does nothing else here.
 *
 * Android never lets an app prevent its own deactivation, so someone can still
 * remove the role in Settings → Device admin apps. All this can do is say, at
 * that moment, what removing it costs.
 */
class AppAdminReceiver : DeviceAdminReceiver() {

    /** Shown in the system's confirmation when the role is deactivated in Settings. */
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        context.getString(R.string.admin_disable_warning)
}
