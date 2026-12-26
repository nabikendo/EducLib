# Preparação do EducLib para uma futura versão iOS

Este guia registra os contratos de produto e de dados que devem ser preservados quando começar o desenvolvimento para iPhone e iPad. O EducLib disponível neste repositório é um aplicativo Android nativo em Kotlin/Jetpack Compose; ainda não existe uma versão iOS nem uma camada Kotlin Multiplatform compartilhada.

## Princípios de produto

- **Sem conta obrigatória:** o acervo e a circulação funcionam localmente, sem login, Firebase ou sincronização em nuvem.
- **Backup explícito:** a cópia automática do Android está desativada; exportar ou importar o JSON é uma ação consciente da pessoa usuária.
- **Dados sob controle da biblioteca:** livros, leitores, empréstimos, reservas e estantes pertencem à escola que usa o aparelho. Toda exportação ou compartilhamento deve ser iniciado explicitamente pela pessoa usuária.
- **Privacidade por padrão:** não enviar nomes, turmas, telefones ou histórico de empréstimos a serviços remotos. Notificações e widgets exibem contagens, não nomes de leitores.
- **Acessibilidade equivalente:** respeitar Dynamic Type, VoiceOver, contraste, áreas de toque confortáveis, foco de teclado e a preferência por movimento reduzido.
- **Regras de circulação testáveis:** prazos, quantidades, devoluções parciais, atrasos e bloqueios não devem depender da interface.
- **Português brasileiro:** manter linguagem simples e consistente; a localização não deve ser codificada dentro das regras de domínio.

## Contrato portátil de backup

O backup é um JSON UTF-8 com `formatVersion: 2` e `createdAt` em milissegundos desde o Unix epoch. As coleções de v2 são `books`, `loans`, `borrowers`, `reservations`, `shelves`, `shelfPositions` e `weeklySuggestions`. Um campo opcional ou uma lista vazia não é a mesma coisa que uma seção obrigatória ausente: v2 exige todas as coleções acima.

A versão 1 não declara `formatVersion` (ou a declara como 1) e contém somente `books` e `loans`. A restauração v1 substitui livros e empréstimos, mas preserva leitores, reservas, estantes, sugestões e configurações já presentes no aparelho. A restauração v2 substitui os dados portáteis das sete coleções em uma única transação. Configurações locais, credenciais e preferências de lembrete não fazem parte do backup e não devem ser apagadas por uma restauração.

Antes de gravar, a implementação deve validar a versão, IDs repetidos, quantidades e referências entre coleções. Exceção: `books.posicaoEstanteId` não é chave estrangeira e versões até 16.5 deixavam vínculos órfãos ao apagar uma estante; um vínculo para posição inexistente deve ser descartado (gravado como nulo) na restauração, não recusar o arquivo. Campos opcionais acrescentados à v2 são ignorados por leitores antigos e recebem valores padrão quando ausentes. Um arquivo inválido ou de versão futura deve ser recusado sem alterar os dados atuais. A prévia deve apresentar o conteúdo que será substituído e pedir confirmação explícita.

### Identidade e junção de cópias

Todos os registros das sete coleções têm dois campos opcionais, acrescentados à v2 na 17.1.0: `uid` (texto, identificador que viaja entre aparelhos) e `updatedAt` (epoch em milissegundos da última edição; 0 = não editado desde que o campo existe). Na ausência deles, use `""` e `0`, e gere um `uid` ao gravar. Emprestar ou devolver não altera o `updatedAt` do livro.

Regras da junção (implementação de referência: `BackupMerge` em `shared/`):

- Reconhecer pelo `uid`; sem correspondência, por ISBN ou título e autor (livros), nome, tipo, matrícula e turma (leitores; nomes iguais com matrícula diferente são pessoas diferentes; sem matrícula e em turmas diferentes, só um empréstimo em comum prova que é a mesma), nome (estantes), estante e texto (posições), livro, leitor e data (empréstimos e reservas). Os `id` são locais e precisam ser traduzidos, inclusive o `borrowerId` de empréstimos e reservas.
- Vale o maior `updatedAt`. Sem como decidir, é conflito e a pessoa escolhe.
- Uma devolução registrada nunca é desfeita. `availableQuantity` é recalculada a partir dos empréstimos ativos.
- Nada é apagado. Exclusões não fazem parte do formato: um registro excluído em um só aparelho volta.

