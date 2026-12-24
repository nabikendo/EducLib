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
