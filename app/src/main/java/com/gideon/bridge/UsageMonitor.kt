package com.gideon.bridge

import android.app.AppOpsManager
import android.content.Context
import android.os.Process

/** Checks Android's special Usage Access grant. It does not collect usage data. */
object UsageMonitor {

    fun hasPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
            ?: return false
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
