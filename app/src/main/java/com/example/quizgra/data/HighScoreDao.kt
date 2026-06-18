package com.example.quizgra.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface HighScoreDao {

    @Insert
    suspend fun insert(highScore: HighScoreEntity)

    @Query("SELECT * FROM high_scores ORDER BY score DESC LIMIT 15")
    suspend fun getTop15(): List<HighScoreEntity>
}