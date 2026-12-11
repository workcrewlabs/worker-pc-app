package com.workcrew.appblocker

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** The Android side of Protection: asking for, checking and giving up the admin role. */
object DeviceAdmin {

    private fun manager(context: Context): DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    private fun component(context: Context) = ComponentName(context, AppAdminReceiver::class.java)

    fun isActive(context: Context): Boolean =
        manager(context).isAdminActive(component(context))

    /**
     * The system's own screen for granting the role. The app cannot grant it to
     * itself; the user has to confirm there, and [explanation] is what that
     * screen says the role is for.
     */
    fun activationIntent(context: Context, explanation: String): Intent =
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, explanation)

    fun deactivate(context: Context) {
        manager(context).removeActiveAdmin(component(context))
    }
}
