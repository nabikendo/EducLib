package com.example.data

import java.text.Normalizer

/*
 * Importação de alunos a partir de uma planilha (SGE, Excel, Planilhas). O formato exato varia de escola
 * para escola, então nada é fixo: o EducLib sugere quais colunas são nome, turma, matrícula e telefone,
 * a pessoa confere, e uma prévia mostra o que entra e o que fica de fora antes de gravar.
 */

enum class StudentField(val label: String) {
    NAME("Nome"), CLASS("Turma"), ENROLLMENT("Matrícula"), PHONE("Telefone")
}

/**
 * Onde estão os dados. [headerRow] é a posição (em [SheetData.rows]) da linha de títulos; as linhas acima
 * dela são ignoradas. null quando a planilha não tem títulos e os dados começam na primeira linha.
 */
data class ColumnMapping(val headerRow: Int?, val columns: Map<StudentField, Int>) {
    fun column(field: StudentField): Int? = columns[field]
    fun with(field: StudentField, column: Int?): ColumnMapping {
        // Uma coluna serve a um campo só: escolher "Turma" na coluna do nome tira o nome de lá.
        val others = columns.filterValues { it != column }.filterKeys { it != field }
        return copy(columns = if (column == null) others else others + (field to column))
    }
}

enum class ImportStatus { NEW, ALREADY_REGISTERED, REPEATED_IN_FILE, MISSING_NAME, MISSING_CLASS }

data class PlannedStudent(
    val line: Int,
    val name: String,
    val classRoom: String,
    val enrollment: String,
    val phone: String,
    val status: ImportStatus,
    /** Com quem bateu, quando [status] é ALREADY_REGISTERED ou REPEATED_IN_FILE. */
    val matchedWith: String? = null
)

data class StudentImportPlan(val rows: List<PlannedStudent>) {
    val newOnes: List<PlannedStudent> get() = rows.filter { it.status == ImportStatus.NEW }
    fun count(status: ImportStatus) = rows.count { it.status == status }

    /** Os cadastros a gravar, todos como "Aluno". Sem matrícula fica em branco, como no cadastro manual do computador. */
    fun toBorrowers(): List<BorrowerEntity> = newOnes.map {
        BorrowerEntity(name = it.name, type = "Aluno", identifier = it.enrollment, phone = it.phone, classRoom = it.classRoom)
    }

    fun summaryLines(): List<String> = buildList {
        val new = count(ImportStatus.NEW)
        add(if (new == 1) "1 aluno novo será cadastrado." else "$new alunos novos serão cadastrados.")
        count(ImportStatus.ALREADY_REGISTERED).takeIf { it > 0 }?.let { add(if (it == 1) "1 já está cadastrado e fica como está." else "$it já estão cadastrados e ficam como estão.") }
        count(ImportStatus.REPEATED_IN_FILE).takeIf { it > 0 }?.let { add(if (it == 1) "1 aparece repetido na planilha e entra uma vez só." else "$it aparecem repetidos na planilha e entram uma vez só.") }
        count(ImportStatus.MISSING_NAME).takeIf { it > 0 }?.let { add(if (it == 1) "1 linha sem nome fica de fora." else "$it linhas sem nome ficam de fora.") }
        count(ImportStatus.MISSING_CLASS).takeIf { it > 0 }?.let { add(if (it == 1) "1 aluno sem turma fica de fora. Escolha a coluna da turma ou informe uma turma para todos." else "$it alunos sem turma ficam de fora. Escolha a coluna da turma ou informe uma turma para todos.") }
    }
}

/** Como o EducLib decide que alguém já está cadastrado. Aparece na prévia. */
const val STUDENT_IMPORT_RULE =
    "Quem já está cadastrado como aluno fica de fora: mesma matrícula ou, quando falta matrícula de um dos lados, mesmo nome na mesma turma. Acentos, maiúsculas e zeros à esquerda da matrícula não contam."

object StudentImport {
    private const val HEADER_SCAN = 15

    /** Encontra a linha de títulos e sugere as colunas. Sem títulos reconhecíveis, sugere só o nome na 1ª coluna. */
    fun guessMapping(sheet: SheetData): ColumnMapping {
        var best: ColumnMapping? = null
        var bestScore = 0
        sheet.rows.take(HEADER_SCAN).forEachIndexed { index, row ->
            val columns = mapHeaders(row.cells)
            val score = columns.size * 10 + (if (StudentField.NAME in columns) 5 else 0)
            if (StudentField.NAME in columns && score > bestScore) {
                best = ColumnMapping(index, columns); bestScore = score
            }
        }
        return best ?: ColumnMapping(null, if (sheet.columnCount > 0) mapOf(StudentField.NAME to 0) else emptyMap())
    }

    /** Sugere a coluna de cada campo a partir dos títulos. */
    fun mapHeaders(headers: List<String>): Map<StudentField, Int> {
        val result = LinkedHashMap<StudentField, Int>()
        val used = HashSet<Int>()
        for (field in StudentField.entries) {
            var bestCol = -1
            var bestScore = 0
            headers.forEachIndexed { col, h ->
                if (col in used) return@forEachIndexed
                val s = headerScore(field, normalize(h))
                if (s > bestScore) { bestScore = s; bestCol = col }
            }
            if (bestCol >= 0) { result[field] = bestCol; used.add(bestCol) }
        }
        return result
    }

