# EducLib para quem desenvolve

Aqui estão a parte técnica, os formatos de dados e a publicação de versões. Para instalar e usar o EducLib, veja o [README](README.md).

O EducLib é feito em Kotlin, com Jetpack Compose no Android, Compose Multiplatform no computador e Room no banco do Android.

## Estrutura do repositório

| Pasta | Conteúdo |
| --- | --- |
| [`app/`](app) | App Android (Jetpack Compose, Room, widget, lembretes, varredura com RA). |
| [`desktop/`](desktop) | App para Windows e Linux (Compose for Desktop, JVM), com instaladores `.msi`, `.exe`, `.deb` e AppImage. |
| [`shared/`](shared) | Código comum aos dois apps, sem dependência de Android: entidades, formato de backup, regras de empréstimo, busca e mapa 3D. |
| [`.github/workflows/`](.github/workflows) | CI, release do APK Android e release dos instaladores de computador. |
| [`tasks/`](tasks) | Notas de planejamento e lições de desenvolvimento. |

Documentos complementares: [`IOS_PORTING_GUIDE.md`](IOS_PORTING_GUIDE.md) (contrato de dados para uma futura versão iOS) e [`DESIGN_DIRECTION.md`](DESIGN_DIRECTION.md) (direção visual).

## Requisitos de desenvolvimento

- Android Studio com suporte a JDK 17.
- Android SDK 37 para compilar a configuração atual (`compileSdk` 37).
- Android 7.0 (API 24) ou superior para instalar o app.

Abra a pasta do repositório no Android Studio, aguarde a sincronização do Gradle e execute em um emulador ou dispositivo. Pela linha de comando, use o Gradle Wrapper do repositório, que baixa a versão certa do Gradle: `./gradlew assembleDebug` (no Windows, `gradlew.bat assembleDebug`).

Para rodar todos os testes de unidade (os mesmos que o CI e o workflow de release rodam):

```bash
./gradlew testDebugUnitTest
```

A varredura com RA só pode ser testada em um aparelho físico compatível com ARCore; emuladores não reproduzem a câmera e a profundidade reais.

## Funções em detalhe

