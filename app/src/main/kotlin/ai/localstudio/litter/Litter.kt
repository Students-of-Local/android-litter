package ai.localstudio.litter

import ai.localstudio.kit.PhoneException
import android.app.Application
import android.content.Context
import android.os.Build
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters

class Litter : Application(), Configuration.Provider {
    var launch: Launch? = null
        private set

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().build()

    fun launch(): Launch = launch ?: Launch.of(this).also { launch = it }

    fun reset() {
        Secrets.forget(this)
        launch = null
    }
}

sealed interface Launch {
    data class Ready(val store: Store) : Launch
    data class Broken(val message: String) : Launch

    companion object {
        fun of(app: Litter): Launch = runCatching { Store(app) }
            .fold({ Ready(it) }, { Broken(reason(it)) })

        private fun reason(error: Throwable): String = when (error) {
            is PhoneException.Storage -> error.reason
            is PhoneException.Identity -> error.reason
            else -> error.message ?: error.javaClass.simpleName
        }
    }
}

class Delivery(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val launch = (applicationContext as Litter).launch
        if (launch is Launch.Ready) launch.store.awaitResting()
        return Result.success()
    }

    companion object {
        fun hold(context: Context) {
            val request = OneTimeWorkRequestBuilder<Delivery>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
            WorkManager.getInstance(context)
                .enqueueUniqueWork("delivery", ExistingWorkPolicy.REPLACE, request.build())
        }
    }
}
