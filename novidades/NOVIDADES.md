# Novidades do EducLib

<!--
Este arquivo é a única fonte das novidades de cada versão. O app Android e o do computador mostram
o trecho da versão instalada uma vez, depois da atualização, e o workflow "Release Android APK" usa
o mesmo trecho como texto da release no GitHub. Assim o que aparece no app e no GitHub é igual.

Como escrever:
- Cada versão do Android começa com "## X.Y.Z" (a mesma do versionName em app/build.gradle.kts).
- O que mudou no computador vai dentro da mesma versão, em "### Computador X.Y.Z" (a mesma do
  version em desktop/build.gradle.kts).
- Uma linha só com **Texto em negrito** vira título. Linhas com "- " viram itens. O resto vira parágrafo.
- Os testes falham se a versão do app (Android ou computador) não tiver o seu trecho aqui.
- A versão mais nova fica em cima.
-->

## 17.13.0

**Câmera em pílula**
O visor virou uma pílula nítida, com o resto da imagem desfocado. A resposta aparece no alto, com a capa e o título do livro.

- No **Acervo**, leia o código e toque em **Emprestar**. Se o livro ainda não está no acervo, toque em **Cadastrar**.
- Nos empréstimos, no balcão e no inventário, leia um livro atrás do outro, sem fechar a câmera, e no fim toque em **Concluir**.
- Embaixo ficam a lanterna, o zoom, a leitura do código por uma foto e o código digitado.

Em aparelhos com Android 11 ou mais antigo, o fundo só escurece, sem desfoque.

**Resumo de cada livro**
A ficha do livro mostra um resumo curto. Mais de 1.200 livros conhecidos já vêm com ele. Os outros são procurados no Google Livros, que não tem todos.

- Se achar um erro, toque no lápis e escreva o seu.
- A busca manda só o título e o autor. Para desligar, vá em **Ajustes › Biblioteca**.

**No tablet**
- As abas ficam embaixo, como no celular. Para voltar ao menu ao lado, vá em **Ajustes › Aparência › Menu do tablet**.
- A fila de livros abre o Acervo e ficou maior.

A câmera nova foi testada num Android virtual. Se ela não ler bem no seu aparelho, toque em **Digitar** e conte em Ajustes › Aparelho e ajuda › Diagnóstico e relato.

### Computador 1.18.0

- A ficha de cada livro mostra um resumo curto. Para corrigir, clique no lápis.
- Quando o livro não vem com um resumo pronto, o programa procura no Google Livros. Dá para desligar em **Ajustes**.

## 17.12.1

**Publicação automática na Play**
Esta versão estreia a publicação automática: ao publicar no GitHub, o aplicativo também é enviado para a faixa de teste (alpha) da Play Store. Nenhuma novidade de recurso — o aplicativo é o mesmo da 17.12.0, e o computador continua na 1.17.0.

## 17.12.0

**Carteirinha que cabe na carteira**
Abaixo da carteirinha, escolha **Bilhete**, o tamanho de sempre, ou **Cartão**, de 5,4 × 8,6 cm, como um cartão de banco. O app lembra a última escolha.

- Na folha A4 cabem 9 cartões ou 6 bilhetes.
- Imprima em tamanho real, sem ajustar à página. Antes de fazer a turma toda, imprima uma e teste a leitura no balcão.

**Passo a passo ao enviar**
O botão **Enviar** manda, junto da imagem, um texto que ensina a guardá-la na Carteira do Google ou na Samsung Wallet. É opcional: a imagem sozinha já funciona no balcão.

O tamanho novo ainda não foi testado numa impressora, nem o passo a passo num celular real. Se algo ficar estranho, conte em Ajustes › Aparelho e ajuda › Diagnóstico e relato.

### Computador 1.17.0

- A carteirinha também sai no tamanho de um cartão de banco, uma por vez ou para a turma toda.
- Em telas baixas, a janela da carteirinha rola, e os botões continuam à vista.

## 17.11.1

**Correções no tablet**
- O Acervo segue o tema escolhido. Antes ele ficava sempre escuro, mesmo ao lado do menu claro.
- Com o tablet em pé, o botão de adicionar livro volta a aparecer no Acervo.
- Com a ficha de um livro aberta ao lado da lista, o título dela não fica mais embaçado.

As correções ainda não foram testadas num tablet real. Se algo ficar estranho no seu, conte em Ajustes › Aparelho e ajuda › Diagnóstico e relato.