- Cadastro e consulta local de livros, leitores e empréstimos.
- Importação de alunos por planilha (.xlsx ou .csv, do SGE ou do Excel): o app sugere as colunas de nome, turma, matrícula e telefone, mostra uma prévia e não duplica quem já está cadastrado (mesma matrícula ou, sem matrícula, mesmo nome na mesma turma). Os alunos entram pelo mesmo armazenamento cifrado do cadastro manual.
- Busca e filtros rápidos para encontrar livros e acompanhar devoluções.
- Backup JSON com leitura de backups legados v1. Ao importar, o app mostra o que será incluído, atualizado ou está diferente nos dois lados e **junta** a cópia aos dados do aparelho; substituir tudo é uma escolha à parte.
- Backup portátil ZIP (`.edulib.zip`) com manifesto, índice e fotos locais de livros e leitores. Se uma foto não puder mais ser lida, o app avisa e permite salvar uma cópia parcial, que leva a lista do que faltou.
- Cópia protegida (`.educlib`): o mesmo conteúdo do ZIP, trancado com senha (AES-256-GCM, chave por PBKDF2-HMAC-SHA256 com 210.000 iterações).
- Bloqueio opcional do app com a digital, o rosto ou o PIN do Android.
- Dados dos leitores cifrados no aparelho: no Android, o banco usa o SQLCipher com a chave guardada pelo Android Keystore; no computador, os arquivos de dados e as cópias diárias usam AES-256-GCM com uma chave protegida pelo Windows (DPAPI) ou, no Linux, guardada em `~/.config/educlib` só para o dono. As fotos dos leitores usam a mesma cifra AES-256-GCM nos dois apps; no Android, com uma chave só delas, também guardada pelo Android Keystore. As capas de livros ficam abertas. Os dados e as fotos de versões anteriores são cifrados na primeira abertura, sem perda.
- Cadastro por busca de título, autor ou ISBN em bases abertas (Open Library, Apple Books, BrasilAPI e Google Books), com escolha de capa.
- Resumo na ficha de cada livro. Os dos livros mais conhecidos estão em `resumos/RESUMOS.txt` (um por linha, com o formato explicado no alto do arquivo) e vão dentro dos dois programas; os outros são procurados no Google Livros quando a ficha abre, e o app guarda o trecho que conta a história, sem a propaganda. O que a pessoa escreve vale mais que os dois.
- Importação do acervo por planilha (`.xlsx` ou CSV), sem repetir o que já está lá. Uma lista só de ISBN também serve: o app busca título e autor, e o que nenhuma base conhece fica numa lista para completar. Há também a busca de todas as capas que faltam de uma vez.
- No Android, o app abre direto no acervo; lembretes e bloqueio são ligados em Ajustes, e a câmera só é pedida na hora de ler um código. No computador, a primeira abertura apresenta aviso de atrasos, cópia diária e busca de versões novas.
- Carteirinhas com QR code e etiquetas com código de barras, para enviar como imagem ou imprimir em folhas A4 (6 carteirinhas do tipo bilhete, 9 do tamanho de um cartão de banco ou 24 etiquetas). As carteirinhas saem por turma; no Android, também num PDF para enviar. Ao enviar uma pelo Android, vai junto um passo a passo para guardá-la na Carteira do Google ou na Samsung Wallet; o EducLib não fala com nenhuma das duas.
- Etiqueta do empréstimo, com a data de devolução, o leitor e o QR do livro, logo depois de emprestar: em PDF ou na impressora, a partir da primeira etiqueta livre da folha.
- Estantes em livro pop-up, com busca que mostra em que prateleira o livro está.
- Empréstimo e devolução de vários livros por vez; no Android, lendo a carteirinha e os livros em sequência com a câmera; no computador, com um leitor USB em qualquer campo da janela.
- **Câmera do Android** (pasta `app/.../camera`): o visor é uma pílula nítida sobre a própria imagem desfocada, com lanterna, zoom, código digitado e código lido de uma foto. Ela fica aberta de um livro ao outro, e a resposta de cada leitura é um `ScanReply`, o mesmo no balcão, no inventário e no Acervo. Abaixo do Android 12, na economia de bateria e no alto contraste, o resto da imagem só escurece. O desfoque e a câmera de verdade são testados no emulador do GitHub (`CameraOnDeviceTest`), e as fotos da tela vão no relatório.
- **Modo balcão:** a tela inteira só com empréstimo e devolução, para um monitor usar sem chegar ao resto do app. Valem as mesmas regras (bloqueio, limite, fila de reservas). Para sair, o Android pede a digital, o rosto ou o PIN do aparelho, e o computador pede uma senha de números criada ao abrir. Fechar o app não sai do balcão.
- Teclado opcional em estilo de máquina de escrever, só dentro do app; as senhas usam sempre o do aparelho.
- Relatórios por turma, livros mais lidos e quem mais leu; inventário do acervo ou de uma estante, pela câmera ou por leitor de código, que conta exemplares, continua outro dia, vai na cópia de segurança e na sincronização (duas pessoas podem conferir estantes diferentes) e lista o que falta em PDF ou planilha; virada de ano, que passa as turmas, guarda num PDF o histórico de leitura de quem sai e depois apaga os dados dele.
- **Painel do professor:** na ficha do professor, em Leitores, mostra o que os alunos das turmas dele estão lendo agora e quem está com atraso, e gera um PDF para entregar a ele. As turmas vêm do campo Turmas do cadastro; matrícula, telefone e bloqueios não aparecem.
- Desfazer para exclusões e devoluções, e limite opcional de livros por aluno.
- Bloqueio por atraso: quem está com um livro atrasado além do limite escolhido em Ajustes → Empréstimos → Prazos não pega outro nem entra na fila de reservas até devolver; a tela mostra o motivo. O padrão bloqueia já no primeiro dia de atraso, e o ajuste pode ser desligado.
- Renovação: mais 7 dias de prazo, só para livro em dia e que ninguém está esperando. Livro atrasado precisa ser devolvido, e quem está na fila sem exemplar livre passa na frente. Quando não dá para renovar, o motivo aparece no lugar do botão.
- Aviso de reserva: quando um livro volta, o EducLib diz para quem separá-lo e abre a mensagem de WhatsApp já escrita para o próximo da fila, ou para o responsável. Quem envia é a pessoa. No modo balcão, o monitor só vê que o livro deve ser separado; a mensagem espera alguém sair do balcão.
- Cópia semanal com senha numa pasta escolhida (Android). O computador também grava e abre a cópia `.educlib`.
- No computador, os mesmos temas, modo escuro e busca de livros com capa do Android.
- Lembretes locais de devolução, opcionais e configuráveis pela pessoa usuária.
- Widget de tela inicial com contagens de devoluções atrasadas e próximas.
- Interface em português brasileiro, com navegação lateral para tablets, Split View no acervo e transição compartilhada de capas; respeita o tamanho de fonte do sistema.
- Verificação de novas releases públicas do GitHub; a instalação sempre depende da confirmação do Android.
- **Mapa 3D da biblioteca:** mostra as estantes na planta, as prateleiras ocupadas e, ao buscar um livro, destaca a estante e a prateleira onde ele está (no Android, *Acervo → Estantes → Ver o mapa 3D*, ou os detalhes do livro; no computador, *Estantes → Mapa 3D*). Arraste para girar, use pinça para aproximar e alterne entre vista 3D e planta.
- **Varredura com realidade aumentada (opcional):** em aparelhos com ARCore, como o Galaxy S24 FE, *Escanear a biblioteca*, no mapa, mede cada estante com a câmera e grava posição, largura, altura e orientação no mapa.

