# Privacidade do EducLib

O EducLib não pede conta e não tem nuvem. Livros, leitores, empréstimos e fotos ficam
cifrados no próprio aparelho (banco SQLCipher, chave protegida pelo Android Keystore no
celular/tablet). Nada é enviado para servidor do desenvolvedor — não existe um.

## O que sai do aparelho

- **Buscar dados e capas de livros** na internet: vai o título, o autor ou o ISBN
  procurado. Nome, turma, telefone e foto de aluno nunca vão nessas buscas.
  Depois de importar uma planilha, a busca do título e do autor pelo ISBN começa sozinha e,
  no Wi-Fi, a das capas também; dá para parar.
- **Procurar o resumo de um livro** no Google Livros: acontece sozinho quando você abre a
  ficha de um livro que ainda não tem resumo. Vão só o título e o autor. Dá para desligar em
  Ajustes → Biblioteca → Buscar resumos na internet (no computador, direto em Ajustes).
- **Procurar versão nova** no GitHub, só na versão instalada fora da Play Store.
  Na versão da Play Store, quem atualiza é a loja.
- **Sincronizar com o computador** e a **consulta pelo celular**: direto pelo Wi-Fi da
  escola, sem internet. A consulta mostra só livros — nenhum nome, turma ou reserva.
- **O que você mesmo compartilhar**: cópias de segurança, relatórios em PDF/CSV,
  diagnóstico, relato de problema e mensagens (por exemplo, o aviso de atraso no
  WhatsApp, que quem envia é você).
- **A carteirinha que você enviar**: a imagem leva nome, foto, turma e matrícula, nunca o
  telefone. O EducLib não fala com a Carteira do Google nem com a Samsung Wallet. Se a
  pessoa guardar a imagem numa delas, no próprio celular, vale a política daquela empresa.

## Alunos e leitores

Nomes, turmas, telefones e fotos nunca vão para buscas na internet, para o diagnóstico
nem para o relato de problema: o diagnóstico leva só versão, aparelho, tema e contagens.

As cópias de segurança sem senha (`.json` e `.zip`) levam os dados dos leitores:
guarde-as em local privado. A cópia protegida só abre com a senha que você criar, e
ninguém consegue recuperá-la.

## Proteções no aparelho

- Bloqueio opcional com digital, rosto ou PIN do próprio Android (o EducLib não guarda
  senha nem biometria).
- Privacidade na tela opcional: esconde o conteúdo da lista de apps recentes e bloqueia
  captura de tela.
- Modo balcão: o monitor vê só empréstimo e devolução.

## Permissões

Câmera (ler códigos e medir estantes), notificações (lembrete diário, se ligado),
rede local/dispositivos próximos (sincronizar e consulta pelo Wi-Fi) e, só fora da
Play Store, instalar a atualização baixada do GitHub depois da sua confirmação.
Cada uma é pedida na hora de usar e explicada em Ajustes → Segurança e dados → Permissões.

## Apagar tudo

Desinstalar o app apaga os dados deste aparelho. Antes, salve uma cópia protegida se
quiser levar a biblioteca para outro aparelho.

## Contato

Problemas e dúvidas: https://github.com/nabikendo/EducLib/issues — sem colocar dados
de alunos. Código-fonte e licenças: https://github.com/nabikendo/EducLib (GPL-3.0 ou
posterior; bibliotecas de terceiros mantêm as próprias licenças, listadas no app em
Ajustes → Sobre → Sobre o EducLib).