O programa de computador não mudou e continua na versão 1.16.0.

## 17.11.0

**Estantes montadas por categoria**
Em Estantes, toque em **Estantes por categoria**. O app conta os livros de cada gênero, propõe as estantes e só grava depois que você confere. Dá para desfazer tudo.

- Um PDF mostra o que guardar em cada prateleira.
- Livro que já tem lugar não se mexe, a não ser que você peça para refazer tudo.
- No cadastro, nenhum gênero vem escolhido, e o lugar é sugerido pela categoria.

**Lista só com ISBN**
Em Ajustes › Segurança e dados › Importar planilha, uma lista só com o ISBN já serve: o app busca o título e o autor na internet. ISBN repetido conta como mais um exemplar.

- O que não for achado fica em **Livros para conferir**, sem se perder.
- As bases quase nunca informam o autor dos livros didáticos. Eles entram como “Autor não informado” e já podem ser emprestados.
- Gênero, lugar e ano que a planilha não traz ficam em branco.

**Capas de uma vez**
O app procura todas as capas que faltam, sem precisar abrir livro por livro. Depois de importar uma planilha, no Wi-Fi, a busca começa sozinha.

**Empréstimos**
- Ao emprestar, sai uma etiqueta com o título, o leitor, a data de devolução e o código do livro, para imprimir ou salvar em PDF.
- A foto do leitor aparece nos empréstimos e nas reservas.

**Ajustes por assunto**
A tela mostra só os assuntos: Biblioteca, Empréstimos, Aparência, Segurança e dados, Aparelho e ajuda e Sobre. Toque em um para ver o que há dentro.

**Correções**
- O aviso depois de excluir sai em 4 segundos, ou na hora, se você arrastar para o lado.
- Uma capa que chegava durante a edição de um livro não apaga mais o que já estava escrito.
- O que foi desfeito não volta mais na sincronização seguinte.

Esta versão ainda não foi testada num celular real nem com impressora. Se algo ficar estranho, conte em Ajustes › Aparelho e ajuda › Diagnóstico e relato.

### Computador 1.16.0

- As estantes por categoria, a busca das capas que faltam e a etiqueta do empréstimo também chegam ao computador.
- O aviso depois de excluir sai em 4 segundos.

## 17.10.0

**Sala virtual da biblioteca**
Em Estantes, a sala virtual mostra a biblioteca inteira vista de cima. Toque numa estante para chegar de frente para ela e ver as capas dos livros. A sala ainda não foi testada com um acervo grande num celular real — se ficar lenta no seu, conte em Ajustes › Diagnóstico e relato.

- Toque num livro para abrir a ficha. Segure e arraste para mudar de prateleira.
- Em **Arrumar**, arraste, gire e pinte as estantes, e coloque mesas e cadeiras.
- As cores e os móveis entram na cópia de segurança e na sincronização.
- O desenho de papel ganhou as capas. O Mapa 3D continua igual.

**Fila de livros no Acervo**
No alto do Acervo, os livros ficam em fila pela lombada, e o do meio gira para mostrar a capa. A fila segue os filtros e pode ser recolhida.

**Lugar do livro agora é opcional**
Com estantes cadastradas, aparece um seletor de estante e prateleira. Se não quiser marcar, escolha **Sem lugar**.

**Visual**
- Uma gota de vidro segue o dedo na barra de abas, o botão + sai da barra no Acervo e o topo desfoca aos poucos. Pede Android 13 ou mais novo, com o vidro ligado.
- O botão Emprestar não fica mais debaixo do +.
- A busca global sai do Acervo e continua em Ajustes e ao segurar o ícone do app.

### Computador 1.15.0

- A sala virtual, a fila de livros, o seletor de estante e as capas também chegam ao computador.

## 17.9.0

**Acervo do tablet como vitrine de livros**
No tablet, o Acervo vira uma vitrine de pôsteres, como uma biblioteca de filmes: livro em destaque com a cor da capa no fundo, fileiras com os livros de verdade do acervo e **Ver tudo** para abrir a grade. Emprestar, editar e excluir continuam os mesmos. No celular, nada muda. A vitrine ainda não foi testada num tablet real — se algo ficar estranho no seu, conte em Ajustes › Diagnóstico e relato.