    private fun headerScore(field: StudentField, h: String): Int {
        if (h.isEmpty()) return 0
        val words = h.split(' ').toSet()
        return when (field) {
            StudentField.NAME -> when {
                listOf("mae", "pai", "respons", "social", "escola", "professor", "usuario", "turma", "curso", "municipio", "cidade", "disciplina").any { h.contains(it) } -> 0
                h in setOf("nome", "aluno", "aluna", "estudante", "nome do aluno", "nome do a aluno a", "nome do aluno a", "nome da aluna", "nome do estudante", "nome completo", "nome civil", "nome do discente", "discente") -> 3
                "nome" in words || "aluno" in words || "aluna" in words || "estudante" in words -> 1
                else -> 0
            }
            StudentField.CLASS -> when {
                h.contains("professor") || h.contains("data") -> 0
                h in setOf("turma", "classe", "serie", "serie turma", "turma serie", "ano turma", "sala") -> 3
                "turma" in words || "serie" in words || "classe" in words -> 2
                else -> 0
            }
            StudentField.ENROLLMENT -> when {
                h.contains("data") || h.contains("situac") || h.contains("tipo") -> 0
                h.contains("matric") -> 3
                h in setOf("ra", "codigo", "cod", "registro", "codigo do aluno", "cod aluno", "id aluno", "inep", "codigo inep") -> 2
                else -> 0
            }
            StudentField.PHONE -> when {
                h.contains("telefone") || h.contains("celular") || h.contains("whats") -> 3
                "fone" in words || "tel" in words || "contato" in words || h.contains("fone") -> 2
                else -> 0
            }
        }
    }

    /** Monta a prévia. [defaultClass] vale para quem não tem turma na planilha (ou quando não há coluna de turma). */
    fun plan(sheet: SheetData, mapping: ColumnMapping, existing: List<BorrowerEntity>, defaultClass: String = ""): StudentImportPlan {
        val registered = Index<BorrowerEntity>()
        existing.filter { it.type.equals("Aluno", ignoreCase = true) }.forEach { registered.add(it, it.name, it.classRoom, it.identifier) }
        val accepted = Index<PlannedStudent>()
        val fallbackClass = clean(defaultClass)
        val data = mapping.headerRow?.let { sheet.rows.drop(it + 1) } ?: sheet.rows
        val out = ArrayList<PlannedStudent>()
        for (row in data) {
            if (row.isBlank) continue
            val name = clean(row.cell(mapping.column(StudentField.NAME)))
            val classRoom = clean(row.cell(mapping.column(StudentField.CLASS))).ifEmpty { fallbackClass }
            val enrollment = clean(row.cell(mapping.column(StudentField.ENROLLMENT)))
            val phone = clean(row.cell(mapping.column(StudentField.PHONE)))
            val base = PlannedStudent(row.number, name, classRoom, enrollment, phone, ImportStatus.NEW)
            val planned = when {
                name.isEmpty() -> base.copy(status = ImportStatus.MISSING_NAME)
                classRoom.isEmpty() -> base.copy(status = ImportStatus.MISSING_CLASS)
                else -> {
                    val twin = registered.find(name, classRoom, enrollment)
                    val repeated = if (twin == null) accepted.find(name, classRoom, enrollment) else null
                    when {
                        twin != null -> base.copy(status = ImportStatus.ALREADY_REGISTERED, matchedWith = describe(twin.name, twin.classRoom, twin.identifier))
                        repeated != null -> base.copy(status = ImportStatus.REPEATED_IN_FILE, matchedWith = "linha ${repeated.line}")
                        else -> base.also { accepted.add(it, name, classRoom, enrollment) }
                    }
                }
            }
            out.add(planned)
        }
        return StudentImportPlan(out)
    }

    /**
     * Mesma matrícula é a mesma pessoa. Quando um dos lados não tem matrícula, vale o nome na mesma turma.
     * Matrículas diferentes com o mesmo nome e turma são pessoas diferentes (há homônimos na mesma sala).
     * Indexado para a prévia continuar rápida com milhares de linhas.
     */
    private class Index<T> {
        private val byEnrollment = HashMap<String, T>()
        private val byNameAndClass = HashMap<String, MutableList<Pair<T, String?>>>()

        fun add(item: T, name: String, classRoom: String, enrollment: String) {
            val e = enrollmentKey(enrollment)
            if (e != null) byEnrollment.putIfAbsent(e, item)
            byNameAndClass.getOrPut(nameClassKey(name, classRoom)) { ArrayList() }.add(item to e)
        }

        fun find(name: String, classRoom: String, enrollment: String): T? {
            val e = enrollmentKey(enrollment)
            val sameNameAndClass = byNameAndClass[nameClassKey(name, classRoom)].orEmpty()
            return if (e != null) byEnrollment[e] ?: sameNameAndClass.firstOrNull { it.second == null }?.first
            else sameNameAndClass.firstOrNull()?.first
        }

        private fun nameClassKey(name: String, classRoom: String) = normalize(name) + "|" + classKey(classRoom)
    }

    private fun describe(name: String, classRoom: String, enrollment: String): String =
        listOfNotNull(name, classRoom.ifBlank { null }, enrollmentKey(enrollment)?.let { "matrícula ${enrollment.trim()}" }).joinToString(" · ")

    /** null quando não há matrícula de verdade ("Sem Matrícula" é o que o cadastro do celular grava). */
    fun enrollmentKey(raw: String): String? {
        val k = normalize(raw).replace(" ", "")
        if (k.isEmpty() || k == "sematricula" || k == "semmatricula" || k == "naoinformado" || k == "naoinformada") return null
        return if (k.all { it.isDigit() }) k.trimStart('0').ifEmpty { "0" } else k
    }

    private fun classKey(raw: String) = normalize(raw).replace(" ", "")

    /** Minúsculas, sem acentos, só letras e números separados por um espaço. */
    fun normalize(raw: String): String {
        val noAccents = Normalizer.normalize(raw.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        return noAccents.replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
    }

    private fun clean(raw: String) = raw.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()
}
