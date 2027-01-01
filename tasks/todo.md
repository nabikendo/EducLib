# EducLib: estado e pendências

## Estado em 2026-12-26

- Android **17.8.0** (`versionCode` 44): hora do lembrete de devolução escolhida num relógio e chave de ligar com ✓. O computador **1.13.0** sai junto, na mesma release.
- O bloqueio da keystore registrado em novembro (versão 16.5.0) foi resolvido: as releases de `v16.5.0` em diante saíram pelo workflow com a mesma assinatura.
- Banco Room na versão 15.
- As versões do computador a partir da 1.2 são anexadas às releases do APK pelo disparo manual do workflow *Release Desktop*; só a 1.1.0 tem tag `desktop-v*` própria.

## Feito no PR de correções da análise do repositório

- [x] CI e release do APK rodam todos os testes de unidade (`testDebugUnitTest` sem lista fixa).
- [x] Gradle Wrapper 9.9.4 na raiz, usado por todos os workflows (o computador usa `../gradlew`).
- [x] `LibraryApp.kt` dividido em um arquivo por tela, sem mudança de comportamento.
- [x] Nome do projeto Gradle trocado de "My Application" para "EducLib"; capacidade do Gemini removida do `metadata.json`.

## Correções da análise de dezembro (17.4.1 e computador 1.9.0)

- [x] Prazo: vale o dia inteiro, e há uma conta só de dias de atraso (`daysPastDue`), usada por telas, bloqueio, avisos, CSV, PDFs, lembrete e widget. O `dueDate` gravado não mudou, então não há migração.
- [x] Android: `library_backup_auto.json`, gravado em texto a cada alteração, deixou de existir; `SharedFiles.cleanUp` apaga o antigo.
- [x] Limites da cópia num lugar só (`BackupFormat`): 30 MB de dados, 20 mil fotos, 2 GB. A exportação avisa antes de gravar algo que não abriria. O computador lê e grava a cópia em fluxo, sem carregar as fotos na memória.
- [x] Computador: número de livro excluído não é reaproveitado; conferir e gravar são um passo só (`@Synchronized`), também com a sincronização rodando.
- [x] Computador: arquivo de dados danificado abre uma tela que volta à versão anterior (`DataRecovery`) e guarda o danificado.
- [x] O *Release Android APK* espera os testes do emulador antes de publicar.
- [ ] Proteger a `main` (exigir PR e testes verdes): ajuste do dono do repositório.

## Novidades ao atualizar

- [x] `novidades/NOVIDADES.md` é a fonte única das novidades de cada versão: entra no APK (assets) e no programa do computador (resources) e vira o texto da release no workflow do APK.
- [x] O app mostra as novidades uma vez na primeira abertura depois de atualizar (Android e computador) e de novo em Ajustes.
- [x] Os testes falham se `versionName` (Android) ou `version` (computador) não tiver o seu trecho no arquivo.

## Esquema do banco e testes de migração

- [x] `exportSchema` ligado: o esquema de cada versão fica em `app/schemas`, e o CI falha se ele mudar sem o arquivo no commit.
- [x] `DatabaseMigrationTest` abre um banco de cada versão antiga (4 a 14, e depois as exportadas) com dados e confere que nada se perde.
- Para mudar o banco: subir a `version`, pôr a migração em `AppDatabase.MIGRATIONS`, fazer commit do novo `app/schemas/.../<versão>.json` e acrescentar o valor das colunas novas em `DatabaseMigrationTest.newColumnValues`.

## Reservas com fila

