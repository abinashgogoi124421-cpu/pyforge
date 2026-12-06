package com.abinashgogoi.pyforge

import android.app.Application
import com.abinashgogoi.pyforge.core.Workspace
import com.chaquo.python.android.PyApplication

/**
 * Application entry point. Extending PyApplication starts CPython exactly once
 * before any activity or background worker can ask for it.
 */
class PyForgeApp : PyApplication() {

    lateinit var workspace: Workspace
        private set

    override fun onCreate() {
        super.onCreate()
        workspace = Workspace(this)
        workspace.seedIfNeeded()
    }
}
