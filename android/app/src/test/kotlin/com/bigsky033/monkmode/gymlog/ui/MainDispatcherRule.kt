package com.bigsky033.monkmode.gymlog.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * ViewModels start their work on the main thread, which only a phone has. With this rule, [mainThread] does that work.
 * Unless a test brings its own, the work runs at once, on the thread that asks for it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(private val mainThread: TestDispatcher = UnconfinedTestDispatcher()) :
    TestRule {
    override fun apply(test: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            Dispatchers.setMain(mainThread)
            try {
                test.evaluate()
            } finally {
                Dispatchers.resetMain()
            }
        }
    }
}
