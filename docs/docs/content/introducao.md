# Introdução ao Vida Acadêmica

> [!NOTE]
> **Projeto Independente:** O **Vida Acadêmica** é um aplicativo independente e de código aberto (**GNU GPLv3**), desenvolvido por estudantes e **sem qualquer vínculo oficial, endosso ou afiliação com a Universidade Federal de Ouro Preto (UFOP)**.

O **Vida Acadêmica** é um organizador universitário **100% offline-first** criado para a rotina dos campi da UFOP em **Ouro Preto** (Morro do Cruzeiro), **Mariana** (ICHS) e **João Monlevade** (ICEA). Todas as suas disciplinas, horários, faltas, avaliações, histórico escolar e mapas funcionam diretamente no aparelho, sem exigir login institucional nem conexão constante com a internet.

---

## O que o aplicativo resolve no dia a dia

- **Agenda do dia e Widgets:** visualize a próxima aula, sala, contagem regressiva e prazos pendentes direto na tela do celular (`4×2` e `2×2`).
- **Controle de faltas (regra dos 25%):** acompanhe o limite permitido por disciplina, registre presença, falta ou aula cancelada em poucos toques e receba alertas ao se aproximar do limite.
- **Importação rápida via PDF:** configure seu semestre importando o **Atestado de Matrícula**, o **Histórico Escolar** e os **Planos de Ensino** diretamente do Minha UFOP ou Moodle — com leitura local e exclusão imediata de arquivos temporários.
- **Planejamento curricular completo:** consulte a **Matriz Curricular dos 54 cursos da UFOP**, acompanhe pré-requisitos na **Grade Dinâmica**, calcule seu **CRE** e compare sua **Grade Semanal** com colegas por **QR Code** ou arquivo `.ufopgrade`.
- **Mapa 2D indoor e ônibus offline:** encontre prédios, salas livres por horário e linhas de ônibus (urbanas de Ouro Preto e intermunicipais Ouro Preto ↔ Mariana) mesmo sem sinal de internet.
- **Privacidade por padrão:** zero telemetria em segundo plano, banco local SQLite em Rust (`campus_core`), criptografia no dispositivo, bloqueio opcional por senha/biometria e backup portátil protegido por senha (`.ufopbackup`).

---

## Navegação da Documentação

Escolha o guia adequado para o que você procura:

### Guia do Usuário

| Documento | Conteúdo |
| :--- | :--- |
| [Instalação e Atualizações](usuario/instalacao.md) | Como baixar e verificar o APK Android (SHA-256), habilitar apps desconhecidos, atualizar sem perder dados, instalar via ADB e acompanhar o status do iOS. |
| [Primeiros Passos](usuario/primeiros-passos.md) | Configuração inicial em 3 etapas: seleção entre os 54 cursos e campi da UFOP, importação de PDFs (Atestado, Histórico e Planos de Ensino) e organização do semestre. |
| [Recursos e Funcionalidades](usuario/recursos.md) | Guia detalhado de Agenda, Widgets `4×2`/`2×2`, controle de 25% de faltas, avaliações e CRE, Grade Dinâmica, Grade Semanal, Mapa 2D offline, ônibus e acessibilidade. |
| [Privacidade, Segurança e Backup](usuario/privacidade-e-backup.md) | Armazenamento local offline-first, criptografia no aparelho, bloqueio por senha/digital, backup `.ufopbackup`, compartilhamento `.ufopgrade`/QR Code e envio opcional de feedback. |
| [Perguntas Frequentes (FAQ)](usuario/faq.md) | Respostas rápidas sobre independência do projeto, requisitos do Android, solução de problemas com PDFs, cálculo de faltas e atualização de mapas e horários de ônibus. |

### Documentação Técnica

| Documento | Conteúdo |
| :--- | :--- |
| [Arquitetura do Projeto](dev/arquitetura.md) | Visão geral do monorepo, núcleo compartilhado em Rust + UniFFI, clientes nativos Android/iOS, os 4 pilares e paridade entre plataformas. |
| [Núcleo Rust e UniFFI](dev/rust-e-uniffi.md) | Crate `campus_core`, migrações SQLite (`001`–`005`), módulos de domínio, APIs `CampusEngine` / `MapEngine` e sincronização de bindings. |
| [Clientes Android e iOS](dev/android-e-ios.md) | Estrutura em Jetpack Compose / Material 3 e SwiftUI, build local, variáveis de ambiente, testes e armadilhas conhecidas de interface. |
| [Pipeline de Mapa 2D e Dados](dev/mapa-e-dados.md) | Assets GeoJSON e plantas indoor, catálogo curricular em JSON, alocação de salas e atualização dos horários de ônibus. |
| [Contribuindo e Fluxo de Release](dev/contribuindo.md) | Fluxo de branches (`develop` e `main`), versionamento, notas de release, higiene pré-commit e matriz de verificação. |

---

## Links Oficiais

- **Página de Downloads:** [nuncamorto.github.io/Vida-Academica](https://nuncamorto.github.io/Vida-Academica/)
- **Lançamentos (Releases) no GitHub:** [github.com/NuncaMorto/Vida-Academica/releases](https://github.com/NuncaMorto/Vida-Academica/releases)
- **Código-fonte e Licença GPLv3:** [github.com/NuncaMorto/Vida-Academica](https://github.com/NuncaMorto/Vida-Academica)
