package com.gideon.bridge

import android.widget.Toast
import kotlinx.serialization.json.*

// ================================================================
// DEBUG-ONLY WORKSPACE TRIGGER
// ----------------------------------------------------------------
// Nothing in the real app calls workspaceManager.open() yet — that's
// the backend's job once it exists, sending a workspace.open event.
// Until then there's no way to actually see any workspace on screen.
// This gives a manual way in: long-press the orb to cycle through
// each built workspace with realistic sample data.
//
// Wrapped in BuildConfig.DEBUG so it never ships in a release build —
// delete this whole file once the real backend is sending real
// workspace.open events and this is no longer needed.
// ================================================================

private var debugWorkspaceIndex = 0
private var debugPermissionLevelIndex = 0

internal fun MainActivity.setupDebugWorkspaceTrigger() {
    if (!BuildConfig.DEBUG) return

    binding.gideonCore.setOnLongClickListener {
        val samples = listOf(
            "teaching" to debugTeachingSample(),
            "coding" to debugCodingSample(),
            "research" to debugResearchSample(),
            "planning" to debugPlanningSample(),
            "writing" to debugWritingSample(),
            "science" to debugScienceSample(),
            "file" to debugFileSample()
        )
        // Every 8th long-press shows the permission card instead of a
        // workspace, cycling through risk levels so all three visual
        // tiers (blue/orange/red) can actually be seen without a live
        // backend sending real permission.required events.
        if (debugWorkspaceIndex % (samples.size + 1) == samples.size) {
            val levels = listOf(
                PermissionLevel.read to "Read your calendar",
                PermissionLevel.device_control to "Open WhatsApp",
                PermissionLevel.destructive to "Delete Physics Notes.pdf"
            )
            val (level, action) = levels[debugPermissionLevelIndex % levels.size]
            debugPermissionLevelIndex++
            showPermissionCard(
                PermissionRequiredPayload(
                    permission_id = "debug-${System.currentTimeMillis()}",
                    action = action,
                    level = level,
                    reason = "To help with what you asked."
                )
            ) { decision -> Toast.makeText(this, "Debug: decision -> $decision", Toast.LENGTH_SHORT).show() }
            debugWorkspaceIndex++
            return@setOnLongClickListener true
        }

        val (name, payload) = samples[debugWorkspaceIndex % samples.size]
        debugWorkspaceIndex++

        Toast.makeText(this, "Debug: opening $name workspace", Toast.LENGTH_SHORT).show()
        workspaceManager.open(payload)
        true
    }
}

private fun debugFileSample() = WorkspaceOpenPayload(
    workspace = Workspace.file,
    title = "Files",
    mode = "default",
    data = buildJsonObject {
        put("title", JsonPrimitive("Documents"))
        put("blocks", buildJsonArray {
            add(buildJsonObject {
                put("type", JsonPrimitive("text")); put("style", JsonPrimitive("caption"))
                put("content", JsonPrimitive("Gideon found 4 files related to your request."))
            })
            add(buildJsonObject {
                put("type", JsonPrimitive("file_list"))
                put("items", buildJsonArray {
                    add(buildJsonObject { put("name", JsonPrimitive("Physics Notes")); put("type", JsonPrimitive("folder")) })
                    add(buildJsonObject { put("name", JsonPrimitive("Physics Notes.pdf")); put("type", JsonPrimitive("file")) })
                    add(buildJsonObject { put("name", JsonPrimitive("main.py")); put("type", JsonPrimitive("file")) })
                    add(buildJsonObject { put("name", JsonPrimitive("data.csv")); put("type", JsonPrimitive("file")) })
                })
            })
            add(buildJsonObject { put("type", JsonPrimitive("divider")) })
            add(buildJsonObject {
                put("type", JsonPrimitive("action_row"))
                put("actions", buildJsonArray {
                    add(JsonPrimitive("open")); add(JsonPrimitive("share"))
                    add(JsonPrimitive("organize")); add(JsonPrimitive("delete"))
                })
            })
        })
    }
)

private fun debugTeachingSample() = WorkspaceOpenPayload(
    workspace = Workspace.teaching,
    title = "Physics",
    mode = "lesson",
    data = buildJsonObject {
        put("topic", JsonPrimitive("Projectile Motion"))
        put("explanation", JsonPrimitive(
            "A projectile launched at an angle follows a curved path called a parabola, shaped by gravity pulling it downward while it keeps moving forward."
        ))
        put("message", JsonPrimitive("Let's start with the basics — what happens when you throw a ball at an angle?"))
        put("actions", buildJsonArray { add(JsonPrimitive("explain")); add(JsonPrimitive("practice")); add(JsonPrimitive("quiz")); add(JsonPrimitive("ask")) })
        put("progress", buildJsonObject {
            put("weak_areas", buildJsonArray { add(JsonPrimitive("Vector components")) })
        })
    }
)

private fun debugCodingSample() = WorkspaceOpenPayload(
    workspace = Workspace.coding,
    title = "main.py",
    mode = "editor",
    data = buildJsonObject {
        put("files", buildJsonArray { add(JsonPrimitive("main.py")); add(JsonPrimitive("data.csv")) })
        put("active_file", JsonPrimitive("main.py"))
        put("content", JsonPrimitive("def add(a, b):\n    return a + b\n\nprint(add(2, 3))"))
        put("run_output", JsonPrimitive("5\nProcess finished with exit code 0"))
        put("tests", buildJsonArray {
            add(buildJsonObject { put("name", JsonPrimitive("test_add_positive")); put("passed", JsonPrimitive(true)) })
            add(buildJsonObject { put("name", JsonPrimitive("test_add_negative")); put("passed", JsonPrimitive(false)) })
        })
        put("actions", buildJsonArray { add(JsonPrimitive("run")); add(JsonPrimitive("stop")); add(JsonPrimitive("ask")) })
    }
)

