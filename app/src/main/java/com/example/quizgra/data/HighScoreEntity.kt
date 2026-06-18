package com.example.quizgra.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "high_scores")
data class HighScoreEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val playerName: String,
    val score: Int,
    val date: String
)