**Tela mais fluida e tema AMOLED**
Em telas de 90 ou 120 Hz, o EducLib usa a taxa maior sozinho; em Ajustes › Economia, tela e sons dá para limitar a 60 Hz, e o modo economia faz isso para gastar menos bateria. O tema ganha o modo AMOLED, com fundo preto puro.

**Ajustes novos**
- **Sobre o EducLib** completa: versão, canal de atualização, código no GitHub, compartilhar por link ou QR code, **Agradecimentos** e as licenças de verdade.
- **Busca global**: livros, leitores e ajustes num lugar só, pelo Acervo, pelos Ajustes ou segurando o ícone do app (que ganha os atalhos Emprestar, Devolver e Busca global).
- **Cópia das configurações**: tema, letra, lembretes, economia, idioma e ícone num arquivo, sem nenhum dado da biblioteca, para deixar outro aparelho do seu jeito.
- **Diagnóstico e relato**: um diagnóstico exportável, sem dados de leitores, para juntar ao relatar um problema.
- **Permissões explicadas** uma a uma, página de **Privacidade** dentro do app e privacidade na tela para esconder o conteúdo dos apps recentes.
- Boas-vindas na primeira abertura, sons e vibração de confirmação configuráveis e acessibilidade revisada.
- Quem instala pela Play Store atualiza pela própria loja: essa cópia não traz o atualizador do GitHub nem a permissão de instalar apps.
- Idioma: dá para escolher English, mas por enquanto a tradução cobre os menus principais e as telas novas; o restante continua em português.

### Computador 1.14.0

- O tema ganha o modo AMOLED, com fundo preto puro, igual ao Android.
- As novidades desta versão aparecem no programa depois de atualizar.

## 17.8.0

**Horário do lembrete**
Em Ajustes › Empréstimos, com os lembretes de devolução ligados, toque em Horário do lembrete e escolha a hora no relógio. Se você não mexer, continua às 9h.

- O Android pode atrasar um pouco o aviso para economizar bateria.
- A chave de ligar mostra um ✓ quando está ligada.

### Computador 1.13.0

- A chave de ligar mostra um ✓ quando está ligada.

## 17.7.0

**Visual mais novo do Android**
Quem usa o estilo Material 3 Expressive, em Ajustes › Tema, ganha controles mais simples. O Liquid Glass continua igual.

- Em Relatórios e no Inventário, o botão gera o PDF e a seta ao lado oferece a planilha.
- No mapa 3D, os controles ficam juntos numa barra embaixo.
- Período, bimestre e modo claro ou escuro viram botões em grupo, com o escolhido em destaque.
- O andamento do inventário aparece em onda.

### Computador 1.12.0

**Visual mais novo do Android**
Quem usa o estilo Material 3 Expressive, em Ajustes, ganha controles mais simples. O Liquid Glass continua igual.

- Em Relatórios e no Inventário, o botão gera o PDF e a seta ao lado oferece a planilha.
- No mapa 3D, os controles ficam juntos numa barra embaixo.
- O andamento do inventário aparece em onda.

## 17.6.0

**Antes de atualizar, salve uma cópia protegida** em Ajustes › Cópia de segurança.

**Dias sem aula**
Em Ajustes › Dias sem aula, o prazo que cairia em fim de semana, feriado, Carnaval, Corpus Christi ou nas férias que você cadastrar passa para o próximo dia de aula. Vem desligado.

- Ligar não muda os prazos já combinados. Um botão oferece passar para o próximo dia de aula os que caem em dia sem aula.

**Consulta pelo celular do aluno**
Em Ajustes › Consulta pelo celular, mostre o QR code. O aluno, no mesmo Wi-Fi, procura o livro e vê se ele está na biblioteca e onde fica. Nenhum nome, turma ou reserva aparece na página.

- Só funciona enquanto a consulta estiver ligada e o EducLib aberto na tela.
- Algumas redes de escola não deixam um aparelho falar com o outro. Nelas, a página não abre. Teste antes de divulgar.

**Baixa de livro perdido, danificado ou doado**
Use Dar baixa no livro, ou Perdido ou danificado no empréstimo. O exemplar sai da contagem e o motivo fica registrado em Ajustes › Baixas. Se o livro aparecer, toque em Voltou.

**Metas e sugestões de leitura**
Em Relatórios, crie a meta de livros do ano para cada turma. No histórico do leitor, veja até cinco sugestões do que está na biblioteca agora.