### Inventário

O campo opcional `inventory` (texto), acrescentado à v2 na 17.5.0, leva o inventário em andamento ou o último concluído, no formato de `InventoryState.encode` (`shared/`). Livros e estantes aparecem pelo `uid`. Um texto que não puder ser lido é ignorado, sem recusar o arquivo. Ausente quer dizer "a cópia não diz nada": o inventário que já está no aparelho fica como está, mesmo em *Substituir tudo*. A junção segue `InventoryMerge`.

### Calendário, metas e baixas

O campo opcional `records` (texto), acrescentado à v2 na 17.6.0, leva os dias sem aula, as metas de leitura e as baixas do acervo, no formato de `SchoolRecords.encode` (`shared/`). Ausente quer dizer "a cópia não diz nada": valem as anotações que já estão no aparelho.

No `.edulib.zip`, `media-index.json` pode trazer `partial` (booleano) e `pendingPhotos` (lista de `kind`, `id`, `name`, `reason`) quando fotos inacessíveis ficaram de fora com a confirmação da pessoa.

### Campos do domínio

Os nomes abaixo são os nomes JSON atuais. Não alterar capitalização, tipos ou significado dos campos sem incrementar `formatVersion` e implementar migração compatível.

| Coleção | Campos principais | Semântica |
|---|---|---|
| `books` | `id`, `title`, `author`, `isbn`, `genre`, `year`, `location`, `totalQuantity`, `availableQuantity`, `lastLoanDate`, `totalLoans`, `useFrequency`, `category`, `tipoObra`, `publicoAlvo`, `classificacaoJTA`, `textoJustificativa`, `posicaoEstanteId` | Quantidade disponível deve estar entre zero e a quantidade total. `photoPath` é local e serializado como `null`. |
| `loans` | `id`, `bookId`, `bookTitle`, `bookAuthor`, `borrowerName`, `borrowerClass`, `loanDate`, `dueDate`, `returnDate`, `quantity`, `borrowerId` | `borrowerId` aponta para o leitor e é nulo quando não há certeza de quem é. Datas são epoch em milissegundos; `returnDate: null` representa empréstimo ativo. `dueDate` guarda a hora do empréstimo, mas o prazo vale o dia inteiro no fuso do aparelho: o atraso são os dias do calendário depois dele (`daysPastDue`). O backup mantém o retrato de nome/título registrado no histórico. |
| `borrowers` | `id`, `name`, `type`, `identifier`, `phone`, `classRoom`, `blockedUntil` | `blockedUntil` é nullable e usa epoch em milissegundos. `photoUri` é local e serializado como `null`. |
| `reservations` | `id`, `bookId`, `bookTitle`, `borrowerName`, `borrowerClass`, `requestDate`, `status`, `borrowerId` | `bookId` precisa referenciar um livro incluído no mesmo backup. |
| `shelves` | `id`, `name`; opcionais de layout: `mapX`, `mapZ`, `rotationDeg`, `widthM`, `depthM`, `heightM`, `levelCount`, `columnCount`, `layoutSource` | IDs são usados pelas posições de estante. Os campos de layout (metros/graus, adicionados depois da 16.5.0) alimentam o mapa 3D e podem faltar em backups v2 anteriores: use os padrões `null`, `null`, `0`, `1.0`, `0.35`, `1.8`, `5`, `1`, `""`. `mapX`/`mapZ` nulos significam estante ainda não posicionada. Medidas devem ser positivas (até 50 m), `levelCount` 1–30 e `columnCount` 1–50. |
| `shelfPositions` | `id`, `shelfId`, `accessibilityLevel`, `coordinate` | `shelfId` precisa referenciar uma estante; nível de acessibilidade atual: 1 baixo, 2 médio, 3 alto. `coordinate` é texto livre; o mapa 3D extrai dele "Prateleira N" (nível, 1 = de baixo) e "Coluna/Fileira N" (1 = esquerda, vista de frente). |
| `weeklySuggestions` | `id`, `bookId`, `bookTitle`, `bookAuthor`, `professorName`, `classRoom`, `recommendation`, `createdAt` | Mantém um retrato do livro e do texto da recomendação; o ID pode ficar desatualizado se o livro for removido. Não dependa dele para exibir o registro histórico. |

