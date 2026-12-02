# Recursos e Funcionalidades

O **Vida Acadêmica** organiza sua rotina universitária em **5 abas principais** (**Agenda**, **Disciplinas**, **Atividades**, **Perfil** e **Mapa**), complementadas por widgets na tela inicial, Grade Horária Semanal e Grade Dinâmica.

---

## Agenda do Dia e Widgets

### Aba Agenda

A tela inicial do aplicativo mostra exatamente o que importa hoje:

- **Cartão de resumo e contagem regressiva:** exibe quantas aulas você tem no dia, o tempo restante para a próxima aula (ou indicação de aula em andamento) e a localização resumida (prédio e sala), além da cidade e temperatura do campus ativo.
- **Navegação por dias e calendário mensal:** alterne rapidamente entre os dias da semana pelas pílulas superiores ou expanda o calendário mensal para planejar datas futuras.
- **Linha do tempo unificada:** reúne aulas do dia e compromissos extras em ordem cronológica, com atalho direto para abrir a localização da aula no **Mapa 2D**.

### Widgets na Tela Inicial (`4×2` e `2×2`)

Disponíveis no **Android** e no **iOS** (WidgetKit), os widgets mantêm você informado no corredor sem precisar abrir o app:

| Formato | Informações exibidas |
| :--- | :--- |
| **Widget Padrão (`4×2`)** | Dia da semana, contagem regressiva para a próxima aula, sala em destaque, aula seguinte, quantidade de aulas restantes e próximo prazo pendente. |
| **Widget Compacto (`2×2`)** | Horário, sala resumida, badge de contagem regressiva e acesso rápido com um toque para a Agenda ou Atividades. |

- Os widgets se adaptam automaticamente ao **Modo Claro/Escuro** e às **9 paletas tonais** configuradas no aplicativo.
- No Android, mantenha pressionado um espaço vazio na tela inicial, toque em **Widgets**, procure por **Vida Acadêmica** e escolha o tamanho `4×2` ou `2×2`.

---

## Controle de Faltas (Limite de 25%)

Na UFOP, cada hora-aula equivale a **50 minutos** e a aprovação exige frequência mínima de **75%** (ou seja, limite máximo de **25% de faltas**). O núcleo em Rust calcula esse limite automaticamente a partir da carga horária da disciplina:

```text
Máximo de faltas = (Carga horária × 3) ÷ 10
```

| Carga horária | Total de aulas (50 min) | Limite de faltas (25%) |
| :--- | :--- | :--- |
| **30 horas** | 36 aulas | **9 faltas** |
| **60 horas** | 72 aulas | **18 faltas** |
| **90 horas** | 108 aulas | **27 faltas** |

### Check-in em 1 Toque e Aula Cancelada

Ao tocar em qualquer aula na aba **Agenda** (ou usar as ações rápidas das notificações locais no Android), você escolhe entre três marcações:

1. **Presente (`ATTENDING`):** registra comparecimento sem somar faltas.
2. **Falta (`ABSENT`):** contabiliza o peso daquela sessão de aula no total de faltas da disciplina.
3. **Aula Cancelada (`CANCELLED`):** **não soma falta (+0)** e registra o cancelamento separadamente.

### Acompanhamento e Alertas na Aba Disciplinas

- **Barras de progresso visuais:** evoluem de **verde** → **amarelo** → **vermelho** conforme você se aproxima do limite, exibindo alerta de risco ao atingir **75% ou mais** do teto permitido.
- **Histórico de marcações:** ao abrir uma disciplina, veja a lista cronológica de todas as faltas (`Falta (+N)`) e aulas canceladas (`Cancelada · 0 faltas`).
- **Anotações e lembretes:** salve anotações de estudo por matéria, filtre por departamento ou busque rapidamente por nome e professor.
- **Notificações locais offline:** configure lembretes antes das aulas, resumo matinal, cartão ao vivo e alertas de prazos em **Perfil → Configurações → Notificações** (executados localmente via sistema operacional, sem servidor externo).

---

## Atividades, Avaliações e CRE

### Central de Atividades

A aba **Atividades** reúne todas as suas **provas, trabalhos, seminários e compromissos extras**:

- Crie avaliações vinculadas a uma disciplina ou importe-as automaticamente dos **Planos de Ensino (PDF)**.
- Filtre por pendência, conclua atividades com um toque e visualize badges de data para não perder prazos.

### Métricas, Histórico Escolar e CRE

Em **Perfil → Métricas & CRE**:

- Visualize o total de faltas no semestre atual e as matérias em situação de atenção.
- Ao importar seu **Histórico Escolar (PDF)**, acompanhe seu **CRE (Coeficiente de Rendimento)** global e por semestre, consulte disciplinas já cursadas e utilize o **simulador de notas** para estimar o impacto do período atual.

