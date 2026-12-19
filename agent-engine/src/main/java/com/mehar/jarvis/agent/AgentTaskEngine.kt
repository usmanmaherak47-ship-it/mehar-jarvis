package com.mehar.jarvis.agent

enum class AgentTaskStatus {
    QUEUED,
    RUNNING,
    AWAITING_CONFIRMATION,
    SUCCEEDED,
    FAILED,
    CANCELLED
}

enum class AgentStepStatus {
    PENDING,
    RUNNING,
    AWAITING_CONFIRMATION,
    SUCCEEDED,
    FAILED,
    CANCELLED
}

data class AgentStep(
    val id: String,
    val title: String,
    val operation: String,
    val requiresConfirmation: Boolean = false
)

data class AgentStepProgress(
    val step: AgentStep,
    val status: AgentStepStatus = AgentStepStatus.PENDING,
    val detail: String = ""
)

data class AgentTask(
    val id: String,
    val goal: String,
    val status: AgentTaskStatus = AgentTaskStatus.QUEUED,
    val steps: List<AgentStepProgress> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = createdAtMillis,
    val resultMessage: String = ""
)

data class AgentActionResult(
    val success: Boolean,
    val message: String
)

/** Executes one concrete step (e.g. phone intent, API call); must never fake success. */
fun interface AgentActionExecutor {
    suspend fun execute(step: AgentStep): AgentActionResult
}

/** Independently verifies that an executed step actually achieved its intended effect. */
fun interface AgentActionVerifier {
    suspend fun verify(step: AgentStep, result: AgentActionResult): Boolean
}

/** Pauses sensitive/irreversible steps until the Owner explicitly confirms. */
fun interface AgentConfirmationGate {
    suspend fun requestConfirmation(task: AgentTask, step: AgentStep): Boolean
}

/**
 * Serialized, verified task engine.
 *
 * - Every task is executed under one [Mutex], so conflicting operations never overlap.
 * - Sensitive steps pause for [AgentConfirmationGate]; denial cancels the task honestly.
 * - A step is marked succeeded only when the executor succeeded AND the verifier confirmed.
 * - No fake completion, no background side effects outside explicit Owner-visible runs.
 */
