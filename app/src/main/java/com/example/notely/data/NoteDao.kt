
package com.example.notely.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {

    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun getAllNotes(): Flow<List<NoteEntity>>

    @Insert
    suspend fun insertNote(note: NoteEntity): Long

    @Query("UPDATE notes SET title = :title, content = :content, tag = :tag WHERE id = :id")
    suspend fun updateText(id: Int, title: String, content: String, tag: String): Int

    @Query("UPDATE notes SET isFavorite = NOT isFavorite WHERE id = :id")
    suspend fun toggleFavorite(id: Int): Int

    @Delete
    suspend fun deleteNote(note: NoteEntity): Int
}
