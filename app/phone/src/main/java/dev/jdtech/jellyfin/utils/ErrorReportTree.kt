package dev.jdtech.jellyfin.utils

import android.util.Log
import dev.jdtech.jellyfin.betterfin.errors.AutoErrorReporter
import timber.log.Timber

class ErrorReportTree(private val reporter: AutoErrorReporter) : Timber.Tree() {
    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (priority >= Log.ERROR && t != null) {
            reporter.report(t)
        }
    }
}