- [x] Fatias 1 a 4 do `tasks/reservas-fila-plano.md` (PRs #31 a #36): status `WAITING`/`APPROVED`/`REJECTED`, regras em `shared`, aprovar e rejeitar no Android.
- [x] Ordem de atendimento (`bookQueue`): aprovadas primeiro, depois as que esperam, por ordem de chegada; rejeitadas ficam fora. Promover respeita a fila: o exemplar vai para quem está na frente, e aprovar passa a reserva à frente.
- [x] O balcão não empresta exemplar guardado para a fila: quem não reservou leva só o que sobra; quem está na frente leva pelo balcão e sai da fila.
- [x] O mesmo leitor não entra duas vezes na fila do mesmo livro, nem reserva o livro que já está com ele (`reservationRefusal`).
- [x] Android: promover é uma transação só (empréstimo e saída da fila juntos); posição na fila nos cartões e no detalhe do livro.
- [x] Computador (fatia 5): Reservar no Acervo quando o livro está esgotado; Empréstimos > Reservas com aprovar, rejeitar, emprestar e cancelar (com desfazer).
- Sem mudança no banco: o campo `status` já existe desde a versão 12.

## Renovação com regra

- [x] `renewalRefusal` (`shared/.../LoanRules.kt`), a mesma no Android e no computador: livro atrasado não renova, porque a data nova apagava até 7 dias de atraso e o bloqueio da devolução; livro com leitor na fila sem exemplar livre também não. A reserva do próprio leitor não conta.
- [x] Nas duas telas, o motivo aparece no lugar do botão Renovar. A regra é conferida de novo na hora de gravar.
- [x] Android: a tela de Empréstimos usa o acervo inteiro. Ela usava a lista filtrada pela busca do Acervo, e uma reserva com exemplar na estante aparecia como "Aguardando devolução".
- Continua sem limite de quantas vezes renovar, e quem está bloqueado ainda renova outro livro que esteja em dia. Mudar isso é decisão da escola.

## Dados dos leitores cifrados no aparelho

- [x] Android: banco Room cifrado com o SQLCipher (`net.zetetic:sqlcipher-android`). A chave são 32 bytes aleatórios guardados em `noBackupFilesDir/banco.chave`, cifrados por uma chave AES-GCM do Android Keystore (`DatabaseKey`).
- [x] Android: o banco em texto das versões até a 17.1 é cifrado na primeira abertura (`PlaintextMigration`): cópia cifrada, conferência de versão, esquema e conteúdo de cada tabela, troca de arquivos, e o original só é apagado depois que o banco cifrado abre. Se algo falhar, o app segue com o banco em texto e tenta de novo na próxima abertura.
- [x] Teste com o SQLCipher de verdade em `app/src/androidTest` (`EncryptedDatabaseTest`), rodado num emulador pelo job `device-tests` do CI.
- [x] Computador: `biblioteca.json`, `.bak` e as cópias diárias cifrados com AES-256-GCM (`LocalCrypto`). Chave protegida pelo DPAPI no Windows e num arquivo só do dono em `~/.config/educlib` no Linux (`LocalKeyStore`). Os arquivos em texto são cifrados na primeira abertura, conferidos byte a byte.
- [x] Fotos dos leitores cifradas com o mesmo formato (`LocalCrypto`). Computador: pasta `leitores/`, com a chave dos dados (`PhotoFolder`). Android: `PhotoVault`, com chave própria em `noBackupFilesDir/fotos.chave` (`PhotoKey`), porque a do banco pode ser trocada quando ele ainda está em texto. As fotos antigas são cifradas na primeira abertura, uma a uma e conferidas. Na cópia e na sincronização elas vão legíveis, protegidas pela senha da cópia ou pela conexão. As capas de livros continuam abertas.
- [ ] Conferir num celular de verdade, com muitas fotos, quanto demora a primeira abertura depois de atualizar.

## Sincronização pelo Wi-Fi

- [x] Núcleo em `shared/.../sync`: identidade P-256 por aparelho, aperto de mão com compromisso e código de seis dígitos, chave da conversa por três ECDH e HKDF, mensagens em AES-256-GCM, junção com `BackupMerge`. Testes em `SyncSessionTest` (pareamento, recusa sem pareamento, impostor com só a chave pública, nada em texto na rede, socket de verdade).
- [x] Computador: janela em Ajustes que escuta enquanto aberta e responde à procura por UDP; estado em `sincronizacao.dat`, cifrado com a chave do computador.
- [x] Android: página em Ajustes; estado no banco cifrado (`configs`, chave `sync_state`); permissão `ACCESS_LOCAL_NETWORK` pedida no Android 17+.
- [ ] Testar num aparelho e num computador de verdade, no Wi-Fi da escola.
- [x] Exclusões viajam. Cada par de aparelhos guarda a "base" (`SyncBase`: `uid` e data de cada registro no fim da última sincronização); o que está na base e sumiu foi apagado. Regras de quando o registro fica mesmo assim em `SyncDeletions`. Sem migração do banco: no Android a base fica em `configs` (chaves `sync_base:<aparelho>:<parte>`), no computador dentro do próprio `biblioteca.json` (campo `sincronizacao`), sempre na mesma gravação dos dados. Trocar tudo por uma cópia apaga as bases.
- [x] Fotos viajam (`SyncPhotos`), comparadas pelo hash e pela última sincronização. No computador, tirar uma capa passa por `LibraryStore.setCover`, que registra que foi uma pessoa que tirou.
- [x] Compatível com a 17.3.0: o que é novo vai no campo `sync` do JSON, que ela ignora. `Session1730` nos testes é a sessão dela, congelada.
- [ ] Um celular que continua na 17.3.0 ainda traz de volta o que foi apagado nos outros aparelhos; só para quando ele atualiza.
- [x] O inventário também viaja, quando os dois aparelhos têm uma versão que o conhece (`InventoryMerge`, `SyncExtras.inventory`).

## Cadastro pelo código de barras

- [x] Android: "Ler código de barras" no cadastro do livro. A câmera lê o ISBN e as bases abertas (BrasilAPI, Open Library, Apple Books, Google Books, sem chave) preenchem título, autor, ano, páginas, gênero e capa. Sem internet ou sem resultado, o ISBN fica no campo e o resto é à mão. Avisa quando o ISBN já está no acervo.
- [x] Computador: no campo ISBN do cadastro, o leitor de código de barras USB (que digita o código e tecla Enter) preenche o livro do mesmo jeito. Em "Buscar livro", Enter busca na hora e, se o ISBN for achado, escolhe o livro sozinho.
- [x] Regras em `shared/.../network/IsbnLookup.kt` (`isbnFrom` aceita ISBN-10, hífens, prefixo "ISBN" e o add-on de preço que alguns leitores USB digitam junto), com testes em `IsbnLookupTest`. O balcão e o inventário (`readCode`) também aceitam o add-on.
- [x] Câmera num componente só (`app/.../ui/CodeScanner.kt`, `rememberCodeScanner` + `ScanTarget`), usado no cadastro, na busca do acervo, no balcão, no inventário e na busca de livro. Carteirinha com QR e inventário pela câmera usam o mesmo.
- [x] Câmera em pílula (`app/.../camera`), no lugar da tela pronta da biblioteca: vidro, resposta no alto com capa e botão Emprestar, vários livros sem fechar, lanterna, zoom, código digitado e código de uma foto.
- [ ] Testar num aparelho com livros de verdade (código de barras gasto, luz fraca) e com um leitor USB no computador.
- [ ] Computador sem webcam: a câmera do computador não é usada; só o leitor USB ou a digitação.

## Relatórios em PDF

- [x] Escritor de PDF próprio em `shared/.../pdf` (Kotlin puro, fontes padrão Helvetica, sem biblioteca nova nem regra de R8) e `ReportDocument` com tabelas que quebram página, cabeçalho repetido e "Página X de Y". Feito para ser reaproveitado (histórico de leitura do aluno).
- [x] Relatórios > "Relatório do bimestre (PDF)": bimestre, ano e turma (todas, em resumo, ou uma, com a lista de leitores). Datas dos bimestres editáveis e guardadas no aparelho (Android: tabela `configs`, chave `bimestres`, sem migração; computador: `preferencias.properties`).
- [x] O PDF só é criado quando a pessoa pede. Android: seletor de compartilhamento (cópia no cache, apagada por `SharedFiles.cleanUp`). Computador: janela Salvar.
- [ ] Conferir o PDF aberto num celular e no Windows com dados reais.

## Inventário anual

- [x] Já existia: leitura contínua pela câmera, leitor USB, lista do que falta sem contar os emprestados, livros fora do lugar e planilha.
- [x] Conta exemplares (`shared/.../tools/Inventory.kt`): o leitor USB soma um a cada leitura; a câmera nunca soma sozinha e pergunta quantos há quando o título tem mais de um.
- [x] Fica guardado para continuar outro dia (Android: tabela `configs`, chave `inventario`, sem migração; computador: `inventario.dat`, cifrado; até a 1.9.0 ficava em `preferencias.properties` e é trazido de lá). Usa o `uid` dos livros, então aguenta restaurar uma cópia. O esperado de cada título é o da hora da contagem, e concluir congela o resultado.
- [x] No acervo inteiro, dá para dizer em que estante se está. Livro que consta emprestado e está na estante aparece numa lista própria.
- [x] Resultado em PDF (`inventoryPdf`), sem nome de aluno.
- [ ] Testar num aparelho com livros de verdade e com um leitor USB no computador.
- [x] Vai na cópia de segurança (campo opcional `inventory`) e na sincronização. Duas pessoas podem conferir estantes diferentes e juntar no fim. Dois inventários diferentes em andamento não se misturam: cada aparelho fica com o seu, e a tela avisa.
- [ ] Testar com dois aparelhos de verdade contando ao mesmo tempo.

## Carteirinha com QR no balcão

- [x] Já existia: carteirinha com QR (matrícula do aluno; nome do professor), imagem para enviar, folhas A4 e câmera no balcão, que lia um código por vez.
- [x] Android: a câmera lê a carteirinha e os livros em sequência (`LendState.scanNext`, `ReturnState.scanNext`) e volta à janela quando algo precisa da pessoa (código desconhecido, leitor bloqueado, livro sem exemplar, limite). O bloqueio aparece assim que a carteirinha é lida, antes de escolher livro.
- [x] Devolução pela carteirinha: com um livro só, ele já vem marcado; livro lido antes da carteirinha entra quando ela é lida; quem não tem livro recebe aviso.
- [x] Leitor USB: `TokenField.onCode` trata o Enter como código antes de procurar na lista. ISBN com hífen, nome sem acento e devolução por ISBN funcionam em qualquer campo, e uma matrícula desconhecida não escolhe mais o aluno parecido.
- [x] Impressão por turma (Android e computador), PDF para enviar no Android e aviso de código repetido.
- [ ] Testar com carteirinhas impressas (câmera e leitor USB 2D) num aparelho e num computador de verdade.

## Pendências (precisam de decisão ou de teste em aparelho)

- [x] R8 ligado no release (`isMinifyEnabled`), com o `mapping.txt` guardado em cada publicação.
- [x] Assinatura das atualizações do computador: a lista `SHA256SUMS.txt` vai assinada com Ed25519 e o atualizador confere. O par de chaves foi criado, e o *Release Desktop* confirmou que o secret `DESKTOP_UPDATE_SIGNING_KEY` combina com a chave pública do app.
- [ ] Assinatura Authenticode dos instaladores do Windows: exige certificado pago, decisão do dono do repositório.
- [ ] Atualizar dependências aos poucos, testando cada atualização no CI e num aparelho.
- [ ] Trocar o pacote `com.example` por um nome próprio (o `applicationId` não muda). Toca todos os arquivos; fazer num PR só para isso.
- [ ] Apagar as branches remotas já integradas e a tag duplicada `V16.6.0` (decisão do dono do repositório).
- [ ] Mover os textos fixos para `strings.xml` se o app for traduzido.

## Histórico de leitura do aluno

- [x] Página com tudo o que o leitor já leu, por ano, com o total de livros, autores e páginas (`tools/ReadingHistory.kt` e `ReadingHistoryView.kt`, os mesmos no Android e no computador). Android: ficha do leitor > Histórico de leitura. Computador: Leitores > ícone Histórico de leitura.
- [x] PDF para o boletim ou o portfólio, de tudo ou de um ano, sem atrasos nem bloqueios. Só é criado quando a pessoa pede, pelos mesmos caminhos do relatório do bimestre.
- [x] Bimestre com 29/02: em ano que não é bissexto, termina em 28/02 ou começa em 01/03 (revisão do PR #86).
- [x] Virada de ano: um PDF só com o histórico de todos os que saem, uma folha nova por aluno. A virada só libera com o arquivo gravado ou com "Virar sem guardar o histórico". 13.01 vira 23.01, e a 33 se forma.
- Aluno que repete o ano: a virada é por turma. Antes, ponha-o numa turma própria (por exemplo, "Repete 33.01") e, na virada, escolha para onde ela vai.
- [ ] Conferir a página e o PDF num celular e no Windows com dados reais.

## Modo balcão

- [x] Tela única em `shared/.../desk/DeskMode.kt` com os mesmos formulários e regras das janelas Emprestar e Devolver (`LendForm`, `ReturnForm`), sem cadastro, acervo, relatórios nem ajustes. A mesa é limpa a cada pessoa e o cursor volta ao primeiro campo, para o leitor USB.
- [x] Android: abre em Ajustes > Modo balcão (e na aba Empréstimos do tablet). Tela cheia, sem apagar, câmera em sequência, e saída com a digital, o rosto ou o PIN do aparelho (`AppLock.confirm`). O que já foi lido sobrevive a virar a tela.
- [x] Computador: abre em Empréstimos ou em Ajustes. Janela em tela cheia, leitor USB em qualquer campo e saída com senha de números, guardada só como hash PBKDF2; depois de cinco erros, cada tentativa espera mais.
- [x] O modo fica gravado: fechar e abrir o app continua no balcão.
- [ ] Testar num tablet e num computador de verdade: tela cheia, câmera, leitor USB e a verificação do Android na saída.
- O modo prende o app, não o aparelho: a tela inicial e os outros programas continuam acessíveis. No Android, "Fixar app" (nos ajustes do sistema) fecha essa porta.

## Painel do professor

- [x] Regras e PDF em `shared/.../tools/TeacherPanel.kt`, tela em `TeacherPanelView.kt`, os mesmos no Android e no computador. Android: Leitores > ficha do professor > Painel do professor. Computador: Leitores > ícone Painel do professor.
- [x] Mostra só o pedido: aluno, livro, prazo e dias de atraso, das turmas do professor. Sem matrícula, telefone, bloqueio nem livros devolvidos. Sem mudança no banco.
- [x] O campo Turmas do professor é texto livre: aceita "8º A, 8º B", "8º A, B e C", "13.01/13.02", "8º ano", "6º ao 9º ano" e "Todas". O que não bate com a turma de nenhum aluno é dito na tela.
- A virada de ano muda a turma dos alunos, não a dos professores: depois dela, acerte o campo Turmas de cada professor.
- O professor não entra sozinho no app: quem está na biblioteca abre o painel ou envia o PDF. Um acesso próprio do professor precisaria de senha por professor e de decidir em que aparelho ele abre.
- [ ] Conferir a tela e o PDF num celular e no Windows com dados reais.

## Aviso de reserva pelo WhatsApp

- [x] Já existia: fila de reservas, e no Android um item "Avisar no WhatsApp" no menu da reserva, com texto fixo e só para quem tinha telefone. No computador não havia nada.
- [x] Regras e textos em `shared/.../notice/ReservationNotice.kt`: quem ganhou exemplar na devolução, na ordem da fila, e a mensagem para o aluno ou para o responsável. A janela é a mesma do aviso de atraso.
- [x] Android e computador: depois de qualquer devolução, a mensagem do próximo da fila abre pronta; com mais de um leitor, abre a lista. Desfazer a devolução tira o aviso.
- [x] Leitor bloqueado não é chamado: aparece o motivo. Cancelar a reserva dele passa a vez.
- [x] Modo balcão: o aviso diz só para separar o livro, sem nome nem telefone. A mensagem espera a saída do balcão.
- [ ] Testar com o WhatsApp de verdade num celular e no computador.
- O app não guarda quem já foi avisado: isso pediria uma coluna nova no banco.

## Calendário, metas, baixas e consulta pelo celular

- [x] Dias sem aula (`shared/.../data/SchoolCalendar.kt`): o prazo e a renovação passam para o próximo dia de aula. Fim de semana, feriado nacional, Carnaval e Corpus Christi são calculados; férias, recessos e feriados daqui são cadastrados. Vem desligado. Ligar não muda os prazos já combinados: um botão oferece passar os que caem em dia sem aula.
- [x] Baixas (`tools/SchoolRecords.kt`): perdido, danificado, doado ou outro motivo, pela estante ou pelo empréstimo. Pelo empréstimo, encerra como uma devolução, com o mesmo bloqueio por atraso. "Voltou" desfaz.
- [x] Metas por turma no ano (Relatórios) e a barra no painel do professor. Conta livro devolvido, por aluno, uma vez só quando a devolução foi parcial.
- [x] Sugestões na página do histórico: mesmo autor, colegas da turma (só o número, sem nomes), gênero e o que mais sai. Não vão no PDF.
- [x] Consulta do acervo pelo Wi-Fi (`catalog/`): página sem script e só de leitura, servida pelo próprio app. `PublicBook` não tem campo para leitor. Só atende endereços da rede local.
- [x] Calendário, metas e baixas vão na cópia de segurança e na sincronização. Um aparelho com versão antiga ignora esses dados e não apaga os do outro.
- [x] Busca: palavra de uma ou duas letras do título deixou de casar com quase tudo ("matemática" achava "A Hora da Estrela").
- [x] Novidades escritas e versão 17.6.0 / 1.11.0.
- [ ] Testar a consulta no Wi-Fi da escola, com o celular e com o computador, e a permissão do Android 17.
- Dois aparelhos que dão baixa no mesmo título antes de sincronizar guardam as duas baixas, mas a quantidade fica a da última edição. Confira o total do livro depois.

## Peças do Material 3 Expressive

- [x] `shared/.../ui/theme/ExpressivePieces.kt`: grupo de botões, botão dividido, andamento em onda e barra flutuante, iguais no Android e no computador. A biblioteca do computador (Material 3 1.8.2) ainda não traz essas peças; quando trouxer, dá para trocar pelas oficiais.
- [x] Só no estilo Material 3 Expressive. No Liquid Glass, os controles são os de antes.
- [x] Relatórios e inventário: PDF no botão e planilha na seta. Mapa 3D: vista e zoom juntos na barra flutuante. Tema, relatórios e bimestre: grupo de botões.
- [ ] Conferir num celular e no computador de verdade.