- Quem usa o SGE Diário 2.24.0 pode trazer todas as turmas de uma vez: importe em Leitores a lista que ele gera.
- Procurar por "matemática" não traz mais livros que só têm uma palavra curta no título, como "A Hora da Estrela".

### Computador 1.11.0

**Antes de atualizar, salve uma cópia protegida** em Ajustes.

**Dias sem aula**
Em Ajustes, o prazo que cairia em fim de semana, feriado, Carnaval, Corpus Christi ou nas férias que você cadastrar passa para o próximo dia de aula. Vem desligado, e ligar não muda os prazos já combinados.

**Consulta pelo celular do aluno**
No Acervo, toque em Consulta pelo celular e mostre o QR code. O aluno, no mesmo Wi-Fi, procura o livro e vê se ele está na biblioteca e onde fica. Nenhum nome, turma ou reserva aparece na página.

- No Windows, permita o EducLib em redes privadas quando ele perguntar.
- Algumas redes de escola não deixam um aparelho falar com o outro. Nelas, a página não abre. Teste antes de divulgar.

**Baixa de livro perdido, danificado ou doado**
O exemplar sai da contagem e o motivo fica registrado na tela Baixas, que também gera uma planilha. Se o livro aparecer, toque em Voltou.

**Metas e sugestões de leitura**
Em Relatórios, crie a meta de livros do ano para cada turma. No histórico do leitor, veja até cinco sugestões do que está na biblioteca agora.

- Para sincronizar o calendário, as metas e as baixas, o celular precisa da 17.6.0.
- Quem usa o SGE Diário 2.24.0 pode trazer todas as turmas de uma vez: importe em Leitores a lista que ele gera.
- Procurar por "matemática" não traz mais livros que só têm uma palavra curta no título, como "A Hora da Estrela".

## 17.5.0

**Antes de atualizar, salve uma cópia protegida** em Ajustes › Cópia de segurança. As fotos dos leitores passam a ficar cifradas, e uma versão mais antiga não consegue mais abri-las.

**Inventário em mais de um aparelho**
Duas pessoas podem conferir estantes diferentes, uma no celular e outra no computador, e juntar tudo ao sincronizar. O inventário também vai na cópia de segurança, para continuar em outro aparelho.

- Os dois aparelhos precisam desta versão. No computador é a 1.10.0. Se um deles for mais antigo, o resto sincroniza e o app avisa que o inventário ficou de fora.
- Se os dois contaram o mesmo título, vale a contagem maior.
- Para dividir o trabalho, comece o inventário em um aparelho, sincronize e só então continue nos dois. Se cada um começar o seu, eles não se misturam: cada aparelho fica com o dele.

**Fotos dos leitores cifradas**
As fotos agora ficam protegidas como os outros dados dos alunos. As que já existem são cifradas na primeira abertura, sem você fazer nada.

**Renovar respeita o prazo e a fila**
Livro atrasado, ou que outro leitor está esperando, não pode mais ser renovado. O motivo aparece no lugar do botão Renovar.

- Uma reserva com exemplar na estante não aparece mais como “Aguardando devolução” quando há uma busca aberta no Acervo.

### Computador 1.10.0

**Antes de atualizar, salve uma cópia protegida** em Ajustes. As fotos dos leitores passam a ficar cifradas, e uma versão mais antiga não consegue mais abri-las.

**Inventário em mais de um aparelho**
O inventário agora vai na sincronização com o celular e na cópia de segurança. Comece em um aparelho, sincronize e continue nos dois: cada pessoa confere uma estante. O celular precisa da 17.5.0.

- Se os dois contaram o mesmo título, vale a contagem maior.
- Se cada aparelho começar o seu inventário, eles não se misturam: cada um fica com o dele.

**Fotos dos leitores cifradas**
As fotos que vieram do celular agora ficam cifradas neste computador, como os outros dados dos alunos.

- Uma foto danificada não impede mais de salvar a cópia: ela fica de fora, e o resto é salvo.

**Renovar respeita o prazo e a fila**
Livro atrasado, ou que outro leitor está esperando, não pode mais ser renovado. O motivo aparece no lugar do botão Renovar.

## 17.4.1

**Ainda usa a 17.1 ou uma versão mais antiga?** Antes de atualizar, salve uma cópia em Ajustes › Cópia de segurança. Desde a 17.2 os dados ficam cifrados no aparelho, e não dá para voltar para a 17.1.

