# RotasMobile (app Rotas)

App Android (Kotlin, Jetpack Compose, Room). O que ficou para depois está em `PENDENCIAS.md`.

## Antes de qualquer tarefa: versão do Open Design

Este projeto usa o Open Design. A versão em uso está em `OPEN-DESIGN-VERSAO` e a cópia fica em `opendesign/` (módulo `:opendesign`). Nunca edite essa cópia.

No início de qualquer tarefa, antes do que foi pedido:

1. Atualize o clone (`git -C ~/Projetos/OpenDesign pull --ff-only`, se houver rede) e compare o `OPEN-DESIGN-VERSAO` com `~/Projetos/OpenDesign/VERSION`.
2. Se a do projeto for mais antiga, leia o `CHANGELOG.md` do OpenDesign de todas as versões depois dela, reinstale a cópia (na raiz do OpenDesign: `python3 ferramentas/instalar.py android ../RotasMobile/opendesign`), faça o que a seção "Nos projetos" de cada versão pede (da mais antiga para a mais nova), confira o build e os testes e grave a versão nova no `OPEN-DESIGN-VERSAO`.
3. Só depois siga com a tarefa pedida, e conte na resposta que o Open Design foi atualizado.

## Estrutura

- `nucleo/`: lógica pura em Kotlin/JVM (leitura do OpenStreetMap, grafo, endereços, Dijkstra, Held-Karp, divisão em carros), com testes: `./gradlew :nucleo:test`.
- `app/`: o app Android (telas, mapa desenhado no Canvas, Room).
- Preparo da cidade: `Preparador.kt` (um por processo, fora das telas) baixa e monta; `ServicoPreparo.kt` só mantém o app vivo e mostra a notificação. Nos testes, troque `Preparador.baixar` para não usar a internet.
- Servidores do mapa: `rede/Rede.kt` (`SERVIDORES`), o principal e a reserva, com as políticas de uso de cada um. Uma consulta por cidade, com User-Agent que identifica o app.
- Banco: versão 3. Toda mudança de tabela precisa de migração em `dados/Banco.kt` e de caso novo no `MigracaoTest`. O backup está na versão 2, e os da versão 1 precisam continuar abrindo (`BackupTest`).
- Testes de tela sem emulador (Robolectric): `./gradlew :app:testDebugUnitTest`; com `-Pfotos=/pasta`, grava uma imagem de cada tela.
- Medição com uma cidade real: `./gradlew :nucleo:test --tests '*CidadeRealTest*' -Drotas.cidade=/arquivo.json [-Drotas.saida=/arquivo.rotas]`.
- Notas da versão: `notas/vX.Y.Z.md`, usadas no texto do release.
- Release: enviar uma tag `vX.Y.Z` gera o APK assinado no GitHub Actions (`.github/workflows/release.yml`). Suba `versionCode` e `versionName` em `app/build.gradle.kts` antes.
- Chave de assinatura (temporária, fase de testes): `~/ChavesApps/RotasMobile/`, nunca no repositório.
