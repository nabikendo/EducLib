package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reservations")
data class ReservationEntity(
    @PrimaryKey(autoGenerate = true) override val id: Int = 0,
    val bookId: Int,
    val bookTitle: String,
    val borrowerName: String,
    val borrowerClass: String,
    val requestDate: Long = System.currentTimeMillis(),
    // Adicionado na versão 12 do banco. Backups antigos não têm o campo e voltam como WAITING.
    @ColumnInfo(defaultValue = STATUS_WAITING) val status: String = STATUS_WAITING,
    val borrowerId: Int? = null,
    override val uid: String = "",
    override val updatedAt: Long = 0
) : Tracked {
    companion object {
        const val STATUS_WAITING = "WAITING"
        const val STATUS_APPROVED = "APPROVED"
        const val STATUS_REJECTED = "REJECTED"
    }
}