**O dia do prazo agora vale inteiro**
Quem pode devolver até o dia 8 tem o dia 8 todo. Antes, o empréstimo contava como atrasado a partir da hora em que tinha sido feito, e o leitor podia ser bloqueado no próprio dia do prazo. As telas, os avisos, os relatórios e o bloqueio agora mostram o mesmo número de dias de atraso.

**Dados dos leitores mais protegidos**
O app guardava um arquivo extra com os dados da biblioteca sem cifra, numa pasta que os outros apps não leem. Esse arquivo não existe mais, e o antigo é apagado na primeira abertura. A biblioteca continua cifrada no aparelho, e nada muda no uso.

- Isso não substitui uma cópia de segurança. Em Ajustes, dá para ligar a cópia semanal com senha.

**Cópias maiores**

- A cópia com fotos parava em 998 fotos. Agora leva até 20 mil.
- O limite dos dados, sem as fotos, passou de 10 MB para 30 MB. Se a biblioteca passar disso, o app avisa na hora de salvar.
- Uma cópia com mais de 998 fotos só abre desta versão em diante. Atualize todos os aparelhos.

### Computador 1.9.0

**Antes de atualizar, salve uma cópia protegida** em Ajustes. Esta versão passa a guardar a biblioteca cifrada neste computador, e depois dela não dá para voltar para a 1.6. Para levar os dados a outro computador, use a cópia protegida: copiar a pasta de dados não leva mais os dados junto.

**Sincronizar com o celular**
Em Ajustes › Sincronizar com o celular, abra a janela e confirme o código de seis dígitos que aparece nas duas telas. Os dois aparelhos precisam estar no mesmo Wi-Fi, e o celular precisa da 17.4.0 ou de uma mais nova para levar as fotos e o que foi apagado. No Windows, o firewall pode perguntar na primeira vez.

- O que foi apagado em um aparelho sai do outro, a menos que tenha sido mudado, emprestado ou reservado nele. Aí fica nos dois.
- Se forem mais de 20 registros de uma vez, o programa pergunta antes de apagar.
- A primeira sincronização só junta os dados, sem apagar nada. Antes dela, salve uma cópia protegida em cada aparelho.

**Virada de ano com histórico em PDF**
Em Ajustes, a Virada de ano junta num PDF só o histórico de leitura de todos os que saem da escola, e só é liberada depois de salvar o arquivo ou de marcar “Virar sem guardar o histórico”. A 13.01 vira 23.01, a 23.01 vira 33.01 e a 33.01 sai da escola.

- A virada não pode ser desfeita. Salve uma cópia protegida antes.
- **Vai repetir a 3ª série?** Antes da virada, passe o aluno para uma turma só dele, como “Repete 33.01”. Na virada, desmarque “Sai da escola” nessa turma e escreva a turma nova. Sem isso, o cadastro dele é apagado.
- Quem repete a 1ª ou a 2ª série também precisa de uma turma separada, senão passa de ano com os outros.
- Depois da virada, acerte as turmas no cadastro de cada professor. Elas não mudam sozinhas.

**Painel do professor**
Em Leitores, o ícone Painel do professor mostra o que cada turma dele está lendo e quem está com atraso, e gera um PDF para entregar.

**Aviso de atraso e reservas**
Em Empréstimos, Avisar atrasados abre o WhatsApp com a mensagem pronta. O Acervo mostra Reservar quando o livro está esgotado, e a fila fica em Empréstimos › Reservas. Quando um livro reservado volta, o programa abre a mensagem para o próximo da fila. Quem envia é você.

**Modo balcão**
Abra em Empréstimos › Modo balcão ou em Ajustes. A tela cheia mostra só Emprestar e Devolver, e a saída pede uma senha de números que você cria.

**Leitor de código USB**
No balcão, o leitor USB lê a carteirinha e os livros em qualquer campo. No cadastro do livro, ler o código no campo ISBN preenche os dados pela internet.

**Leitores**
Importar planilha cadastra os alunos de um arquivo .xlsx ou .csv, com conferência antes. Imprimir carteirinhas deixa escolher a turma. O ícone Histórico de leitura mostra o que cada um leu e gera o PDF.

**Relatório do bimestre e inventário**
Relatórios gera o PDF do bimestre, por turma ou de todas. O inventário conta os exemplares, continua outro dia e também gera PDF. Ele fica só neste computador.

**Ajustes**
Escolha depois de quantos dias de atraso o leitor fica bloqueado, e o tamanho da letra do programa.