### Varredura com RA

O S24 FE não tem sensor LiDAR/ToF. A profundidade vem do movimento da câmera, então a precisão costuma ficar em alguns centímetros com boa iluminação. Por isso o app mede estantes em vez de gerar uma malha 3D bruta da sala. A câmera é usada apenas no aparelho: nenhuma imagem é gravada ou enviada.

## Versão para computador (Windows e Linux)

A pasta [`desktop/`](desktop) contém o EducLib para computador, com acervo, leitores, empréstimos e devoluções (com as mesmas regras de prazo, devolução parcial e bloqueio por atraso do Android), estantes e o mesmo mapa 3D. A medição com realidade aumentada continua só no Android; no computador, as medidas das estantes são digitadas em *Mapa 3D → Medidas*.

**Instalação:** os passos estão no [guia](GUIA.md#baixar-e-instalar). Os instaladores saem na mesma release do APK, pelo workflow *Release Desktop*; nem toda versão do Android traz uma nova do computador. A instalação no Windows é só para o usuário atual.

Os instaladores trazem o próprio Java, então não é preciso instalar mais nada.

**Dados:** cada computador guarda a biblioteca em `%APPDATA%\EducLib` (Windows) ou `~/.local/share/educlib` (Linux), no arquivo `biblioteca.json`. Esse arquivo é um backup EducLib v2 válido cifrado com a chave daquele computador, e a versão anterior fica em `biblioteca.json.bak`. Se o arquivo estragar (uma queda de energia, por exemplo), o programa oferece voltar ao `.bak` ou à cópia diária mais nova que abrir, e guarda o danificado ao lado. Copiar a pasta para outro computador não leva os dados junto: a chave fica com o usuário e o computador onde foi criada. Nada é sincronizado sozinho: para levar os dados de um aparelho ao outro, use a [sincronização pelo Wi-Fi](#sincronização-pelo-wi-fi), que você inicia, ou salve uma cópia protegida em *Ajustes* e use *Importar cópia* no destino, com a mesma senha. A importação junta os dados sem apagar nada, a menos que você escolha *Substituir tudo*. Um cadastro excluído em só um dos aparelhos volta na junção de cópias (na sincronização, não). As fotos vão na cópia protegida; o JSON leva só os dados. O inventário fica em `inventario.dat`, e as fotos dos leitores em `leitores/`, também cifrados.

**Senha do modo balcão:** fica guardada só como hash (PBKDF2) em `preferencias.properties`, na pasta de dados. Como dá para sair do balcão editando esse arquivo (os passos estão no [guia](GUIA.md#dúvidas-comuns)), ela segura a curiosidade de quem está no balcão, mas não alguém com tempo e acesso às pastas do computador.

**Desenvolvimento:** com JDK 17+, dentro de `desktop/` (o Gradle Wrapper da raiz baixa o Gradle certo na primeira vez; no Windows use `..\gradlew.bat`):

```bash
../gradlew run
```

```bash
../gradlew test
```

`../gradlew packageDeb` gera o `.deb` no Linux; `../gradlew packageMsi packageExe` gera os instaladores no Windows. Para publicar, atualize `version` em `desktop/build.gradle.kts`, mescle na `main` e rode o workflow *Release Desktop* pela `main`, com a tag da release do APK que vai receber os instaladores (exemplo: `v17.8.0`). Ele os gera no Windows e no Ubuntu 22.04. Também dá para enviar uma tag `desktop-vX.Y.Z` igual à versão: aí ele cria uma release própria, sem marcá-la como a mais recente, para não interferir na atualização do app Android. O código sem dependência de Android (entidades, formato de backup, regras de empréstimo, busca e mapa 3D) fica em [`shared/`](shared) e é compilado pelos dois apps.

### Assinatura das atualizações do computador

O workflow *Release Desktop* assina a lista `SHA256SUMS.txt` com uma chave Ed25519 e publica a assinatura como `SHA256SUMS.txt.sig` (64 bytes). O atualizador do app só aceita um instalador quando essa assinatura confere com a chave pública embutida em [`desktop/src/main/resources/educlib-update-signing-key.pem`](desktop/src/main/resources) e o SHA-256 do arquivo baixado confere com a lista. Assim ele sabe que o instalador saiu do workflow do projeto, e não só que chegou inteiro. Versões do app até a 1.6.0 continuam conferindo apenas o SHA-256.

A chave privada fica no secret `DESKTOP_UPDATE_SIGNING_KEY` do GitHub Actions e numa cópia guardada por quem mantém o projeto. O par em uso já foi criado. Só crie outro se a chave vazar ou se perder, com o OpenSSL (no Windows ele vem no Git Bash):

```bash
openssl genpkey -algorithm ed25519 -out educlib-update-signing-key.private.pem
openssl pkey -in educlib-update-signing-key.private.pem -pubout -out educlib-update-signing-key.pem
```

1. Copie todo o conteúdo de `educlib-update-signing-key.private.pem` (com as linhas `BEGIN` e `END`) para um secret do repositório chamado `DESKTOP_UPDATE_SIGNING_KEY` (*Settings → Secrets and variables → Actions*).
2. Coloque `educlib-update-signing-key.pem` (a chave **pública**) em `desktop/src/main/resources/` e envie para a `main` antes de gerar a próxima versão do computador.
3. Guarde o arquivo `.private.pem` num lugar seguro fora do repositório e apague a cópia da pasta de trabalho. Sem ele não é possível assinar versões novas que os apps já instalados aceitem; se ele vazar, troque a chave e publique uma versão nova do app com a chave pública nova.

O workflow para antes de gerar os instaladores se o secret faltar ou não corresponder à chave pública do app.

Para conferir à mão uma release baixada (na pasta com os arquivos):

```bash
openssl pkeyutl -verify -pubin -inkey educlib-update-signing-key.pem -rawin -in SHA256SUMS.txt -sigfile SHA256SUMS.txt.sig
sha256sum -c --ignore-missing SHA256SUMS.txt
```

Os instaladores do Windows (`.msi` e `.exe`) continuam sem assinatura de código da Microsoft (Authenticode). Ela tiraria o aviso "O Windows protegeu o computador", mas exige um certificado pago.

## Privacidade e backup

Os registros do acervo ficam no armazenamento local do aplicativo. O projeto não exige conta, não sincroniza o acervo em nuvem (a sincronização opcional vai direto do celular ao computador pela rede local) e não envia dados pessoais da biblioteca a serviços de IA. Há duas funções opcionais que usam internet: o verificador consulta a API pública do GitHub para procurar releases e, quando a pessoa busca um livro ou uma capa ou importa uma planilha, o app consulta bases de livros com o ISBN, o título e o autor. Nomes de leitores, turmas, telefones e histórico de empréstimos não são enviados por essas consultas.

A exportação de backup é uma ação explícita; o backup automático do Android está desativado. O JSON pode conter dados pessoais, como nomes, turmas e telefones, e não inclui fotos locais; sua tela de restauração mostra uma prévia das contagens. O ZIP portátil inclui as fotografias locais de livros e leitores, além dos registros; ambos os formatos devem ser guardados/compartilhados somente em local privado. Antes da restauração ZIP, o app pede confirmação e informa que o arquivo pode conter dados pessoais e fotos, sem criptografia. Para guardar ou enviar uma cópia, prefira a **protegida** (`.educlib`): sem a senha ela não abre, e a senha não pode ser recuperada. A busca de livros envia às bases só o texto digitado, ou o ISBN, o título e o autor do livro; nunca dados de leitores. As capas escolhidas ficam gravadas no aparelho. Fotos novas são regravadas sem metadados, como a localização. O ZIP valida manifesto, índice de mídia, caminhos e limites de tamanho (30 MB de dados, 20 mil fotos de até 12 MB e 2 GB no total, iguais no celular e no computador); se uma foto local cadastrada estiver inacessível, a exportação só continua com a confirmação da pessoa, e o arquivo fica marcado como parcial. Consulte [`IOS_PORTING_GUIDE.md`](IOS_PORTING_GUIDE.md) para o contrato versionado de dados e os cuidados de interoperabilidade futura.

### Sincronização pelo Wi-Fi

O celular e o computador podem juntar os dados direto pela rede local (o Wi-Fi da escola), sem internet e sem nuvem: no computador, **Ajustes > Sincronizar com o celular** abre uma janela que escuta enquanto estiver aberta (porta TCP 47320, procura por UDP 47321); no celular, **Ajustes > Segurança e dados > Sincronizar com o computador** procura o computador ou aceita o endereço digitado.

- **Pareamento:** na primeira vez, as duas telas mostram o mesmo código de seis dígitos, e a pessoa confirma nos dois aparelhos antes de qualquer dado sair. O computador só aceita um celular novo com "Parear um celular novo" ligado. Cada aparelho guarda a chave pública do outro, cifrada junto com os dados.
- **Transporte:** aperto de mão com chaves P-256 (três trocas ECDH, como no X3DH) e mensagens em AES-256-GCM. Quem só copiou a chave pública de um aparelho pareado não consegue calcular a chave da conversa. O código de seis dígitos protege o primeiro encontro contra quem estiver no meio da conexão.
- **Junção:** a mesma da importação de cópias ([`BackupMerge`](shared/src/main/kotlin/com/example/data/BackupMerge.kt)): vale a edição mais recente, e sem como decidir fica a versão do computador.
- **Exclusões:** cada aparelho guarda o que os dois tinham em comum no fim da última sincronização ([`SyncBase`](shared/src/main/kotlin/com/example/sync/SyncBase.kt)). O que estava lá e sumiu foi apagado, e sai do outro aparelho também, a menos que nele o registro tenha sido mudado, esteja emprestado ou tenha reserva nova: aí ele fica nos dois. Mais de 20 registros de uma vez só saem depois que alguém confirma na tela. A primeira sincronização só junta, e trocar os dados por uma cópia nunca apaga nada no outro aparelho.
- **Fotos:** capas e fotos de leitores vão depois dos dados, pela mesma conexão cifrada, só as que faltam ou mudaram. Se a mesma foto mudou nos dois lados, cada aparelho fica com a sua.
- **Inventário:** o que cada aparelho conferiu é reunido título a título ([`InventoryMerge`](shared/src/main/kotlin/com/example/tools/InventoryMerge.kt)), respeitando o que foi corrigido, concluído ou descartado desde a última sincronização. Se os dois contaram o mesmo título, vale a contagem maior. Dois inventários diferentes em andamento não se misturam: cada aparelho fica com o seu, e o resultado avisa.
- **Versões diferentes:** com um aparelho na 17.3.0 ou anterior, a sincronização funciona como nela: junta os dados, sem exclusões nem fotos. Com um na 17.4.1 (Android) ou na 1.9.0 (computador), ou anterior, tudo passa menos o inventário, e o resultado avisa.
- No Android 17 em diante, o app pede a permissão de dispositivos próximos (rede local) na hora de sincronizar. No Windows, o firewall pode perguntar se o EducLib pode usar a rede: permita em redes privadas. Redes que isolam os aparelhos entre si (comum em Wi-Fi de visitantes) impedem a sincronização.

## Releases e atualização pelo app

A versão do Android está em `app/build.gradle.kts` (`versionName` e `versionCode`), e a do computador em `desktop/build.gradle.kts` (`version`). A página [Releases](https://github.com/nabikendo/EducLib/releases) mostra o que foi publicado.

Ao abrir, o app consulta a release pública mais recente no máximo uma vez a cada 12 horas. Se encontrar um APK com versão superior à instalada, mostra um aviso dentro do app. **Baixar atualização** baixa o APK para o cache e valida pacote, nome/código de versão e certificado SHA-256 contra o app instalado antes de encaminhá-lo ao instalador Android. No Android 8 ou superior pode ser necessário autorizar a instalação para esta origem. A pessoa ainda precisa confirmar a instalação; ela nunca é silenciosa.

Na primeira abertura depois de atualizar, o app mostra uma vez as novidades da versão instalada (e das que a pessoa pulou, até três). O texto vem de [`novidades/NOVIDADES.md`](novidades/NOVIDADES.md), que entra no APK e no programa do computador, e o workflow de release usa o mesmo trecho como texto da release no GitHub. Em *Ajustes › Sobre › Novidades desta versão* (no computador, *Ajustes › Atualização › Ver novidades*) dá para ver de novo. Quem acabou de instalar não vê a tela.

### Assinatura de releases

As atualizações precisam preservar o mesmo `applicationId` e ser assinadas com a mesma chave privada. Não perca nem substitua a keystore de release: sem ela, o Android não instala uma versão nova por cima da anterior. Guarde uma cópia segura fora deste repositório. Keystores (`*.jks` e `*.keystore`) estão ignoradas pelo Git.

Para publicar pelo GitHub Actions, configure em **Settings → Secrets and variables → Actions → Repository secrets**:

- `ANDROID_KEYSTORE_BASE64`: conteúdo Base64 do arquivo `.jks`.
- `ANDROID_KEYSTORE_PASSWORD`: senha da keystore.
- `ANDROID_KEY_PASSWORD`: senha da chave `upload`.

Nunca grave esses valores no código, em issues ou em arquivos versionados.

### Publicar uma nova versão

1. Incremente `versionCode` e atualize `versionName` em `app/build.gradle.kts`, e escreva as novidades da versão em [`novidades/NOVIDADES.md`](novidades/NOVIDADES.md) (trecho `## X.Y.Z`; o que mudou no computador vai em `### Computador X.Y.Z`). Os testes falham se a versão do app não tiver o seu trecho.
2. Mescle as alterações verificadas na `main`. **Mesclar uma mudança de `versionName` na `main` publica a versão:** o workflow `Release Android APK` roda os testes de unidade e os do emulador, cria sozinho a tag `vX.Y.Z` e a release, se ainda não existirem. Para publicar de novo uma versão que já existe, ou se o workflow não rodar, também dá para enviar a tag manualmente (exemplo: `v16.6.1`) ou usar *Run workflow* em Actions a partir da `main`.
3. O workflow exige que o commit esteja em `main`, executa os testes, compila e assina o APK e compara package, `versionName`, `versionCode` crescente e SHA-256 do certificado com a última release publicada antes de criar a release e anexar o artefato. A tag precisa corresponder a `versionName`; o workflow falha se os segredos de assinatura não estiverem configurados ou se qualquer verificação falhar.

O verificador de atualização procura um APK anexado à release mais recente. Releases sem arquivo `.apk` não geram aviso de atualização.

> **Migração da chave:** instalações de APKs de debug ou builds assinados com outra keystore podem não aceitar uma primeira versão assinada com uma chave diferente. Talvez seja necessário fazer backup dos dados e reinstalar o app. Depois da primeira release assinada, mantenha a mesma keystore.

## Bibliotecas de terceiros

As bibliotecas de terceiros mantêm as próprias licenças. AndroidX, Jetpack Compose, Room, ZXing Android Embedded, OkHttp, Moshi e Coil usam Apache 2.0. O SQLCipher usa licença BSD (Zetetic). O SDK do ARCore e o “Google Play Services para RA” são distribuídos pelo Google sob os próprios termos. A lista que a pessoa vê fica em Ajustes → Sobre → Sobre o EducLib.

## Build da Play Store

`./gradlew bundlePlay` gera o bundle da Play: igual ao release, mas com `UPDATE_CHANNEL = "play"`, sem o atualizador do GitHub e sem a permissão de instalar apps (`app/src/play/AndroidManifest.xml` a remove). O APK das releases continua sendo o build `release` (canal GitHub). Se uma cópia do canal GitHub for instalada pela Play, o app reconhece a loja como instaladora e também esconde o atualizador.