---

## Matriz Curricular (54 Cursos) e Grade Dinâmica

### Matriz Curricular Oficial UFOP

Acessível pelo **Perfil**, o catálogo integrado reúne as matrizes de **54 cursos da UFOP** nos campi de Ouro Preto, Mariana e João Monlevade:

- Consulte disciplinas obrigatórias e eletivas organizadas por período, carga horária e código.
- Alunos que ingressaram antes de `2026/1` recebem um aviso claro sobre possíveis diferenças de equivalência e podem importar seu Histórico Escolar (PDF) para acompanhar horas cursadas com precisão.

### Grade Dinâmica (Pré-requisitos e Progresso)

A **Grade Dinâmica** transforma a matriz do seu curso em um fluxograma interativo:

- Veja de forma visual quais disciplinas estão **concluídas**, **em curso**, **liberadas para matrícula** ou **bloqueadas por pré-requisitos/co-requisitos**.
- Toque em qualquer disciplina para inspecionar seus pré-requisitos, desbloquear dependências ao marcar matérias como concluídas e acompanhar sua porcentagem geral de integralização do curso.

---

## Grade Horária Semanal

Abra a **Grade Horária** pelo cabeçalho da aba **Disciplinas** (ou pelo Perfil) para ter uma visão panorâmica de **segunda a sábado**:

- **Matriz visual completa:** visualize todas as faixas de horário e salas lado a lado, com detecção automática de conflitos ao adicionar novos horários.
- **Modelos e restauração:** teste modelos pré-carregados ou restaure a grade padrão quando quiser recomeçar.
- **Compartilhamento e comparação:** exporte sua grade via **QR Code** ou arquivo `.ufopgrade` e importe a grade de colegas para comparar **horários livres em comum** e **aulas compartilhadas**.

---

## Mapa 2D Offline e Horários de Ônibus

### Mapa 2D Indoor (100% Offline)

A aba **Mapa** funciona inteiramente sem internet para os três campi da UFOP:

- **Ouro Preto** (Morro do Cruzeiro), **Mariana** (ICHS) e **João Monlevade** (ICEA).
- **Plantas internas e seletor de andares:** alterne entre pavimentos (`T`, `1`, `2`, etc.) para localizar salas específicas dentro dos blocos e institutos.
- **Busca e filtros de pontos de interesse:** pesquise prédios, salas, restaurantes universitários, bibliotecas, banheiros, pontos de ônibus e entradas.
- **Salas livres por horário:** ative a consulta de ocupação para verificar quais salas estão livres ou ocupadas em determinado dia e faixa de horário.

### Horários de Ônibus UFOP

Dentro da própria aba **Mapa**, toque no ícone de **Ônibus** para consultar:

- Linhas urbanas de **Ouro Preto** e linhas intermunicipais **Ouro Preto ↔ Mariana**.
- Horários separados por **Seg–Sex**, **Sábado** e **Domingo**, com estimativa de paradas, próxima saída destacada e opção de marcar **linhas favoritas**.
- Dados embarcados para uso offline (com botão opcional para atualizar os horários quando houver conexão).

---

## Personalização e Acessibilidade

Em **Perfil → Configurações → Aparência, Segurança & Acessibilidade**, adapte o aplicativo ao seu conforto visual e motor:

### Aparência e 9 Paletas Tonais

- Alterne entre **Modo Claro** e **Modo Escuro**.
- Escolha entre **9 paletas tonais** aplicadas ao app inteiro e aos widgets:
  - **Mata** (verde) · **Vinho** (padrão) · **Terracota** (laranja) · **Ametista** (roxo) · **Ouro Velho** (amarelo) · **Mineral** (ciano) · **Cacau** (marrom) · **Rubi** (rosa) · **Cobalto** (azul).
- Personalize também o estilo do indicador de frequência nas disciplinas.

### Acessibilidade Completa

- **Perfil rápido para Leitor de Tela (TalkBack):** ativa em 1 toque descrições semânticas expandidas, áreas de toque de `56dp` e redução de animações.
- **Tamanho de Texto independente:** 4 níveis (**100% Padrão**, **115% Grande**, **130% Extra** e **145% Máximo**) com prévia ao vivo.
- **Alto contraste WCAG:** bordas reforçadas e contraste ampliado (até 7:1).
- **Texto em negrito reforçado:** aumenta o peso tipográfico de títulos e parágrafos.
- **Reduzir animações e movimentos:** remove transições aceleradas.
- **Áreas de toque ampliadas (mín. 56dp):** facilita o toque em telas menores ou para quem precisa de alvos maiores.