**O dia do prazo agora vale inteiro**
Quem pode devolver até o dia 8 tem o dia 8 todo. Antes, o empréstimo contava como atrasado a partir da hora em que tinha sido feito.

**Se o arquivo de dados estragar**
Depois de uma queda de energia, por exemplo, o programa mostra de quando é a última versão que abre e volta a ela com um botão. O arquivo danificado continua guardado na pasta.

**Também mudou**

- O número de um livro excluído não passa mais para um livro novo. Antes, o histórico de leitura podia misturar os dois.
- A cópia protegida leva até 20 mil fotos, e o programa mostra que está trabalhando enquanto salva ou abre uma cópia grande.

## 17.4.0

**Ainda usa a 17.1 ou uma versão mais antiga?** Antes de atualizar, salve uma cópia em Ajustes › Cópia de segurança. Desde a 17.2 os dados ficam cifrados no aparelho, e não dá para voltar para a 17.1.

**Virada de ano com histórico em PDF**
Em Ajustes › Virada de ano, o app agora junta num PDF só o histórico de leitura de todos os que saem da escola, com cada aluno numa folha nova. A virada só é liberada depois de salvar o PDF ou de marcar “Virar sem guardar o histórico”. As turmas do ensino médio já vêm certas: a 13.01 vira 23.01, a 23.01 vira 33.01 e a 33.01 sai da escola.

- A virada não pode ser desfeita. Salve uma cópia de segurança antes.
- **Vai repetir a 3ª série?** A virada vale para a turma inteira. Antes dela, passe o aluno para uma turma só dele, como “Repete 33.01”. Na virada, desmarque “Sai da escola” nessa turma e escreva a turma nova. Sem isso, o cadastro dele é apagado.
- Quem repete a 1ª ou a 2ª série também precisa de uma turma separada, senão passa de ano com os outros.
- Quem sai mas ainda está com livro continua cadastrado.
- Depois da virada, acerte as turmas no cadastro de cada professor. Elas não mudam sozinhas.

**Painel do professor**
Em Leitores, abra a ficha do professor e toque em Painel do professor. Ele mostra o que cada turma está lendo e quem está com atraso, e gera um PDF para entregar. O painel abre aqui, no aparelho da biblioteca: o professor não precisa ter o app.

**Aviso de reserva pelo WhatsApp**
Quando um livro reservado volta, o app diz para quem separar e abre a mensagem pronta para o aluno ou o responsável. Nada é enviado sozinho: quem toca em enviar é você. Para avisar depois, vá em Empréstimos › Reservas. No modo balcão, a tela diz só qual livro separar, e a mensagem espera alguém sair do balcão.

**Sincronização completa com o computador**
Em Ajustes › Sincronizar com o computador, as capas e as fotos dos leitores agora vão junto, e o que foi apagado em um aparelho sai do outro.

- O que foi mudado, emprestado ou reservado no outro aparelho não é apagado: fica nos dois.
- Se forem mais de 20 registros de uma vez, como na virada de ano, o app pergunta antes de apagar.
- A primeira sincronização só junta os dados, sem apagar nada. Antes dela, salve uma cópia de segurança em cada aparelho.
- Atualize todos os aparelhos. No computador é a versão 1.9.0, que sai depois desta. Um aparelho na versão anterior ainda troca os dados, mas traz de volta o que foi apagado e não leva as fotos.

## 17.3.0

**Ainda usa a 17.1 ou uma versão mais antiga?** Antes de atualizar, salve uma cópia em Ajustes › Cópia de segurança. Desde a 17.2 os dados ficam cifrados no aparelho, e não dá para voltar para a 17.1. Quem já está na 17.2 já passou por essa mudança. A 17.2 também trouxe a sincronização com o computador, o aviso de atraso pelo WhatsApp e as reservas com fila.

**Modo balcão**
Uma tela cheia só com Emprestar e Devolver, para um aluno monitor atender. Abra em Ajustes › Modo balcão. Para sair, o app pede a digital, o rosto ou o PIN do aparelho.

- Se o aparelho não tem PIN, qualquer pessoa consegue sair.
- O modo prende o EducLib, não o aparelho: os outros aplicativos continuam acessíveis.

**Carteirinha com QR code**
No balcão, a câmera lê a carteirinha e os livros um atrás do outro, e avisa na hora se o leitor está bloqueado. Em Leitores › Imprimir carteirinhas, escolha a turma e imprima ou envie as folhas em PDF.