private fun debugResearchSample() = WorkspaceOpenPayload(
    workspace = Workspace.research,
    title = "Research",
    mode = "default",
    data = buildJsonObject {
        put("title", JsonPrimitive("Research"))
        put("subtitle", JsonPrimitive("Artificial Intelligence"))
        put("blocks", buildJsonArray {
            add(buildJsonObject { put("type", JsonPrimitive("text")); put("style", JsonPrimitive("heading")); put("content", JsonPrimitive("Findings")) })
            add(buildJsonObject { put("type", JsonPrimitive("text")); put("style", JsonPrimitive("body")); put("content", JsonPrimitive("AI systems learn patterns from data rather than following explicit rules for every case.")) })
            add(buildJsonObject { put("type", JsonPrimitive("divider")) })
            add(buildJsonObject {
                put("type", JsonPrimitive("source_list")); put("label", JsonPrimitive("Sources"))
                put("items", buildJsonArray {
                    add(buildJsonObject { put("title", JsonPrimitive("Introduction to Machine Learning")); put("url", JsonPrimitive("https://example.com/1")); put("status", JsonPrimitive("read")) })
                    add(buildJsonObject { put("title", JsonPrimitive("A Brief History of AI")); put("url", JsonPrimitive("https://example.com/2")); put("status", JsonPrimitive("pending")) })
                })
            })
            add(buildJsonObject {
                put("type", JsonPrimitive("action_row"))
                put("actions", buildJsonArray { add(JsonPrimitive("summarize")); add(JsonPrimitive("sources")) })
            })
        })
    }
)

private fun debugPlanningSample() = WorkspaceOpenPayload(
    workspace = Workspace.planning,
    title = "Planning",
    mode = "default",
    data = buildJsonObject {
        put("title", JsonPrimitive("My Week"))
        put("blocks", buildJsonArray {
            add(buildJsonObject {
                put("type", JsonPrimitive("schedule")); put("label", JsonPrimitive("This Week"))
                put("items", buildJsonArray {
                    add(buildJsonObject { put("day", JsonPrimitive("Monday")); put("label", JsonPrimitive("Physics")); put("time", JsonPrimitive("7:00 PM")) })
                    add(buildJsonObject { put("day", JsonPrimitive("Tuesday")); put("label", JsonPrimitive("Mathematics")); put("time", JsonPrimitive("6:00 PM")) })
                    add(buildJsonObject { put("day", JsonPrimitive("Wednesday")); put("label", JsonPrimitive("Coding")); put("time", JsonPrimitive("8:00 PM")) })
                })
            })
            add(buildJsonObject { put("type", JsonPrimitive("progress")); put("label", JsonPrimitive("Progress")); put("percent", JsonPrimitive(64)) })
        })
    }
)

private fun debugScienceSample() = WorkspaceOpenPayload(
    workspace = Workspace.science,
    title = "Science",
    mode = "default",
    data = buildJsonObject {
        put("title", JsonPrimitive("Projectile Simulation"))
        put("blocks", buildJsonArray {
            add(buildJsonObject { put("type", JsonPrimitive("graph")); put("label", JsonPrimitive("Trajectory")) })
            add(buildJsonObject {
                put("type", JsonPrimitive("variables"))
                put("items", buildJsonArray {
                    add(buildJsonObject { put("name", JsonPrimitive("Velocity")); put("value", JsonPrimitive("20 m/s")) })
                    add(buildJsonObject { put("name", JsonPrimitive("Angle")); put("value", JsonPrimitive("45°")) })
                    add(buildJsonObject { put("name", JsonPrimitive("Gravity")); put("value", JsonPrimitive("9.8 m/s²")) })
                })
            })
            add(buildJsonObject {
                put("type", JsonPrimitive("action_row"))
                put("actions", buildJsonArray { add(JsonPrimitive("run_simulation")) })
            })
            add(buildJsonObject { put("type", JsonPrimitive("divider")) })
            add(buildJsonObject { put("type", JsonPrimitive("text")); put("style", JsonPrimitive("heading")); put("content", JsonPrimitive("Result")) })
            add(buildJsonObject {
                put("type", JsonPrimitive("variables"))
                put("items", buildJsonArray {
                    add(buildJsonObject { put("name", JsonPrimitive("Range")); put("value", JsonPrimitive("40.8 m")) })
                })
            })
        })
    }
)

private fun debugWritingSample() = WorkspaceOpenPayload(
    workspace = Workspace.writing,
    title = "Writing",
    mode = "default",
    data = buildJsonObject {
        put("title", JsonPrimitive("Untitled Report"))
        put("blocks", buildJsonArray {
            add(buildJsonObject { put("type", JsonPrimitive("text")); put("style", JsonPrimitive("heading")); put("content", JsonPrimitive("Introduction")) })
            add(buildJsonObject { put("type", JsonPrimitive("text")); put("style", JsonPrimitive("body")); put("content", JsonPrimitive("Lorem ipsum dolor sit amet, this is placeholder body text for the first section of the document.")) })
            add(buildJsonObject { put("type", JsonPrimitive("divider")) })
            add(buildJsonObject { put("type", JsonPrimitive("text")); put("style", JsonPrimitive("caption")); put("content", JsonPrimitive("Gideon — 3 suggestions")) })
            add(buildJsonObject {
                put("type", JsonPrimitive("action_row"))
                put("actions", buildJsonArray {
                    add(JsonPrimitive("improve")); add(JsonPrimitive("rewrite"))
                    add(JsonPrimitive("research")); add(JsonPrimitive("continue"))
                })
            })
        })
    }
)
