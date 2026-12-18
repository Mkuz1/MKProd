package com.mkoussa.mkprod

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mkoussa.mkprod.data.Cloud
import com.mkoussa.mkprod.data.Vault
import com.mkoussa.mkprod.data.Work
import com.mkoussa.mkprod.ui.MKProdApp
import com.mkoussa.mkprod.ui.MKTheme

/** One account and workspace for the whole app process. */
object AppGraph {
    private var cloudInstance: Cloud? = null
    lateinit var work: Work
        private set
    val cloud: Cloud get() = cloudInstance!!

    fun init(context: Context) {
        if (cloudInstance != null) return
        val ua = "MK-Prod-App/${BuildConfig.VERSION_NAME} (Android ${Build.VERSION.RELEASE}; ${Build.MANUFACTURER} ${Build.MODEL})"
        cloudInstance = Cloud(Vault(context.applicationContext), ua)
        work = Work(cloud)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(this)
        enableEdgeToEdge()
        setContent { MKTheme { MKProdApp(AppGraph.cloud, AppGraph.work) } }
    }

    override fun onResume() {
        super.onResume()
        AppGraph.cloud.start()
    }

    override fun onPause() {
        super.onPause()
        AppGraph.cloud.stop()
    }
}
