# EducLib: estado e pendências

## Estado em 2026-12-23

- Android **17.1.1** (`versionCode` 36), com as correções da análise do repositório, e computador **1.6.0** (publicado na release `v17.1.0`).
- O bloqueio da keystore registrado em novembro (versão 16.5.0) foi resolvido: as releases de `v16.5.0` em diante saíram pelo workflow com a mesma assinatura.
- Banco Room na versão 15.
- As versões do computador a partir da 1.2 são anexadas às releases do APK pelo disparo manual do workflow *Release Desktop*; só a 1.1.0 tem tag `desktop-v*` própria.

## Feito no PR de correções da análise do repositório

- [x] CI e release do APK rodam todos os testes de unidade (`testDebugUnitTest` sem lista fixa).
- [x] Gradle Wrapper 9.9.4 na raiz, usado por todos os workflows (o computador usa `../gradlew`).
- [x] `LibraryApp.kt` dividido em um arquivo por tela, sem mudança de comportamento.
- [x] Nome do projeto Gradle trocado de "My Application" para "EducLib"; capacidade do Gemini removida do `metadata.json`.

## Esquema do banco e testes de migração

- [x] `exportSchema` ligado: o esquema de cada versão fica em `app/schemas`, e o CI falha se ele mudar sem o arquivo no commit.
- [x] `DatabaseMigrationTest` abre um banco de cada versão antiga (4 a 14, e depois as exportadas) com dados e confere que nada se perde.
- Para mudar o banco: subir a `version`, pôr a migração em `AppDatabase.MIGRATIONS`, fazer commit do novo `app/schemas/.../<versão>.json` e acrescentar o valor das colunas novas em `DatabaseMigrationTest.newColumnValues`.

## Pendências (precisam de decisão ou de teste em aparelho)

- [ ] Ligar o R8 (`isMinifyEnabled`) no release. Precisa de regras para Moshi (reflexão), Room e ARCore e de teste num aparelho antes de publicar.
- [ ] Cifrar os dados de leitores no aparelho (Room no Android, `biblioteca.json` no computador) ou avisar no app. São dados de menores (LGPD). Exige migração dos dados existentes.
- [ ] Assinar os instaladores do computador e a lista `SHA256SUMS.txt`, para o atualizador conferir a origem e não só a integridade.
- [ ] Atualizar dependências: `biometric` alfa, lifecycle, navigation, activity e Room. Testar cada atualização no CI e num aparelho.
- [ ] Trocar o pacote `com.example` por um nome próprio (o `applicationId` não muda). Toca todos os arquivos; fazer num PR só para isso.
- [ ] Apagar as branches remotas já integradas e a tag duplicada `V16.6.0` (decisão do dono do repositório).
- [ ] Mover os textos fixos para `strings.xml` se o app for traduzido.
