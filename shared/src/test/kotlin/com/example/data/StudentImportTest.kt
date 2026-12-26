package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class StudentImportTest {

    // ------------------------------------------------------------------ CSV

    @Test fun readsExcelBrazilCsvWithSemicolonsAndAccentsInWindows1252() {
        val text = "Nome do Aluno;Turma;Matrícula;Telefone\r\nJoão Conceição;13.01;0123;(63) 99999-0000\r\n"
        val rows = SpreadsheetReader.read("turma.csv", text.toByteArray(charset("windows-1252"))).single().rows
        assertEquals(listOf("Nome do Aluno", "Turma", "Matrícula", "Telefone"), rows[0].cells)
        assertEquals(listOf("João Conceição", "13.01", "0123", "(63) 99999-0000"), rows[1].cells)
    }

    @Test fun readsUtf8WithBomCommasQuotesAndLineBreaksInsideQuotes() {
        val text = "\uFEFFnome,turma\n\"Silva, Ana\",\"8º\nA\"\n\"Rui \"\"Zé\"\"\",9B\n"
        val rows = SpreadsheetReader.read("x.csv", text.toByteArray(Charsets.UTF_8)).single().rows
        assertEquals(listOf("nome", "turma"), rows[0].cells)
        assertEquals(listOf("Silva, Ana", "8º\nA"), rows[1].cells)
        assertEquals(listOf("Rui \"Zé\"", "9B"), rows[2].cells)
        assertEquals(4, rows[2].number)
    }

    @Test fun refusesTheOldExcelFormatWithAClearMessage() {
        try {
            SpreadsheetReader.read("turma.xls", byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0, 0))
            fail()
        } catch (e: SpreadsheetException) {
            assertTrue(e.message!!.contains(".xlsx"))
        }
    }

    // ------------------------------------------------------------------ XLSX

    @Test fun readsXlsxWithSharedStringsInlineTextNumbersAndGaps() {
        val sheets = SpreadsheetReader.read("sge.xlsx", xlsx(
            sheets = listOf("Turma 13.01" to """
                <row r="1"><c r="A1" t="s"><v>0</v></c></row>
                <row r="3"><c r="A3" t="s"><v>1</v></c><c r="B3" t="inlineStr"><is><t>Turma</t></is></c><c r="D3" t="s"><v>2</v></c><c r="E3" t="s"><v>3</v></c></row>
                <row r="4"><c r="A4" t="s"><v>4</v></c><c r="B4" t="str"><v>13.01</v></c><c r="D4"><v>1234</v></c><c r="E4"><v>6.3999990000E10</v></c></row>
            """, "Resumo" to """<row r="1"><c r="A1" t="inlineStr"><is><t>nada</t></is></c></row>"""),
            shared = listOf("RELAÇÃO DE ALUNOS", "Nome do(a) Aluno(a)", "Matrícula", "Celular", "Ana <r><t>Clara</t></r>")
        ))
        assertEquals(listOf("Turma 13.01", "Resumo"), sheets.map { it.name })
        val rows = sheets[0].rows
        assertEquals(listOf(1, 3, 4), rows.map { it.number })
        assertEquals(listOf("Nome do(a) Aluno(a)", "Turma", "", "Matrícula", "Celular"), rows[1].cells)
        assertEquals(listOf("Ana Clara", "13.01", "", "1234", "63999990000"), rows[2].cells)
    }

    @Test fun refusesXmlWithDoctypeSoNoEntityIsEverResolved() {
        val evil = xlsx(listOf("A" to """<row r="1"><c r="A1" t="inlineStr"><is><t>&x;</t></is></c></row>"""), emptyList(),
            prologue = """<!DOCTYPE w [<!ENTITY x SYSTEM "file:///etc/passwd">]>""")
        try {
            SpreadsheetReader.read("x.xlsx", evil)
            fail()
        } catch (e: SpreadsheetException) {
            assertTrue(e.message!!.contains("segurança"))
        }
    }

    @Test fun columnLettersBecomeIndexes() {
        assertEquals(0, SpreadsheetReader.columnIndex("A1"))
        assertEquals(25, SpreadsheetReader.columnIndex("Z9"))
        assertEquals(54, SpreadsheetReader.columnIndex("BC12"))
        assertNull(SpreadsheetReader.columnIndex("12"))
    }

    // ------------------------------------------------------------------ Mapeamento

    @Test fun findsTheHeaderBelowTitleLinesAndIgnoresMothersName() {
        val sheet = SheetData("x", listOf(
            SheetRow(1, listOf("SECRETARIA DA EDUCAÇÃO")),
            SheetRow(2, listOf("")),
            SheetRow(3, listOf("Nº", "Nome da Mãe", "Nome do Aluno", "Série/Turma", "Data da Matrícula", "Matrícula", "Telefone do responsável")),
            SheetRow(4, listOf("1", "Maria", "Pedro", "13.01", "01/02/2026", "555", "63 9999"))
        ))
        val m = StudentImport.guessMapping(sheet)
        assertEquals(2, m.headerRow)
        assertEquals(2, m.column(StudentField.NAME))
        assertEquals(3, m.column(StudentField.CLASS))
        assertEquals(5, m.column(StudentField.ENROLLMENT))
        assertEquals(6, m.column(StudentField.PHONE))
    }

    /** O arquivo que o SGE Diário gera em "Levar as turmas para o Atlas e o EducLib": várias turmas, número de chamada e sem matrícula. */
    @Test fun readsTheClassListFromSgeDiarioWithoutTakingTheRollNumberAsEnrollment() {
        val text = "\uFEFFNúmero;Nome;Turma\r\n1;\"Ana Clara Souza\";\"13.01\"\r\n2;\"João da Silva\";\"13.01\"\r\n;\"Sem Número Alves\";\"13.01\"\r\n1;\"Caio Rocha Dias\";\"13.02\"\r\n"
        val sheet = SpreadsheetReader.read("SGE-lista-de-estudantes.csv", text.toByteArray(Charsets.UTF_8)).single()
        val mapping = StudentImport.guessMapping(sheet)
        assertEquals(mapOf(StudentField.NAME to 1, StudentField.CLASS to 2), mapping.columns)
        val plan = StudentImport.plan(sheet, mapping, listOf(BorrowerEntity(1, "JOAO DA SILVA", "Aluno", "777", classRoom = "13.01")))
        assertEquals(listOf(ImportStatus.NEW, ImportStatus.ALREADY_REGISTERED, ImportStatus.NEW, ImportStatus.NEW), plan.rows.map { it.status })
        assertEquals(listOf("Ana Clara Souza" to "13.01", "Sem Número Alves" to "13.01", "Caio Rocha Dias" to "13.02"), plan.toBorrowers().map { it.name to it.classRoom })
        assertTrue("o número da chamada não vira matrícula", plan.toBorrowers().none { StudentImport.enrollmentKey(it.identifier) != null })
    }

    @Test fun withoutHeadersSuggestsNameInTheFirstColumn() {
        val m = StudentImport.guessMapping(SheetData("x", listOf(SheetRow(1, listOf("Ana", "13.01")))))
        assertNull(m.headerRow)
        assertEquals(mapOf(StudentField.NAME to 0), m.columns)
    }

    @Test fun choosingAColumnForOneFieldTakesItFromAnother() {
        val m = ColumnMapping(0, mapOf(StudentField.NAME to 0, StudentField.CLASS to 1)).with(StudentField.ENROLLMENT, 1)
        assertEquals(mapOf(StudentField.NAME to 0, StudentField.ENROLLMENT to 1), m.columns)
    }

    // ------------------------------------------------------------------ Prévia e repetidos

    private val existing = listOf(
        BorrowerEntity(1, "João da Silva", "Aluno", "Sem Matrícula", classRoom = "13.01"),
        BorrowerEntity(2, "Ana Souza", "Aluno", "777", classRoom = "13.02"),
        BorrowerEntity(3, "Carla Dias", "Professor", "1001", classRoom = "13.01")
    )
    private val mapping = ColumnMapping(0, mapOf(StudentField.NAME to 0, StudentField.CLASS to 1, StudentField.ENROLLMENT to 2, StudentField.PHONE to 3))

    private fun sheet(vararg rows: List<String>) =
        SheetData("x", listOf(SheetRow(1, listOf("Nome", "Turma", "Matrícula", "Telefone"))) + rows.mapIndexed { i, r -> SheetRow(i + 2, r) })

    @Test fun sameEnrollmentIsTheSamePersonEvenWithLeadingZerosOrAnotherClass() {
        val plan = StudentImport.plan(sheet(listOf("ANA SOUZA", "23.02", "000777", "")), mapping, existing)
        assertEquals(ImportStatus.ALREADY_REGISTERED, plan.rows.single().status)
    }

    @Test fun withoutEnrollmentTheNameInTheSameClassDecidesIgnoringAccentsAndCase() {
        val plan = StudentImport.plan(sheet(
            listOf("JOAO DA  SILVA", "13.01", "4321", ""),  // o cadastro dele não tem matrícula
            listOf("João da Silva", "13.03", "", "")         // outra turma: outra pessoa
        ), mapping, existing)
        assertEquals(listOf(ImportStatus.ALREADY_REGISTERED, ImportStatus.NEW), plan.rows.map { it.status })
    }

    @Test fun differentEnrollmentsWithTheSameNameAreTwoPeople() {
        val plan = StudentImport.plan(sheet(listOf("Ana Souza", "13.02", "888", "")), mapping, existing)
        assertEquals(ImportStatus.NEW, plan.rows.single().status)
    }

    @Test fun teachersAreNeverTakenForStudents() {
        val plan = StudentImport.plan(sheet(listOf("Carla Dias", "13.01", "1001", "")), mapping, existing)
        assertEquals(ImportStatus.NEW, plan.rows.single().status)
    }

    @Test fun repeatedLinesEnterOnceAndIncompleteLinesStayOut() {
        val plan = StudentImport.plan(sheet(
            listOf("Bia Lima", "13.01", "50", "63 98888-1111"),
            listOf("Bia Lima", "13.01", "050", ""),
            listOf("", "13.01", "51", ""),
            listOf("Caio", "", "52", ""),
            listOf("", "", "", "")
        ), mapping, existing)
        assertEquals(listOf(ImportStatus.NEW, ImportStatus.REPEATED_IN_FILE, ImportStatus.MISSING_NAME, ImportStatus.MISSING_CLASS), plan.rows.map { it.status })
        assertEquals("linha 2", plan.rows[1].matchedWith)
        val saved = plan.toBorrowers().single()
        assertEquals(BorrowerEntity(name = "Bia Lima", type = "Aluno", identifier = "50", phone = "63 98888-1111", classRoom = "13.01"), saved)
    }

    @Test fun aClassForEveryoneFillsOnlyTheEmptyOnes() {
        val noClass = mapping.with(StudentField.CLASS, null)
        val plan = StudentImport.plan(sheet(listOf("Caio", "ignorada", "", "")), noClass, existing, defaultClass = " 13.04 ")
        assertEquals("13.04", plan.toBorrowers().single().classRoom)
        val mixed = StudentImport.plan(sheet(listOf("Caio", "", "", ""), listOf("Duda", "13.05", "", "")), mapping, existing, defaultClass = "13.04")
        assertEquals(listOf("13.04", "13.05"), mixed.toBorrowers().map { it.classRoom })
    }

    @Test fun summaryCountsWhatHappensToEachLine() {
        val plan = StudentImport.plan(sheet(listOf("Novo", "13.01", "", ""), listOf("Ana Souza", "13.02", "777", "")), mapping, existing)
        assertEquals(listOf("1 aluno novo será cadastrado.", "1 já está cadastrado e fica como está."), plan.summaryLines())
    }

    // ------------------------------------------------------------------ Apoio

    private fun xlsx(sheets: List<Pair<String, String>>, shared: List<String>, prologue: String = ""): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            fun put(name: String, body: String) { z.putNextEntry(ZipEntry(name)); z.write(body.toByteArray(Charsets.UTF_8)); z.closeEntry() }
            put("[Content_Types].xml", "<Types/>")
            put("xl/workbook.xml", """<?xml version="1.0"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                sheets.mapIndexed { i, (n, _) -> """<sheet name="$n" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") + "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", """<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } + "</Relationships>")
            if (shared.isNotEmpty()) put("xl/sharedStrings.xml", """<?xml version="1.0"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
                shared.joinToString("") { s -> if (s.contains("<r>")) "<si><r><t>${s.substringBefore("<r>")}</t></r>${s.substring(s.indexOf("<r>"))}<rPh><t>x</t></rPh></si>" else "<si><t>$s</t></si>" } + "</sst>")
            sheets.forEachIndexed { i, (_, rows) ->
                put("xl/worksheets/sheet${i + 1}.xml", """<?xml version="1.0"?>$prologue<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rows</sheetData></worksheet>""")
            }
        }
        return out.toByteArray()
    }
}
