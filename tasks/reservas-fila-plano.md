# Plano: reservas com fila

> Concluído: fatias 1 a 4 nos PRs #31 a #36; ordem da fila, recusa de reserva repetida, promoção atômica no Android e a fatia 5 (tela de reservas no computador) no PR seguinte. Detalhes em `tasks/todo.md`.

Estado atual (verificado em main):
- `ReservationEntity` tem só `bookId`, `bookTitle`, `borrowerName`, `borrowerClass`, `requestDate`. Não há status.
- `LibraryRepository.createReservation` cria a reserva; `deleteReservationById` remove.
- `LibraryViewModel.promoteReservationToLoan` cria o empréstimo com `createLoan` e apaga a reserva ao dar certo.
- A fila é implícita: ordem por `requestDate`. Não há aprovação nem rejeição.
- Na tela, a fila aparece no detalhe do livro (`Fila de Espera`) e no cartão de reserva.

Objetivo: aprovar, rejeitar e promover, sem quebrar o backup JSON v2.

## Fatias (um PR draft por fatia)

1. **Testes de caracterização** da fila atual: ordem por `requestDate`, promoção que apaga a reserva, promoção recusada para leitor bloqueado (usa `LoanOutcome`, PR #29).
2. **Modelo**: campo `status` em `ReservationEntity` (`WAITING`, `APPROVED`, `REJECTED`), default `WAITING`. Migração Room com default, para reservas antigas. Backup v2 aceita reservas sem o campo (default `WAITING`).
3. **Regras puras** em `shared/`: próxima reserva elegível é a primeira `WAITING` com `requestDate` mais antigo; reserva só é promovida se houver exemplar disponível e o leitor não estiver bloqueado.
4. **Ações na UI**: aprovar (reserva aguarda retirada), rejeitar (com motivo opcional), promover a empréstimo. Mensagens específicas para cada recusa.
5. **Desktop**: mesmas regras no `LibraryStore`, com teste JVM.

## Restrições
- Offline-first, sem envio de dados pessoais.
- Mudança de modelo exige migração Room e backup JSON v2 compatível entre Android e desktop.
- applicationId e keystore não mudam neste trabalho.

## Decisões em aberto (Felipe)
- Reserva aprovada expira após quantos dias sem retirada? Adotado: sem expiração nesta fase (padrão mais simples e reversível; pode ser adicionado depois).
- Rejeição exige motivo? Adotado: não, sem motivo (padrão mais simples; campo pode ser acrescentado depois).
