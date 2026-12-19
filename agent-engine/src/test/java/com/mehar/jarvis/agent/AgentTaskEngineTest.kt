package com.mehar.jarvis.agent

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class AgentTaskEngineTest {

    private class Harness(
        confirm: (AgentStep) -> Boolean = { true },
        verify: (AgentStep, AgentActionResult) -> Boolean = { _, result -> result.success }
    ) {
        val executed = CopyOnWriteArrayList<String>()
        val confirmations = CopyOnWriteArrayList<String>()
        val verifyCalls = AtomicInteger(0)
        var nextId = 1

        val engine = AgentTaskEngine(
            executor = { step ->
                executed.add(step.id)
                AgentActionResult(true, "did ${step.id}")
            },
            verifier = { step, result ->
                verifyCalls.incrementAndGet()
                verify(step, result)
            },
            confirmationGate = { _, step ->
                confirmations.add(step.id)
                confirm(step)
            },
            clock = { 100L },
            idGenerator = { "task-${nextId++}" }
        )
    }

    private fun step(id: String, sensitive: Boolean = false) =
        AgentStep(id = id, title = "Step $id", operation = "op-$id", requiresConfirmation = sensitive)

    @Test
    fun successfulExecutionRequiresBothResultAndVerification() = runBlocking {
        val h = Harness()
        val id = h.engine.createTask("Do work", listOf(step("a"), step("b"))).getOrThrow()

        val finished = h.engine.runTask(id)!!

        assertEquals(AgentTaskStatus.SUCCEEDED, finished.status)
        assertEquals(listOf("a", "b"), h.executed)
        assertEquals(2, h.verifyCalls.get())
        assertTrue(finished.steps.all { it.status == AgentStepStatus.SUCCEEDED })
        assertTrue(finished.resultMessage.contains("verified"))
    }

    @Test
    fun verificationFailureIsNeverReportedAsSuccess() = runBlocking {
        val h = Harness(verify = { _, _ -> false })
        val id = h.engine.createTask("Unverifiable", listOf(step("a"))).getOrThrow()

        val finished = h.engine.runTask(id)!!

        assertEquals(AgentTaskStatus.FAILED, finished.status)
        assertEquals(AgentStepStatus.FAILED, finished.steps[0].status)
        assertTrue(finished.resultMessage.contains("could not be verified"))
    }

    @Test
    fun executorFailureStopsRemainingSteps() = runBlocking {
        val executed = mutableListOf<String>()
        val engine = AgentTaskEngine(
            executor = { step ->
                executed.add(step.id)
                AgentActionResult(step.id == "a", if (step.id == "a") "ok" else "boom")
            },
            verifier = { _, r -> r.success },
            confirmationGate = { _, _ -> true },
            idGenerator = { "t1" }
        )
        val id = engine.createTask("Fail second", listOf(step("a"), step("b"), step("c"))).getOrThrow()
        val finished = engine.runTask(id)!!
        assertEquals(AgentTaskStatus.FAILED, finished.status)
        assertEquals(listOf("a", "b"), executed)
        assertEquals(AgentStepStatus.PENDING, finished.steps[2].status)
    }

    @Test
    fun sensitiveStepRequiresConfirmationAndDenialCancelsWithoutExecution() = runBlocking {
        val h = Harness(confirm = { false })
        val id = h.engine.createTask("Sensitive", listOf(step("safe"), step("danger", sensitive = true)))
            .getOrThrow()

        val finished = h.engine.runTask(id)!!

        assertEquals(AgentTaskStatus.CANCELLED, finished.status)
        assertEquals(listOf("safe"), h.executed)
        assertEquals(listOf("danger"), h.confirmations)
        assertEquals(AgentStepStatus.CANCELLED, finished.steps[1].status)
    }

    @Test
    fun cancelRequestedDuringConfirmationPreventsExecution() = runBlocking {
        lateinit var engineRef: AgentTaskEngine
        var executed = false
        val engine = AgentTaskEngine(
            executor = { step ->
                executed = true
                AgentActionResult(true, "did ${step.id}")
            },
            verifier = { _, result -> result.success },
            confirmationGate = { task, _ ->
                engineRef.requestCancel(task.id)
                true
            },
            idGenerator = { "t-cancel-during-confirm" }
        )
        engineRef = engine
        val id = engine.createTask("Sensitive", listOf(step("danger", sensitive = true))).getOrThrow()
        val finished = engine.runTask(id)!!
        assertEquals(AgentTaskStatus.CANCELLED, finished.status)
        assertEquals(AgentStepStatus.CANCELLED, finished.steps[0].status)
        assertTrue(!executed)
    }

    @Test
    fun approvedSensitiveStepExecutes() = runBlocking {
        val h = Harness(confirm = { true })
        val id = h.engine.createTask("Sensitive", listOf(step("danger", sensitive = true))).getOrThrow()
        val finished = h.engine.runTask(id)!!
        assertEquals(AgentTaskStatus.SUCCEEDED, finished.status)
        assertEquals(listOf("danger"), h.confirmations)
        assertEquals(listOf("danger"), h.executed)
    }

    @Test
    fun cancelQueuedTaskPreventsExecution() = runBlocking {
        val h = Harness()
        val first = h.engine.createTask("First", listOf(step("a"))).getOrThrow()
        val second = h.engine.createTask("Second", listOf(step("b"))).getOrThrow()
        h.engine.requestCancel(second)

        val finishedFirst = h.engine.runTask(first)!!
        val finishedSecond = h.engine.runTask(second)!!

        assertEquals(AgentTaskStatus.SUCCEEDED, finishedFirst.status)
        assertEquals(AgentTaskStatus.CANCELLED, finishedSecond.status)
        assertEquals(listOf("a"), h.executed)
    }

    @Test
    fun tasksAreSerializedAcrossConcurrentRuns() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val startedFirst = CompletableDeferred<Unit>()
        val order = CopyOnWriteArrayList<String>()
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val taskCounter = AtomicInteger(0)

        val engine = AgentTaskEngine(
            executor = { step ->
                val now = active.incrementAndGet()
                maxActive.accumulateAndGet(now) { a, b -> maxOf(a, b) }
                if (step.id == "first") {
                    order.add("first-start")
                    startedFirst.complete(Unit)
                    gate.await()
                    order.add("first-end")
                } else {
                    order.add("second")
                }
                active.decrementAndGet()
                AgentActionResult(true, "ok")
            },
            verifier = { _, _ -> true },
            confirmationGate = { _, _ -> true },
            idGenerator = { "task-${taskCounter.incrementAndGet()}" }
        )
        val first = engine.createTask("one", listOf(step("first"))).getOrThrow()
        val second = engine.createTask("two", listOf(step("second"))).getOrThrow()

        val job1 = async { engine.runTask(first) }
        startedFirst.await()
        val job2 = async {
            yield()
            engine.runTask(second)
        }
        yield()
        gate.complete(Unit)
        job1.await()
        job2.await()

        assertEquals(1, maxActive.get())
        assertEquals(listOf("first-start", "first-end", "second"), order)
    }

    @Test
    fun rejectsInvalidTaskDefinitions() {
        val h = Harness()
        assertTrue(h.engine.createTask("   ", listOf(step("a"))).isFailure)
        assertTrue(h.engine.createTask("goal", emptyList()).isFailure)
        assertTrue(h.engine.createTask("goal", listOf(step("a"), step("a"))).isFailure)
        assertTrue(
            h.engine.createTask(
                "goal",
                listOf(AgentStep("", "title", "op"))
            ).isFailure
        )
        assertFalse(h.engine.createTask("goal", listOf(step("a"))).isFailure)
    }

    @Test
    fun unknownTaskIdReturnsNull() = runBlocking {
        val h = Harness()
        assertEquals(null, h.engine.runTask("missing"))
        assertEquals(0, h.verifyCalls.get())
    }
}
