package com.example.summary

/** Um trecho tirado da descrição de uma editora. Quanto maior a nota, mais ele conta o livro. */
internal data class PickedSummary(val text: String, val score: Double)

/**
 * Tira da descrição de uma editora um trecho curto que conte o livro. Essas descrições misturam a história com prêmios, edição e
 * propaganda; aqui o trecho começa na primeira frase que já conta alguma coisa e para antes da primeira que vende.
 */
internal object SummaryPicker {
    /** Abaixo disto o trecho costuma ser sobre a edição ou começar no meio: melhor nenhum. */
    const val GOOD = 2.2
    private const val SHORTEST = 80
    private const val ENOUGH = 170
    private const val LONGEST = 340
    /** O resumo fica no começo; depois vêm o autor e as outras obras dele. */
    private const val FIRST_SENTENCES = 14

    private fun anyOf(words: String) = Regex("\\b(${words.trimIndent().replace("\n", "|")})\\b")

    private val TELLS = anyOf(
        """
        contam?|historias? d[eoa]s?|narram?|acompanha\w*|protagoni\w+|descobrem?|decidem?|precisam?|vivem?|lutam?|tentam?|partem?|ve se|se veem?|apaixon\w+
        fog\w+|encontram?|se passa|passa se|ambientad[oa]|cenario|enfrentam?|sonham?|muda se|cresce\w*|relatam?|retratam?|mostram?|explicam?|ensinam?|reunem?
        analisam?|discutem?|apresentam?|abordam?|tratam? d\w+|critica|propoe|defende|investigam?|aventuras?|segredos?|misterios?|voltam?|recebem?|conhecem?
        torna se|se torna|perde\w*|salvar|sobreviver|transform\w+|aprend\w+|nasce|comeca|surge|chega\w*|sobre
        """
    )
    private val WHO = anyOf(
        """
        menin[oa]s?|garot[oa]s?|jove(m|ns)|home(m|ns)|mulher(es)?|familia|irmaos?|irmas?|pai|mae|filh[oa]s?|amig[oa]s?|professora?|medico|vila|aldeia|cidade
        sertao|casa|guerra|escola|reino|animais|bichos?|heroi|narradora?|criancas?|rei|princesas?|principe|soldados?|detetive|velho|avo|ilha|planeta|fazenda
        policial|aniversario|contos|poemas|cronicas|ensaios?|licoes
        """
    )
    private val EDITION = anyOf(
        """
        edic(ao|oes)|colecao|brindes?|capa|box|volume unico|marcador|(pos|pre)facio|(introducao|apresentacao) de|traducao|traduzid[oa]s?|tradutora?|copias
        exemplares|vendid[oa]s?|vendeu|best ?sellers?|premios? (jabuti|nobel|apca|pulitzer|literari\w+)|premiad[oa]s?|vencedora?|finalista|ilustrac(ao|oes)
        ilustradora?|ilustrad[oa]s?|texto integral|audiolivro|e ?book|kindle|vestibular(es)?|enem|fuvest|unicamp|publica\w+|publicou|isbn|paginas
        ultimo volume|comentad[oa]|editora|lancad[oa]s?|lancamento|lancou|adaptac\w+|adaptad[oa]s?|cineastas?|netflix|hq|imperdivel|indispensavel
        impossivel de largar|aclamad[oa]|consagr\w+|milhoes|criticos?|folha de s|dominio publico|paradidatic[oa]|bncc|pnld|cronologia|modernis\w+|naturalismo
        romantismo|bilingue|suplemento|tiktok|annotatie|neologismos?|entrevista|obras? primas?|obras? fundador\w+|maiores exitos|livro necessario|obrigatoria
        fenomeno|fas e leitores|clique|compre|escritora?|romancista|historiadora?|sociologo|desde entao|ja foi|o (texto|livro|volume) (e|inclui|traz|contem)
        este e o livro|genero|chegou aos nossos dias
        """
    )
    private val PRAISE = anyOf(
        """
        classicos?|literatura|literari[oa]s?|leitora?(es)?|leitura|linguagem|estilo|prosa|obras?|autora?|carreira|renomad[oa]|conhecid[oa]|sucesso|maiores
        melhores|importantes|brilhante|inesquecivel|emocionante|surpreendente|fascinante|delicios[oa]|comovente|digital|impress[oa]|estudantes|mundial(mente)?
        contemporane[oa]|filmes?|cinema|serie|trilogia|saga|narrativa|digno|genial|magistral|poderos[oa]|livro|romance|historia
        """
    )
    private val THIS_BOOK = anyOf("neste (livro|romance|volume)|nesta obra|(e|conta|narra) a historia d\\w+")
    private val TO_THE_READER = anyOf("voces?|eu|meu|minha|nosso livro")
    private val LIFE = anyOf("nasceu|nascid[oa]|morreu em|formou se|professora? d[ao]|e autora? d\\w")
    private val YEARS = Regex("\\((1[5-9]|20)\\d\\d\\)|\\b1[5-9]\\d\\d ?[-–] ?(1[5-9]|20)\\d\\d\\b")
    /** Um começo que depende da frase de antes. */
    private val LEANS_BACK = Regex(
        "^(mas|porem|entretanto|no entanto|contudo|todavia|ja|entao|depois|alem|por isso|com isso|porque|enquanto isso|e|ou|so que|agora|hoje|mais tarde|em seguida|nada|segundo|pois" +
            "|na verdade|afinal|assim|tambem|(n|d|entre )?(ele|ela|eles|elas|esse|essa|esses|essas|isso|aquele|aquela)|tudo isso|ali|la|seus?|suas?|outr[oa]s?|mesmo|a partir|no fim(al)?" +
            "|ao final|para quem|aqui|tem|cresce|decide|descobre|resolve|volta|um convite)\\b"
    )
    /** "D.", "Dr.", "J.": o ponto não acaba a frase. */
    private val ABBREVIATION = Regex("(^|[\\s(.“\"])(\\p{Lu}|Dra?|Sra?|Profa?|St|Jr|Mrs?|Ms|[Vv]ol|séc|nº)$")
    private val SENTENCE_END = Regex("(\\.{3}|[.!?…])[\"”»)’']*(?=\\s*[\"“«(‘'—–-]?\\s*\\p{Lu}|\\s*$)")
    private val NAME = Regex("(?<=[\\p{Ll},;:)] )\\p{Lu}\\p{Ll}{2,}")
    private val ENTITIES = mapOf("&quot;" to "\"", "&#39;" to "'", "&lt;" to "<", "&gt;" to ">", "&nbsp;" to " ", "&amp;" to "&")

