package com.yakhrevan.lifetrack

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Optional study routine; no automatic seeding or overwriting user-created tasks. */
internal object EngineeringLearningPlan {
    data class Session(val key: String, val title: String, val weekday: Int, val time: String, val minutes: Int, val description: String)

    val sessions = listOf(
        Session("robotics", "Robotics foundations & mathematics", 1, "06:30", 45, "Linear algebra and rotations → kinematics and dynamics → optimization. Derive one equation, implement it, and explain the result."),
        Session("software", "Modern C++ / Python & systems", 2, "06:30", 45, "RAII, STL, concurrency, Linux and networking → architecture, profiling and tests. Solve one problem without copying generated code."),
        Session("navigation", "ROS 2, SLAM & navigation", 3, "06:30", 45, "DDS, QoS, TF2, executors → EKF, SLAM, Nav2, planners and controllers. Run one simulation or diagnostic experiment."),
        Session("embedded", "Embedded systems & control", 4, "06:30", 45, "STM32 timers, encoders, buses and RTOS → PID, state-space and MPC. Simulate or measure one engineering parameter."),
        Session("vision", "OpenCV, computer vision & perception", 5, "06:30", 45, "Camera calibration, filtering, features, geometry → optical flow, pose estimation, stereo and 3D perception. Build a small OpenCV pipeline."),
        Session("ai", "Machine learning, AI & new technology", 6, "06:30", 45, "NumPy, statistics and classical ML → PyTorch, neural networks, robot learning, embodied AI and VLA. Compare a new technique against a baseline."),
        Session("lab", "Weekly R&D lab, CAD & review", 7, "09:00", 120, "Build and test a small robotics experiment; alternate SolidWorks mechanical assemblies/tolerances and Blender simulation assets. Record metrics, mistakes, and next-week priorities."),
        Session("research", "Research paper & engineering blog", 0, "13:00", 10, "Skim abstract, figures and conclusion; note the method, result and limitation. Rotate arXiv robotics, ROS Discourse, IEEE Spectrum and official engineering documentation. Verify dates and claims; pick one paper for the weekly lab.")
    )

    fun tasks(now: LocalDateTime): List<TaskItem> = sessions.map { session ->
        val time = LocalTime.parse(session.time)
        val first = (0L..7L).asSequence().map { now.toLocalDate().plusDays(it) }
            .first { (session.weekday == 0 || it.dayOfWeek.value == session.weekday) && it.atTime(time).isAfter(now) }
        TaskItem(
            id = "engineering-learning-v1-${session.key}",
            title = session.title,
            description = "${session.minutes} minutes. ${session.description}",
            priority = "Medium",
            startDate = first.toString(),
            dueDate = first.toString(),
            dueTime = session.time,
            category = "Engineering Learning",
            repeatType = if (session.weekday == 0) "Daily" else "Weekly",
            reminderEnabled = true,
            reminderTime = session.time,
            reminderDays = if (session.weekday == 0) emptySet() else setOf(session.weekday),
            notificationMessage = "${session.minutes} min • ${session.title}. Open Tasks for the study focus."
        )
    }

    fun missingTasks(existing: List<TaskItem>, now: LocalDateTime): List<TaskItem> {
        val ids = existing.map { it.id }.toSet()
        return tasks(now).filterNot { it.id in ids }
    }

    fun importMissing(context: Context): Int {
        val pending = missingTasks(TaskRepository.getTasks(context, includeArchived = true), LocalDateTime.now())
        pending.forEach { TaskRepository.saveTask(context, it) }
        return pending.size
    }
}
