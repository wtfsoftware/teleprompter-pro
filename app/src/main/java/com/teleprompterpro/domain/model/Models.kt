package com.teleprompterpro.domain.model

data class Script(
    val id: Long = 0L,
    val folderId: Long? = null,
    val title: String,
    val body: String,
    val lastSegmentIndex: Int = 0,
    val updatedAt: Long = 0L,
)

data class Folder(
    val id: Long = 0L,
    val name: String,
)
