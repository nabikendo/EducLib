package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ReservationDao {
    @Query("SELECT * FROM reservations ORDER BY requestDate ASC")
    fun getAllReservations(): Flow<List<ReservationEntity>>

    @Query("SELECT * FROM reservations WHERE bookId = :bookId ORDER BY requestDate ASC")
    fun getReservationsForBook(bookId: Int): Flow<List<ReservationEntity>>

    @Query("SELECT * FROM reservations ORDER BY requestDate ASC")
    suspend fun getAllReservationsSnapshot(): List<ReservationEntity>

    @Query("DELETE FROM reservations")
    suspend fun deleteAllReservations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReservation(reservation: ReservationEntity): Long

    @Delete
    suspend fun deleteReservation(reservation: ReservationEntity)

    @Query("DELETE FROM reservations WHERE id = :id")
    suspend fun deleteReservationById(id: Int)

    @Query("SELECT * FROM reservations WHERE id = :id LIMIT 1")
    suspend fun getReservationById(id: Int): ReservationEntity?

    @Query("UPDATE reservations SET status = :status, updatedAt = :now WHERE id = :id")
    suspend fun updateReservationStatus(id: Int, status: String, now: Long): Int

    @Query("DELETE FROM reservations WHERE bookId = :bookId")
    suspend fun deleteReservationsForBook(bookId: Int)

    @Query("UPDATE reservations SET borrowerName = :name WHERE borrowerId = :borrowerId")
    suspend fun renameBorrower(borrowerId: Int, name: String)
}
