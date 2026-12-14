package com.gideon.bridge

import android.app.AlertDialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import android.graphics.Color
import android.graphics.Typeface

class RoomAdapter(
    private val context: Context,
    private val rooms: MutableList<ChatRoom>,
    private val activeRoomId: String,
    private val onRoomClick: (ChatRoom) -> Unit,
    private val onRoomDelete: (ChatRoom) -> Unit,
    private val onRoomRename: (ChatRoom, String) -> Unit
) : RecyclerView.Adapter<RoomAdapter.RoomViewHolder>() {

    private var currentActiveId = activeRoomId

    inner class RoomViewHolder(val view: LinearLayout) :
        RecyclerView.ViewHolder(view)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): RoomViewHolder {

        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 28, 48, 28)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        return RoomViewHolder(layout)
    }

    override fun onBindViewHolder(
        holder: RoomViewHolder,
        position: Int
    ) {
        val room = rooms[position]
        val isActive = room.id == currentActiveId

        holder.view.removeAllViews()

        // room name
        val nameView = TextView(context).apply {
            text = room.name
            textSize = 15f
            setTextColor(
                if (isActive) Color.parseColor("#2563EB")
                else Color.parseColor("#E2E8F0")
            )
            if (isActive) setTypeface(null, Typeface.BOLD)
        }

        // last message preview
        val previewView = TextView(context).apply {
            text = if (room.lastMessage.isNotEmpty())
                room.lastMessage
            else "No messages yet"
            textSize = 12f
            // contrast fix: was #64748B (3.67-3.72:1 against this row's
            // dark backgrounds) — now 5.64:1
            setTextColor(Color.parseColor("#8494A8"))
            maxLines = 1
        }

        holder.view.addView(nameView)
        holder.view.addView(previewView)

        // highlight active room
        holder.view.setBackgroundColor(
            if (isActive) Color.parseColor("#0D1A1F")
            else Color.TRANSPARENT
        )

        // click to open room
        holder.view.setOnClickListener {
            onRoomClick(room)
        }

        // long press for rename and delete
        holder.view.setOnLongClickListener {
            showRoomOptions(room)
            true
        }
    }

    override fun getItemCount() = rooms.size

    fun setActiveRoom(roomId: String) {
        currentActiveId = roomId
        notifyDataSetChanged()
    }

    private fun showRoomOptions(room: ChatRoom) {
        AlertDialog.Builder(context)
            .setTitle(room.name)
            .setItems(arrayOf("Rename", "Delete")) { _, which ->
                when (which) {
                    0 -> showRenameDialog(room)
                    1 -> showDeleteConfirm(room)
                }
            }
            .show()
    }

    private fun showRenameDialog(room: ChatRoom) {
        val input = EditText(context).apply {
            setText(room.name)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
        }

        val container = FrameLayout(context).apply {
            setPadding(48, 24, 48, 0)
            addView(input)
        }

        AlertDialog.Builder(context)
            .setTitle("Rename chat")
            .setView(container)
            .setPositiveButton("Save") { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    room.name = newName
                    onRoomRename(room, newName)
                    notifyDataSetChanged()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showDeleteConfirm(room: ChatRoom) {
        AlertDialog.Builder(context)
            .setTitle("Delete chat")
            .setMessage("Delete \"${room.name}\"? This cannot be undone.")
            .setPositiveButton("Delete") { _, _ ->
                onRoomDelete(room)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}