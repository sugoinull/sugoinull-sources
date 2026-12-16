package eu.kanade.tachiyomi.animeextension.pt.animefire

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.util.Log

class AFUrlActivity : Activity() {

    private val tag = "AFUrlActivity"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pathSegments = intent?.data?.pathSegments
        if (pathSegments != null && pathSegments.size > 1) {
            val id = pathSegments[1]
            val query = "${AnimeFire.PREFIX_SEARCH}$id"
            val searchIntent = Intent("eu.kanade.tachiyomi.ANIMESEARCH").apply {
                putExtra("query", query)
                putExtra("filter", packageName)
            }
            try {
                startActivity(searchIntent)
            } catch (e: ActivityNotFoundException) {
                Log.e(tag, e.toString())
            }
        } else {
            Log.e(tag, "could not parse uri from intent $intent")
        }
        finish()
    }
}
