# EducLib — Biblioteca Escolar

O **EducLib** cuida do acervo, dos leitores e dos empréstimos de uma biblioteca escolar e mostra em que prateleira cada livro está. Funciona em **Android**, **Windows** e **Linux**, sem conta, sem mensalidade e sem precisar de internet no dia a dia. Os dados ficam no próprio aparelho.

É software livre ([GPL-3.0](LICENSE)), em português do Brasil.

**Versões atuais:** Android **17.1.0** e computador **1.6.0**. [Baixar](https://github.com/nabikendo/EducLib/releases/latest) · [O que mudou em cada versão](https://github.com/nabikendo/EducLib/releases)

## Baixar e instalar

Os arquivos ficam na [release mais recente](https://github.com/nabikendo/EducLib/releases/latest), em **Assets**.

| Sistema | Arquivo | Como instalar |
| --- | --- | --- |
| Android 7 ou superior | `EducLib-<versão>.apk` | Abra o arquivo e confirme. O Android pode pedir para autorizar a instalação por esta origem. |
| Windows (64 bits) | `EducLib-Desktop-<versão>-Windows.msi` ou `-Windows-instalador.exe` | Execute um dos dois. Instala só para o usuário atual, sem senha de administrador. |
| Zorin OS, Ubuntu, Debian (64 bits) | `EducLib-Desktop-<versão>-Linux-amd64.deb` | Abra com o instalador de programas. O EducLib aparece no menu, em *Educação*. |
| Outras distribuições Linux (64 bits) | `EducLib-Desktop-<versão>-Linux-x86_64.AppImage` | Marque o arquivo como executável e abra. Não precisa instalar. |

- Se a release mais recente não tiver os instaladores de computador, procure a anterior: algumas versões saem só para Android.
- Os instaladores do Windows não têm assinatura digital. Se aparecer “O Windows protegeu o computador”, clique em *Mais informações → Executar assim mesmo*.
- Os instaladores de computador já trazem o Java. O `SHA256SUMS.txt` serve para conferir se o download chegou inteiro.
- **Antes de atualizar, salve uma cópia de segurança** em Ajustes.

## Primeiros passos

1. **Cadastre os livros.** Digite o ISBN, o título ou o autor em *Buscar e preencher*, ou, no Android, leia o código de barras. Se você já tem uma lista em planilha, use *Ajustes → Importar planilha* (Android).
2. **Cadastre os leitores**, com turma e matrícula.
3. **Crie as estantes** e marque em que prateleira cada livro fica.
4. **Imprima** as carteirinhas e as etiquetas.
5. **Empreste e devolva** na área *Empréstimos*.
6. **Ligue a cópia de segurança** em Ajustes: semanal com senha no Android, diária no computador.

## O que o EducLib faz

**Acervo**
- Busca por título, autor ou ISBN. No Android, também filtros por público, tamanho, gênero e tipo de obra, e ordenação.
- Preenche o cadastro e oferece capas a partir de Open Library, Apple Books, BrasilAPI e Google Books.
- Estantes em livro pop-up e mapa 3D: procure um livro e veja a prateleira em destaque.
- Etiquetas de lombada com código de barras, 24 por folha A4.

**Leitores**
- Alunos e professores, agrupados por turma no Android, com histórico de empréstimos.
- Carteirinhas com QR code, 6 por folha A4 ou como imagem.
- Dois alunos com o mesmo nome continuam separados: o empréstimo aponta para o cadastro, não para o nome.

**Empréstimos**
- Vários livros de uma vez. No Android, a câmera lê a carteirinha e os livros.
- Prazos diferentes para alunos e professores, renovação de 7 dias, devolução parcial e limite opcional de livros por aluno.
- Quem devolve com atraso fica bloqueado pelo mesmo número de dias. O bloqueio pode ser retirado à mão.
- Fila de reservas para livros esgotados, aviso pelo WhatsApp e comprovante em PDF (Android).
- *Desfazer* para exclusões e devoluções.

**Gestão**
- Relatórios por turma, livros mais lidos e quem mais leu, com exportação em CSV.
- Inventário por estante ou do acervo inteiro: mostra o que falta e o que está fora do lugar.
- Virada de ano: passa as turmas e apaga os dados de quem saiu. Não pode ser desfeita.

**Aparência**
- Estilos *Liquid Glass* e *Material 3 Expressive*, claro ou escuro, em cinco cores. No Android há também as cores do sistema e oito ícones.
- Teclado opcional em estilo de máquina de escrever, só dentro do app. As senhas usam sempre o teclado do aparelho.

### Android e computador

Os dois usam as mesmas regras de empréstimo e o mesmo formato de cópia. Algumas funções existem só em um deles:

| Função | Android | Computador |
| --- | :---: | :---: |
| Acervo, leitores, empréstimos, estantes e mapa 3D | ✓ | ✓ |
| Busca de livros e capas na internet | ✓ | ✓ |
| Carteirinhas, etiquetas, relatórios, inventário e virada de ano | ✓ | ✓ |
| Cópia protegida com senha e junção de cópias | ✓ | ✓ |
| Leitura de códigos | Câmera | Leitor USB, no inventário |
| Filtros e ordenação do acervo | ✓ | — |
| Fila de reservas | ✓ | — |
| Aviso pelo WhatsApp e comprovante em PDF | ✓ | — |
| Importar livros de uma planilha CSV | ✓ | — |
| Medir estantes com realidade aumentada | ✓ | — |
| Bloqueio com digital, rosto ou PIN | ✓ | — |
| Aviso de atrasos | Notificação por volta das 9h e widget | Ao abrir o programa |
| Cópia automática | Semanal, com senha | Diária, sem senha |
| Exportar o acervo (CSV) | ✓ | — |
| Exportar os atrasos (CSV) | — | ✓ |

As reservas feitas no Android são preservadas quando a cópia passa pelo computador.

## Cópias e troca de dados entre aparelhos

Não há sincronização automática. Para levar os dados de um aparelho a outro, salve uma cópia protegida em *Ajustes*, passe o arquivo e use *Importar* no destino, com a mesma senha.

A importação mostra antes o que entra, o que muda e o que está diferente nos dois lados, e **junta** os dados sem apagar nada. *Substituir tudo* é uma escolha à parte. Uma devolução registrada nunca é desfeita, e um cadastro apagado em só um dos aparelhos volta na junção.

| Arquivo | Leva | Protegido por senha |
| --- | --- | :---: |
| Cópia protegida (`.educlib`) — recomendada | Dados e fotos | ✓ |
| Cópia com fotos (`.edulib.zip`), criada no Android | Dados e fotos | — |
| Só os dados (`.json`) | Dados, sem fotos | — |

- **Sem a senha, a cópia protegida não abre e não há como recuperá-la.** Ela usa AES-256-GCM, com chave derivada por PBKDF2-HMAC-SHA256 (210.000 iterações).
- Os arquivos sem senha trazem nomes, turmas e telefones de leitores. Guarde-os em local privado.
- A cópia semanal do Android vai para a pasta que você escolher e mantém as 4 mais recentes. A diária do computador mantém as 7 mais recentes na pasta `copias`, junto dos dados.
- Se uma foto não puder ser lida, o app avisa e permite salvar uma cópia parcial, com a lista do que faltou.

No computador, a biblioteca fica em `%APPDATA%\EducLib` (Windows) ou `~/.local/share/educlib` (Linux), no arquivo `biblioteca.json`. A versão anterior fica em `biblioteca.json.bak`.

## Mapa 3D e realidade aumentada

No Android, *Estantes* fica no topo do Acervo e o mapa abre pelo ícone de cubo dentro dela, ou pelo menu do livro, em *Ver no mapa 3D*. No computador, use o botão *Mapa 3D* em *Estantes* ou o ícone de cubo ao lado do livro.

Arraste para girar, aproxime com os dedos ou a roda do mouse e alterne entre *Vista 3D* e *Planta*. As medidas de cada estante podem ser digitadas em *Medidas*.

Em celulares com ARCore, o Android também mede as estantes com a câmera:

1. No mapa 3D, toque no ícone de realidade aumentada. Instale o “Google Play Services para RA” se o app pedir.
2. Marque **dois pontos fixos no piso**, como os dois lados da porta. Eles definem a origem do mapa. Use sempre os mesmos, para que estantes medidas em dias diferentes caibam no mesmo mapa.
3. Escolha ou crie uma estante. De frente para ela, marque o canto inferior **esquerdo** e o **direito**, rentes ao piso, e depois a borda superior.
4. Confira profundidade, altura, prateleiras e colunas e salve.
5. Em *Estantes*, toque em uma prateleira para dizer quais livros ficam nela.

A profundidade vem do movimento da câmera, então a precisão costuma ficar em alguns centímetros, com boa iluminação. Nenhuma imagem é gravada ou enviada. Em aparelhos sem ARCore, o mapa funciona com medidas digitadas ou estimadas.

## Privacidade

O EducLib não exige conta, não guarda dados na nuvem e não usa serviços de IA. O backup automático do Android está desativado. O app usa a internet só para:

| Quando | Com quem fala | O que envia |
| --- | --- | --- |
| Procurar versão nova: no Android, sozinho, no máximo a cada 12 horas; no computador, ao abrir, se você ligar | GitHub | Nada da biblioteca |
| Buscar um livro ou uma capa | Open Library, Apple Books, BrasilAPI, Google Books e Amazon (só capas) | O texto digitado, ou ISBN, título e autor |

Nomes, turmas, telefones e empréstimos não são enviados nessas consultas. O *Avisar no WhatsApp* abre o WhatsApp com o telefone e a mensagem prontos, e só envia se você confirmar lá.

- No Android, o bloqueio opcional pede digital, rosto ou PIN ao abrir e depois de 1 minuto fora do app, e esconde os dados na lista de apps recentes.
- Fotos novas são gravadas sem metadados, como a localização. As capas escolhidas ficam no aparelho.
- O banco de dados do aparelho não é cifrado pelo EducLib. Proteja o aparelho com senha, principalmente computadores compartilhados.

## Desenvolvimento

Kotlin, Jetpack Compose e Room no Android; Compose for Desktop no computador. O código comum fica em `shared/` e é compilado pelos dois.

| Pasta | Conteúdo |
| --- | --- |
| [`app/`](app) | App Android: telas, banco Room, widget, lembretes, bloqueio e varredura com RA. |
| [`desktop/`](desktop) | App para Windows e Linux, com instaladores `.msi`, `.exe`, `.deb` e AppImage. |
| [`shared/`](shared) | Entidades, regras de empréstimo e reserva, cópias e junção, busca de livros, relatórios, inventário, impressão, estantes, mapa 3D e temas. |
| [`.github/workflows/`](.github/workflows) | CI e publicação do APK e dos instaladores. |
| [`tasks/`](tasks) | Notas de planejamento e lições de desenvolvimento. |

Leia também [`IOS_PORTING_GUIDE.md`](IOS_PORTING_GUIDE.md), com o formato das cópias e as regras de junção, e [`DESIGN_DIRECTION.md`](DESIGN_DIRECTION.md), com a direção visual.

**Requisitos:** JDK 17, Gradle 9.3.1 ou superior e, para o Android, o SDK 37. O repositório ainda não traz o Gradle Wrapper.

Na raiz, para o Android:

```bash
gradle assembleDebug
gradle testDebugUnitTest
```

Dentro de `desktop/`, para o computador:

```bash
gradle run
gradle test
gradle packageDeb                # Linux
gradle packageMsi packageExe     # Windows
```

A varredura com RA só pode ser testada em um aparelho físico compatível com ARCore.

## Publicar uma versão

**Android**

1. Em `app/build.gradle.kts`, aumente o `versionCode` e mude o `versionName`. Integre à `main`.
2. Crie uma release com uma tag igual à versão, com `v` minúsculo (exemplo: `v17.1.0`). Com `V` maiúsculo o workflow não roda.
3. O workflow *Release Android APK* roda os testes, assina o APK e só o anexa se o pacote, a versão e o certificado baterem com os da última release.

**Computador**

1. Mude `version` em `desktop/build.gradle.kts` e integre à `main`.
2. Em *Actions → Release Desktop → Run workflow*, informe a tag da release do Android (exemplo: `v17.1.0`). Os instaladores são anexados a ela, e tudo fica na mesma página.

Também é possível enviar uma tag `desktop-vX.Y.Z`, que cria uma release só do computador, sem marcá-la como a mais recente.

**Como os apps se atualizam:** o Android procura um APK na release mais recente e confere pacote, versão e certificado antes de abrir o instalador; a pessoa sempre confirma. O computador procura o instalador mais novo entre as releases e confere o SHA-256. Uma release sem APK marcada como a mais recente deixa o Android sem aviso de atualização.

### Assinatura de releases

As atualizações precisam preservar o mesmo `applicationId` e ser assinadas com a mesma chave privada. Não perca nem substitua a keystore de release: sem ela, o Android não instala uma versão nova por cima da anterior. Guarde uma cópia segura fora deste repositório. Keystores (`*.jks` e `*.keystore`) estão ignoradas pelo Git.

Para publicar pelo GitHub Actions, configure em **Settings → Secrets and variables → Actions → Repository secrets**:

- `ANDROID_KEYSTORE_BASE64`: conteúdo Base64 do arquivo `.jks`.
- `ANDROID_KEYSTORE_PASSWORD`: senha da keystore.
- `ANDROID_KEY_PASSWORD`: senha da chave `upload`.

Nunca grave esses valores no código, em issues ou em arquivos versionados.

> **Migração da chave:** instalações de APKs de debug ou builds assinados com outra keystore podem não aceitar uma primeira versão assinada com uma chave diferente. Talvez seja necessário fazer backup dos dados e reinstalar o app. Depois da primeira release assinada, mantenha a mesma keystore.

## Licença e créditos

O EducLib é software livre, distribuído sob a **GNU General Public License, versão 3 ou posterior** (`GPL-3.0-or-later`). Consulte o texto completo em [`LICENSE`](LICENSE).

Em resumo, e sem substituir o texto da licença:

- você pode usar, estudar, modificar e redistribuir o EducLib, inclusive em outras escolas;
- quem distribuir o app ou uma versão modificada precisa entregar também o código-fonte correspondente, sob a mesma licença;
- o programa é fornecido sem garantia.

Versões publicadas até a 16.5.0 foram distribuídas sob a licença MIT, e quem as recebeu continua podendo usá-las nos termos da MIT. A GPL vale para o código a partir desta mudança.

As bibliotecas de terceiros mantêm as próprias licenças. AndroidX, Jetpack Compose, Room, ZXing, ZXing Android Embedded, OkHttp, Moshi e Coil usam Apache 2.0. O SDK do ARCore e o “Google Play Services para RA” são distribuídos pelo Google sob os próprios termos.

Criado por [@nabikendo](https://github.com/nabikendo).
