package com.pexers.overfit

import android.app.Application
import android.content.Context
import com.pexers.overfit.data.ExerciseImages
import com.pexers.overfit.data.Store
import com.pexers.overfit.data.Sync
import com.pexers.overfit.update.AppUpdater
import com.pexers.overfit.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    val store: Store by lazy { Store(this) }
    val sync: Sync by lazy { Sync(this) }
    val images: ExerciseImages by lazy { ExerciseImages(this) }
    val updater: AppUpdater by lazy { AppUpdater(BuildConfig.GITHUB_REPO, BuildConfig.VERSION_NAME, getString(R.string.app_name)) }
    val updates: UpdateManager by lazy { UpdateManager(this, updater, store, scope) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

val Context.app: App get() = applicationContext as App
