package com.jqlh.lee.app.domain.executor

import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 交易执行会话 (ExecutionSession)
 * 职责：确保在所有安全锁（License/API/Gate/Human）打开后，仅能执行一次真实的交易。
 */
interface ExecutionSession {
    /**
     * 执行会话中的任务
     */
    fun run(action: () -> Unit)
}

/**
 * ExecutionSession 的基础实现。使用 AtomicBoolean 确保多线程安全。
 */
class OneTimeExecutionSession : ExecutionSession {
    private val TAG = "ExecutionSession"
    private val isDestroyed = AtomicBoolean(false)

    init {
        Log.i(TAG, "ExecutionSession CREATED")
    }

    override fun run(action: () -> Unit) {
        if (isDestroyed.get()) {
            Log.w(TAG, "Attempted to use a destroyed session. Action denied.")
            return
        }
        try {
            action()
        } finally {
            destroy()
        }
    }

    private fun destroy() {
        if (isDestroyed.compareAndSet(false, true)) {
            Log.i(TAG, "ExecutionSession DESTROYED")
        }
    }
}