**Cadastro pelo código de barras**
No cadastro do livro, toque em Ler código de barras. O app busca na internet o título, o autor, a capa e os outros dados. Sem internet ou sem resultado, o ISBN fica no campo e você completa à mão.

**Importar alunos de uma planilha**
Em Leitores, o botão de importar abre uma planilha .xlsx ou .csv. Você confere as colunas e a lista antes de cadastrar, e quem já está cadastrado fica de fora.

**Inventário anual**
O inventário agora conta os exemplares e fica guardado para continuar outro dia. No fim, mostra o que faltou e gera o resultado em PDF. Ele fica só neste aparelho: não vai na sincronização nem na cópia de segurança.

**Relatório do bimestre**
Em Ajustes › Relatórios, gere o PDF do bimestre com o resumo de todas as turmas ou a lista de uma turma. As datas dos bimestres podem ser acertadas ali mesmo.

**Histórico de leitura**
A ficha do leitor mostra tudo o que ele já leu, por ano, e gera um PDF para o boletim ou o portfólio.

**Antes da virada de ano, gere o PDF de quem vai sair da escola.** A virada apaga o cadastro dessas pessoas e tira o nome delas do histórico.

**Bloqueio por atraso**
Em Ajustes › Prazos, limite e bloqueio, escolha depois de quantos dias de atraso o leitor fica sem pegar livro nem reservar, ou desligue. Se você não mexer, continua como antes: bloqueia já no primeiro dia.

**Letra maior**
Em Ajustes › Tema, o Tamanho da letra vai de Normal a Enorme e vale para o app inteiro. Os textos também ficaram mais legíveis no modo escuro.

### Computador 1.8.0

**Antes de atualizar, salve uma cópia protegida** em Ajustes. Esta versão passa a guardar a biblioteca cifrada neste computador, e depois dela não dá para voltar para a 1.6. Para levar os dados a outro computador, use a cópia protegida: copiar a pasta de dados não leva mais os dados junto.

**Sincronizar com o celular**
Em Ajustes › Sincronizar com o celular, abra a janela e confirme o código de seis dígitos que aparece nas duas telas. Os dois aparelhos precisam estar no mesmo Wi-Fi. No Windows, o firewall pode perguntar na primeira vez.

**Aviso de atraso e reservas**
Em Empréstimos, Avisar atrasados abre o WhatsApp com a mensagem pronta. O Acervo mostra Reservar quando o livro está esgotado, e a fila fica em Empréstimos › Reservas.

**Modo balcão**
Abra em Empréstimos › Modo balcão ou em Ajustes. A tela cheia mostra só Emprestar e Devolver, e a saída pede uma senha de números que você cria.

**Leitor de código USB**
No balcão, o leitor USB lê a carteirinha e os livros em qualquer campo. No cadastro do livro, ler o código no campo ISBN preenche os dados pela internet.

**Leitores**
Importar planilha cadastra os alunos de um arquivo .xlsx ou .csv, com conferência antes. Imprimir carteirinhas deixa escolher a turma. O ícone Histórico de leitura mostra o que cada um leu e gera o PDF. Gere o PDF de quem vai sair da escola antes da virada de ano, que tira o nome dessas pessoas do histórico.

**Relatório do bimestre e inventário**
Relatórios gera o PDF do bimestre, por turma ou de todas. O inventário conta os exemplares, continua outro dia e também gera PDF. Ele fica só neste computador.

**Ajustes**
Escolha depois de quantos dias de atraso o leitor fica bloqueado, e o tamanho da letra do programa.

## 17.2.0

**Antes de atualizar, salve uma cópia** em Ajustes › Cópia de segurança. Esta versão passa a guardar os dados cifrados no aparelho, e depois dela não dá para voltar para a 17.1.

**Sincronizar com o computador**
Em Ajustes › Sincronizar com o computador, o celular acha o EducLib do computador no Wi-Fi da escola e os dois juntam os dados, sem internet e sem nuvem. Na primeira vez, as duas telas mostram o mesmo código de seis dígitos para você confirmar.

- Nada é apagado na junção: vale a edição mais recente.
- Um cadastro apagado em só um dos aparelhos volta na próxima sincronização.
- As fotos não vão junto.

