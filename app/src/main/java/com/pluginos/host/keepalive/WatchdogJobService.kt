package com.pluginos.host.keepalive

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log

/**
 * 保活三件套之三：JobScheduler 兜底（《开发者文档》§8-3）。
 * 周期性检查前台服务存活；主进程异常被回收后由系统拉起本 Job 恢复服务。
 */
class WatchdogJobService : JobService() {

    companion object {
        private const val JOB_ID = 2001
        private const val TAG = "WatchdogJob"

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (scheduler.getPendingJob(JOB_ID) != null) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, WatchdogJobService::class.java))
                .setPeriodic(15 * 60 * 1000L)
                .setPersisted(true)
                .build()
            scheduler.schedule(job)
        }
    }

    override fun onStartJob(params: JobParameters?): Boolean {
        if (!KeepAliveService.isRunning) {
            Log.i(TAG, "前台服务不在运行，兜底恢复")
            KeepAliveService.start(applicationContext)
        }
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = true
}
