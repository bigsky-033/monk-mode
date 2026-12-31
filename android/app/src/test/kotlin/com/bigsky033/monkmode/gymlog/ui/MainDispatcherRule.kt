package com.bigsky033.monkmode.gymlog.ui

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

/**
 * ViewModels start their work on the main thread, which only a phone has. With this rule, [mainThread] does that work.
 * Unless a test brings its own, the work runs at once, on the thread that asks for it. With a database, that is more than
 * one. A ViewModel with something for the main thread only, such as what is on screen before it is saved, loses changes
 * that way. Its test needs a [StandardTestDispatcher][kotlinx.coroutines.test.StandardTestDispatcher], which has only one.
 *
 * It stays there after the test. A ViewModel still listens to the database for a moment, and without a main thread, that
 * would fail the next test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(private val mainThread: TestDispatcher = UnconfinedTestDispatcher()) :
    TestRule {
    override fun apply(test: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            Dispatchers.setMain(mainThread)
            test.evaluate()
        }
    }
}