    private val PORTUGUESE = "de que uma nao o a os as em com para por seu sua seus suas do da dos das no na e mais como ao foi um".split(' ').toSet()
    private val SPANISH = "el la los las una y con en del su sus por para es lo al".split(' ').toSet()
    private val ENGLISH = "the of and to in is her his with for that from an by are who when this".split(' ').toSet()

    /** O Google às vezes marca como português a descrição em espanhol ou inglês. */
    private fun inPortuguese(all: List<String>): Boolean {
        val ours = all.count { it in PORTUGUESE }
        return ours > all.size * 0.14 && ours > all.count { it in SPANISH } && ours > all.count { it in ENGLISH }
    }

    fun pick(description: String, title: String, author: String): PickedSummary? {
        val text = clean(description)
        if (!inPortuguese(words(text))) return null
        val writer = words(author)
        val known = (words(title) + writer).toSet()
        val all = sentences(text).take(FIRST_SENTENCES).map { Sentence(it, known, writer.lastOrNull()) }
        for ((i, first) in all.withIndex()) {
            if (!first.opens || first.sells || first.signal < 2) continue
            var piece = first.text
            var score = first.signal
            var next = i + 1
            while (next < all.size && piece.length < ENOUGH && all[next].whole && !all[next].sells && piece.length + 1 + all[next].text.length <= LONGEST) {
                piece += " " + all[next].text
                score += all[next].signal / 2
                next++
            }
            if (piece.length in SHORTEST..LONGEST && closed(piece)) return PickedSummary(piece, score - i * 0.5 + if (piece.length >= 130) 1 else 0)
        }
        return null
    }

    private class Sentence(val text: String, known: Set<String>, writer: String?) {
        private val key = words(text).joinToString(" ")
        private val praise = PRAISE.findAll(key).count()
        val sells = '?' in text || '•' in text || text.first() in "*-" || ('!' in text && text.length < 70) || shouting() || praise >= 3 ||
            EDITION.containsMatchIn(key) || TO_THE_READER.containsMatchIn(key) || YEARS.containsMatchIn(text) || (writer != null && LIFE.containsMatchIn(key) && writer in key.split(' '))
        /** O título de uma parte não tem ponto final. */
        val whole = END.containsMatchIn(text)
        val opens = whole && text.length >= 28 && text.first().isUpperCase() && !LEANS_BACK.containsMatchIn(key)
        /** O quanto a frase conta: o que acontece, com quem, nomes de personagens. */
        val signal = 1.5 * distinct(TELLS, 2) + distinct(WHO, 3) + NAME.findAll(text).count { words(it.value).singleOrNull() !in known }.coerceAtMost(2) -
            0.8 * praise + if (THIS_BOOK.containsMatchIn(key)) 2 else 0

        private fun distinct(what: Regex, most: Int) = what.findAll(key).map { it.value }.distinct().count().coerceAtMost(most)
        private fun shouting() = text.count { it.isUpperCase() } * 2 > text.count { it.isLetter() }
    }

    private val LATE_QUOTE = Regex("^[^\"]*[^\\s\"(]\"")
    private val END = Regex("[.!…][\"”»)’']*$")

    /** Sem aspas soltas e com a última frase inteira: o catálogo às vezes corta a descrição no meio. */
    private fun closed(piece: String) = END.containsMatchIn(piece) &&
        piece.count { it == '"' } % 2 == 0 && !LATE_QUOTE.containsMatchIn(piece) && piece.count { it == '“' } == piece.count { it == '”' }

    private fun clean(html: String): String {
        var text = html.replace(Regex("(?i)</(p|div|li|h\\d)>|<br ?/?>"), "\n").replace(Regex("<[^>]+>"), " ")
        ENTITIES.forEach { (code, sign) -> text = text.replace(code, sign) }
        text = text.lines().map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        // A descrição inteira entre aspas.
        return if (text.length > 1 && text.first() in "\"“" && text.last() in "\"”" && text.count { it in "\"“”" } == 2) text.substring(1, text.length - 1).trim() else text
    }

    internal fun sentences(text: String): List<String> = text.lines().flatMap(::split)

    private fun split(text: String): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        for (end in SENTENCE_END.findAll(text)) {
            if (end.value.startsWith(".") && !end.value.startsWith("...") && ABBREVIATION.containsMatchIn(text.substring(start, end.range.first))) continue
            out += text.substring(start, end.range.last + 1).trim()
            start = end.range.last + 1
        }
        out += text.substring(start).trim()
        return out.filter { it.isNotEmpty() }
    }
}
