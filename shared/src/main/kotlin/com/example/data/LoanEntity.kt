package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "loans")
data class LoanEntity(
    @PrimaryKey(autoGenerate = true) override val id: Int = 0,
    val bookId: Int,
    val bookTitle: String,
    val bookAuthor: String,
    val borrowerName: String,
    val borrowerClass: String,
    val loanDate: Long, // Start timestamp
    val dueDate: Long,  // Prazo: vale o dia inteiro em que cai, não a hora (veja daysPastDue)
    val returnDate: Long? = null, // Actual return timestamp (null if still borrowed)
    val quantity: Int = 1, // Borrowed book quantity
    /** Cadastro de quem pegou. Nulo só em registros antigos que não deu para ligar com certeza. */
    val borrowerId: Int? = null,
    override val uid: String = "",
    override val updatedAt: Long = 0
) : Tracked {
    fun calculatedIsOverdue(): Boolean = isOverdue(System.currentTimeMillis())
}
