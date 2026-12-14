package com.gideon.bridge

data class ChatRoom(
    val id: String,
    var name: String,
    val createdAt: Long = System.currentTimeMillis(),
    var lastMessage: String = "",
    var lastUpdated: Long = System.currentTimeMillis()
)