Caminhos locais de fotos/capas não são transferíveis entre aparelhos e são omitidos. Uma eventual exportação de imagens exige um pacote portátil separado, com consentimento explícito e política de tamanho/privacidade definida. O backup contém dados pessoais da comunidade escolar (por exemplo, nomes e telefones); a tela de compartilhamento deve avisar para guardá-lo e enviá-lo somente em local privado.

## Mapeamento recomendado

| Responsabilidade | Android atual | Opção iOS futura |
|---|---|---|
| Interface | Jetpack Compose | SwiftUI |
| Persistência | Room/SQLite | SwiftData ou SQLite, com migrações explícitas |
| Lembretes | WorkManager + notificações locais, opt-in | UserNotifications, pedindo autorização ao ativar |
| Widget | `AppWidgetProvider`, contagens de hoje e próximos sete dias | WidgetKit, as mesmas contagens agregadas via App Group |
| Importação/exportação | JSON v1/v2 e CSV do acervo | Ler e escrever o mesmo contrato JSON; CSV deve manter cabeçalho UTF-8 documentado |

A primeira versão iOS pode ser nativa. Se surgir uma necessidade real de compartilhar regras, extrair funções puras de domínio (por exemplo, resumo de vencimentos e validação de empréstimos) e criar testes de contrato multiplataforma antes de introduzir Kotlin Multiplatform. Não compartilhe código de interface nem APIs Android com o domínio.

## Regras e verificações de domínio

- Um empréstimo ativo tem `returnDate == null`; um empréstimo devolvido conserva a data real de devolução.
- Atraso não deve ser contado para empréstimos já devolvidos. A classificação deve considerar a data/hora atual e a zona local de forma consistente.
- Quantidade emprestada deve ser positiva e não pode superar os exemplares disponíveis.
- Devoluções parciais mantêm a quantidade ainda emprestada e registram a parte devolvida no histórico.
- Renovar soma 7 dias ao prazo. Não vale para empréstimo atrasado, porque a data nova apagaria o atraso e o bloqueio da devolução, nem enquanto houver leitor na fila sem exemplar livre para ele (`renewalRefusal`, em `shared/`).
- As datas persistidas/transportadas são timestamps epoch em milissegundos; cálculos de “hoje” devem usar calendário e zona local, não divisões fixas por 24 horas.
- Notificações são opcionais, discretas e não incluem nome do leitor ou título do livro na tela bloqueada.

## Critérios de paridade antes do lançamento iOS

1. Importar backups v1 e v2 com prévia, validação e confirmação; arquivos inválidos, duplicados, com referências quebradas ou de versão futura não podem corromper a base.
2. Testar a restauração em transação com dados existentes e confirmar que configurações/credenciais locais não são substituídas.
3. Cobrir busca, filtros, empréstimo, quantidades, renovação, devolução total/parcial, vencimentos e bloqueios com testes de domínio.
4. Validar VoiceOver, Dynamic Type, contraste, áreas de toque, movimento reduzido, teclado e layouts para iPhone/iPad.
5. Implementar notificações e widget como recursos opcionais; solicitar permissões somente quando a pessoa ativar a função.
6. Testar exportação Android → iOS e iOS → Android com um conjunto de dados sintético, sem informações reais de estudantes.
7. Documentar migrações antes de mudar o esquema e manter compatibilidade de leitura com os formatos que já foram publicados.
8. Não prometer sincronização entre plataformas até existir um desenho de sincronização seguro, consentido e separado do modo local.
