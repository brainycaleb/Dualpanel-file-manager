package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.ops.OperationLog

/**
 * Helper to launch the Google Play Store update page for PaneVault (`com.aistudio.panevault.xktqrm`).
 *
 * Supports seamless update navigation irrespective of whether the user has a signed-in Google account
 * on the device by seamlessly falling back to standard HTTPS browser navigation.
 */
object PlayStoreHelper {

    const val PACKAGE_NAME = "com.aistudio.panevault.xktqrm"
    const val PLAY_STORE_WEB_URL = "https://play.google.com/store/apps/details?id=$PACKAGE_NAME"
    const val PLAY_STORE_MARKET_URI = "market://details?id=$PACKAGE_NAME"

    /**
     * Opens the Google Play Store page. Tries the native Play Store client first;
     * if the Play Store app is absent, disabled, or lacks an active Google account,
     * it automatically opens the direct HTTPS Play Store web page in the default web browser.
     */
    fun openPlayStorePage(context: Context) {
        OperationLog.action("Update", "Opening Play Store page", detail = PACKAGE_NAME)
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_MARKET_URI)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            setPackage("com.android.vending")
        }
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_WEB_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        runCatching {
            context.startActivity(marketIntent)
        }.recoverCatching {
            // Irrespective of Google account / Play Services, open web browser directly
            context.startActivity(webIntent)
        }.onFailure { err ->
            OperationLog.error("Update", "Failed to open Play Store page", err)
        }
    }

    /**
     * Explicitly opens the Play Store page in a web browser, guaranteeing that users
     * without a signed-in Google account on the device can view version info, release notes,
     * or download/update via browser or companion stores.
     */
    fun openPlayStoreInBrowser(context: Context) {
        OperationLog.action("Update", "Opening Play Store web link", detail = PLAY_STORE_WEB_URL)
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_WEB_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(webIntent)
        }.onFailure { err ->
            OperationLog.error("Update", "Failed to open Play Store in browser", err)
        }
    }
}
