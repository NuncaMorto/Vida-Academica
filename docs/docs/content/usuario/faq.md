# Perguntas Frequentes (FAQ)

## Sobre o Projeto e Requisitos

### O Vida Acadêmica é um aplicativo oficial da UFOP?
**Não.** O Vida Acadêmica é um projeto independente e de código aberto sob licença **GNU GPLv3**, criado por estudantes e **sem qualquer vínculo oficial, endosso ou afiliação com a Universidade Federal de Ouro Preto (UFOP)**. Ele não solicita seu login ou senha do Minha UFOP.

### Quais dispositivos são compatíveis?
- **Android:** smartphones e tablets com **Android 8.0 (API 26) ou superior**.
- **iOS:** o código-fonte em SwiftUI (`ios-app/`) acompanha as funcionalidades do Android, com distribuição oficial na App Store / `.ipa` prevista para o lançamento estável `v1.0.0`. Acompanhe os lançamentos em [github.com/NuncaMorto/Vida-Academica/releases](https://github.com/NuncaMorto/Vida-Academica/releases).

### O aplicativo precisa de internet para funcionar?
**Não.** Toda a rotina diária — agenda, contagem regressiva, widgets, controle de faltas, avaliações, CRE, matriz dos 54 cursos, Grade Dinâmica, mapa 2D indoor com salas livres e horários de ônibus — funciona **100% offline**. A internet só é usada quando você decide buscar atualizações do app, atualizar horários de ônibus ou enviar um feedback.

---

## Instalação e Atualizações

### Como atualizar o aplicativo sem perder meus dados?
Você pode atualizar de duas formas seguras, mantendo todas as suas disciplinas, faltas, notas e configurações intactas:

1. **Pelo atualizador interno:** o próprio app verifica novas versões no GitHub Releases (ou manualmente em **Perfil → Configurações → Atualizações**), valida o **SHA-256** e abre o instalador do Android por cima da versão atual.
2. **Instalando um novo APK manualmente (ou via `adb install -r`):** basta instalar o novo `.apk` sem desinstalar o aplicativo anterior.

> [!TIP]
> Como boa prática antes de qualquer atualização grande ou troca de celular, crie um backup em **Perfil → Configurações → Segurança & Privacidade → Exportar backup criptografado (`.ufopbackup`)**.

---

## Importação de PDFs (Minha UFOP e Moodle)

### Meu Atestado de Matrícula ou Histórico Escolar em PDF não foi reconhecido. O que fazer?
Verifique os seguintes pontos:

- **Use o PDF digital original:** baixe o arquivo diretamente no portal **Minha UFOP** (opção de gerar/salvar PDF). Fotos do documento, capturas de tela convertidas em PDF ou arquivos escaneados não possuem camada de texto pesquisável.
- **Confirme o tipo de documento no botão certo:** o botão de **Atestado de Matrícula** lê comprovantes de matrícula do semestre atual; o **Histórico Escolar** fica em **Perfil → Métricas & CRE**; e os **Planos de Ensino** são importados por disciplina (ou na Etapa 2 do onboarding).
- **Alternativa manual:** caso algum PDF antigo tenha formatação atípica, você pode selecionar seu curso manualmente entre os 54 cursos do catálogo e cadastrar as disciplinas e horários na aba **Disciplinas**.

### Por que o Plano de Ensino foi recusado em uma disciplina?
Ao anexar um Plano de Ensino em PDF, o leitor confere se o código ou o nome do documento corresponde à disciplina selecionada. Isso evita que as provas de uma matéria sejam importadas por engano dentro de outra. Certifique-se de que o PDF escolhido pertence à mesma disciplina.

### Entrei na UFOP antes de 2026/1. Como fica minha matriz curricular?
O catálogo integrado traz a matriz vigente da UFOP (`2026/2`). Se você ingressou antes de `2026/1` e possui equivalências ou cargas horárias diferentes, o aplicativo sinaliza essa condição na **Matriz Curricular** e permite importar seu **Histórico Escolar (PDF)** para calcular o CRE e contabilizar suas horas cursadas com precisão.

---

## Faltas, Mapas e Ônibus

### Como funciona o cálculo do limite de 25% de faltas?
Na UFOP, 1 hora-aula tem **50 minutos** e a aprovação exige no mínimo **75% de frequência** (máximo de **25% de faltas**). A conta é:

- **30h** (36 aulas) → **9 faltas** permitidas
- **60h** (72 aulas) → **18 faltas** permitidas
- **90h** (108 aulas) → **27 faltas** permitidas

Aulas marcadas como **Aula Cancelada** contam **0 faltas**, e o aplicativo exibe alerta de risco quando você atinge **75% ou mais** do limite da disciplina.

### Como os mapas 2D offline e os horários de ônibus são atualizados?
- **Mapa 2D indoor e alocação de salas:** os dados vetoriais, plantas por andar e ocupação de salas dos campi de **Ouro Preto**, **Mariana** e **João Monlevade** são empacotados diretamente dentro do aplicativo. Eles são atualizados automaticamente sempre que você instala uma nova versão do app.
- **Horários de ônibus:** o catálogo de linhas urbanas (Ouro Preto) e intermunicipais (Ouro Preto ↔ Mariana) já vem embarcado para uso offline e também possui um botão de atualização dentro da tela de horários caso você queira buscar ajustes recentes quando estiver conectado.

---

## Bugs e Contribuições

### Encontrei um erro em uma sala, linha de ônibus, matriz de curso ou tela do app. Como reportar?
Você tem dois canais:

1. **Direto no aplicativo:** acesse **Perfil → Configurações → Enviar Feedback**, selecione **Bug / Erro**, descreva o problema (informando campus/curso/disciplina) e anexe até 3 prints de tela.
2. **No GitHub:** abra uma *Issue* em [github.com/NuncaMorto/Vida-Academica/issues](https://github.com/NuncaMorto/Vida-Academica/issues).

### Quero contribuir com código, mapas ou correções de dados. Por onde começo?
Confira o guia técnico de contribuição em [Contribuindo e Fluxo de Release](../dev/contribuindo.md) e a visão geral em [Arquitetura do Projeto](../dev/arquitetura.md).
