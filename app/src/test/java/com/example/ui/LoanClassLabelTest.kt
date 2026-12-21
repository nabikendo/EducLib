package com.example.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LoanClassLabelTest {
    @Test
    fun alunoNaoRepeteOVinculo() {
        assertEquals("Turma 8º A", loanClassLabel("Aluno - 8º A"))
    }

    @Test
    fun professorMostraOVinculoUmaVez() {
        assertEquals("Professor · Sem Turma", loanClassLabel("Prof - Sem Turma"))
    }

    @Test
    fun textoSemPrefixoContinuaComoTurma() {
        assertEquals("Turma 9º B", loanClassLabel("9º B"))
    }
}
