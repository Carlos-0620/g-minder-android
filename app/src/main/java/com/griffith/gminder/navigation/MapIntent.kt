package com.griffith.gminder.navigation

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast

internal fun Activity.openMaps(place: String) {
    // Implicit Android intent: Android chooses an installed map application.
    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(place)}"))) }
    catch (_: ActivityNotFoundException) { Toast.makeText(this, "No maps app installed. Install a maps app to preview this location.", Toast.LENGTH_LONG).show() }
}