class AgentTaskEngine(
    private val executor: AgentActionExecutor,
    private val verifier: AgentActionVerifier,
    private val confirmationGate: AgentConfirmationGate,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { "task-${System.currentTimeMillis()}-${(1000..9999).random()}" }
) {

    private val mutex = kotlinx.coroutines.sync.Mutex()
    private val _tasks = kotlinx.coroutines.flow.MutableStateFlow<List<AgentTask>>(emptyList())
    val tasks: kotlinx.coroutines.flow.StateFlow<List<AgentTask>> = _tasks

    @Volatile
    private val cancelled = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun createTask(goal: String, steps: List<AgentStep>): Result<String> {
        val cleanGoal = goal.trim().take(MAX_GOAL_LENGTH)
        if (cleanGoal.isEmpty()) return Result.failure(IllegalArgumentException("Task goal is required."))
        if (steps.isEmpty()) return Result.failure(IllegalArgumentException("At least one step is required."))
        if (steps.size > MAX_STEPS) return Result.failure(IllegalArgumentException("Too many steps."))
        if (steps.map { it.id }.toSet().size != steps.size) {
            return Result.failure(IllegalArgumentException("Step ids must be unique."))
        }
        if (steps.any { it.id.isBlank() || it.title.isBlank() || it.operation.isBlank() }) {
            return Result.failure(IllegalArgumentException("Every step needs an id, title and operation."))
        }
        val now = clock()
        val task = AgentTask(
            id = idGenerator(),
            goal = cleanGoal,
            status = AgentTaskStatus.QUEUED,
            steps = steps.map { AgentStepProgress(it) },
            createdAtMillis = now,
            updatedAtMillis = now
        )
        _tasks.value = (_tasks.value + task).takeLast(MAX_HISTORY)
        return Result.success(task.id)
    }

    /**
     * Runs [taskId] to a terminal state. Returns null if the task id is unknown.
     * The task is serialized with all other agent runs.
     */
    suspend fun runTask(taskId: String): AgentTask? {
        var snapshot = findTask(taskId) ?: return null
        if (snapshot.status != AgentTaskStatus.QUEUED) return snapshot

        mutex.lock()
        try {
            snapshot = findTask(taskId) ?: return null
            if (snapshot.status != AgentTaskStatus.QUEUED) return snapshot
            if (cancelled.remove(taskId)) return cancelNow(taskId)

            updateTask(taskId) { it.copy(status = AgentTaskStatus.RUNNING, resultMessage = "Running") }

            for (index in snapshot.steps.indices) {
                val task = findTask(taskId) ?: return null
                if (cancelled.remove(taskId)) return cancelNow(taskId)
                val progress = task.steps[index]
                val step = progress.step

                if (step.requiresConfirmation) {
                    updateStep(taskId, index, AgentStepStatus.AWAITING_CONFIRMATION, "Waiting for Owner confirmation")
                    updateTask(taskId) { it.copy(status = AgentTaskStatus.AWAITING_CONFIRMATION) }
                    val approved = runCatching { confirmationGate.requestConfirmation(task, step) }
                        .getOrDefault(false)
                    if (!approved) {
                        updateStep(taskId, index, AgentStepStatus.CANCELLED, "Owner did not confirm this step")
                        return finishTask(taskId, AgentTaskStatus.CANCELLED, "Cancelled by Owner; no changes were made.")
                    }
                    if (cancelled.remove(taskId)) return cancelNow(taskId)
                    updateTask(taskId) { it.copy(status = AgentTaskStatus.RUNNING) }
                }

                if (cancelled.remove(taskId)) return cancelNow(taskId)
                updateStep(taskId, index, AgentStepStatus.RUNNING, "Executing")
                val result = runCatching { executor.execute(step) }.fold(
                    onSuccess = { it },
                    onFailure = { AgentActionResult(false, "Executor error: ${it.message ?: it.javaClass.simpleName}") }
                )
                if (!result.success) {
                    updateStep(taskId, index, AgentStepStatus.FAILED, result.message.ifBlank { "Step failed" })
                    return finishTask(taskId, AgentTaskStatus.FAILED, "Step '${step.title}' failed: ${result.message}")
                }
                val verified = runCatching { verifier.verify(step, result) }.getOrDefault(false)
                if (!verified) {
                    updateStep(taskId, index, AgentStepStatus.FAILED, "Verification failed: ${result.message}")
                    return finishTask(
                        taskId,
                        AgentTaskStatus.FAILED,
                        "Step '${step.title}' could not be verified; not reporting success."
                    )
                }
                updateStep(taskId, index, AgentStepStatus.SUCCEEDED, result.message.ifBlank { "Verified" })
            }
            return finishTask(taskId, AgentTaskStatus.SUCCEEDED, "All steps completed and verified.")
        } finally {
            mutex.unlock()
        }
    }

    fun requestCancel(taskId: String) {
        val task = findTask(taskId) ?: return
        if (task.status.isTerminal()) return
        cancelled.add(taskId)
        if (task.status == AgentTaskStatus.QUEUED) {
            cancelNow(taskId)
        }
    }

    fun clearFinished() {
        _tasks.value = _tasks.value.filterNot { it.status.isTerminal() }
    }

    private fun cancelNow(taskId: String): AgentTask? {
        val task = findTask(taskId) ?: return null
        updateTask(taskId) { current ->
            current.copy(
                status = AgentTaskStatus.CANCELLED,
                resultMessage = "Cancelled before completion.",
                steps = current.steps.map { progress ->
                    if (progress.status == AgentStepStatus.SUCCEEDED) progress
                    else progress.copy(status = AgentStepStatus.CANCELLED, detail = "Cancelled")
                }
            )
        }
        return findTask(taskId)
    }

    private fun finishTask(taskId: String, status: AgentTaskStatus, message: String): AgentTask? {
        updateTask(taskId) { it.copy(status = status, resultMessage = message) }
        return findTask(taskId)
    }

    private fun findTask(taskId: String): AgentTask? = _tasks.value.firstOrNull { it.id == taskId }

    private fun updateTask(taskId: String, transform: (AgentTask) -> AgentTask) {
        val now = clock()
        _tasks.value = _tasks.value.map { task ->
            if (task.id == taskId) transform(task).copy(updatedAtMillis = now) else task
        }
    }

    private fun updateStep(taskId: String, index: Int, status: AgentStepStatus, detail: String) {
        updateTask(taskId) { task ->
            task.copy(
                steps = task.steps.mapIndexed { i, progress ->
                    if (i == index) progress.copy(status = status, detail = detail) else progress
                }
            )
        }
    }

    private fun AgentTaskStatus.isTerminal(): Boolean =
        this == AgentTaskStatus.SUCCEEDED || this == AgentTaskStatus.FAILED || this == AgentTaskStatus.CANCELLED

    companion object {
        const val MAX_GOAL_LENGTH = 500
        const val MAX_STEPS = 12
        const val MAX_HISTORY = 50
    }
}