**Aviso de atraso pelo WhatsApp**
Cada empréstimo atrasado tem o botão Avisar sobre o atraso, e o filtro Atrasados tem Avisar atrasados. A mensagem já vem escrita com todos os livros atrasados do leitor, para o aluno ou para o responsável. O app só abre o WhatsApp com o texto, e quem envia é você.

**Reservas com fila**
O livro devolvido vai para quem está na frente da fila: primeiro as reservas aprovadas, depois as que esperam, por ordem de chegada. Um leitor não entra duas vezes na fila do mesmo livro, e a posição na fila aparece no cartão e no detalhe do livro.

**Dados protegidos**
Nomes, turmas, telefones e empréstimos ficam cifrados no aparelho. Os dados que já existem são cifrados sozinhos na primeira abertura, sem perda. A cópia protegida e o JSON exportado continuam iguais.

**Novidades ao atualizar**
Depois de cada atualização, o EducLib mostra uma vez o que mudou. Para ver de novo, toque em Ajustes › Novidades desta versão.

**Por dentro**
O APK ficou menor e mais difícil de copiar, e as bibliotecas do app, como a do bloqueio com a digital, passaram para versões estáveis.

### Computador 1.7.0

**Sincronizar com o celular**
Em Ajustes › Sincronizar com o celular, abra a janela e confirme o código de seis dígitos que aparece nas duas telas. O computador só fica à espera enquanto a janela está aberta. No Windows, o firewall pode perguntar na primeira vez.

**Aviso de atraso pelo WhatsApp**
Avisar, nas linhas atrasadas, e Avisar atrasados, no cabeçalho, abrem o WhatsApp com a mensagem pronta ou copiam o texto.

**Reservas**
O Acervo mostra Reservar quando o livro está esgotado, e Empréstimos › Reservas permite aprovar, rejeitar, emprestar e cancelar.

**Dados protegidos**
A biblioteca e as cópias diárias ficam cifradas neste computador. Para levar os dados a outro computador, use a cópia protegida: copiar a pasta de dados não leva mais os dados junto.

**Novidades ao atualizar**
O computador também mostra o que mudou na primeira abertura depois de instalar uma versão nova. Para ver de novo, use Ajustes › Atualização › Ver novidades.

## 17.1.1

**Por dentro**
Os testes e a publicação das versões ficaram mais seguros. Nada muda no uso do app.

## 17.1.0

**Antes de atualizar, salve uma cópia** em Ajustes › Cópia de segurança. Esta versão acrescenta campos ao banco de dados.

**Importar sem perder nada**
Ao importar uma cópia, o EducLib agora junta os dados dela com os do aparelho. Antes de gravar, mostra o que entra, o que muda e o que está diferente nos dois lados. Substituir tudo continua disponível, como uma escolha à parte.

- Uma devolução registrada nunca é desfeita.
- Alunos com o mesmo nome continuam separados quando a matrícula é diferente.
- Um cadastro apagado em só um dos aparelhos volta ao juntar.

**Fotos que sumiram**
Uma foto perdida não impede mais a cópia de segurança. O app avisa quais faltam e salva o resto, também na cópia semanal.

**Abre direto no Acervo**
A tela de introdução saiu do Android. A câmera só é pedida quando você toca em Escanear.

### Computador 1.6.0

Também junta cópias, inclusive as protegidas feitas no Android, com as fotos.

## 17.0.0

**Antes de atualizar, salve uma cópia** em Ajustes › Cópia de segurança. Esta versão muda o modo como os empréstimos são guardados.

**Alunos com o mesmo nome**
Cada empréstimo agora aponta para o cadastro do aluno, não para o nome. O atraso de um não bloqueia mais o outro. Os registros antigos são ligados sozinhos; se houver dúvida, o app não adivinha.

**Desfazer**
Excluiu ou devolveu por engano? Toque em Desfazer.

**Em Ajustes**
- **Relatórios:** por turma, livros mais lidos e quem mais leu.
- **Inventário:** confira uma estante lendo os códigos com a câmera ou um leitor USB.
- **Virada de ano:** passa as turmas e apaga os dados de quem saiu. Não dá para desfazer.
- **Limite de livros por aluno:** opcional, começa desligado.
- **Cópia semanal com senha**, só no Android.

**Visual**
Liquid Glass e Material Expressive em mais telas.

### Computador 1.5.0

Os mesmos temas do Android, modo escuro, busca de livros com capa e cópia com senha. A cópia protegida feita no Android também abre no computador.
