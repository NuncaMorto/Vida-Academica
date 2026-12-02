# Privacidade, Segurança e Backup

O **Vida Acadêmica** foi projetado com arquitetura **offline-first** e foco rigoroso em privacidade: seus dados acadêmicos pertencem exclusivamente a você e permanecem armazenados apenas no seu dispositivo.

---

## 1. Sem Login Institucional e Zero Telemetria

- **Nenhuma senha da UFOP é solicitada:** o aplicativo **nunca** pede seu CPF, senha do Minha UFOP ou credenciais do Moodle.
- **Armazenamento local em Rust / SQLite:** suas disciplinas, faltas, anotações, avaliações, compromissos e histórico ficam salvos localmente no armazenamento interno privado do aparelho.
- **Criptografia no dispositivo:** no Android, o estado local é protegido com **AES-256-GCM** usando chave gerenciada pelo `AndroidKeyStore`.
- **Zero telemetria em segundo plano:** não há coleta de analytics, rastreadores de uso, anúncios ou sincronização silenciosa para servidores externos. As únicas conexões opcionais iniciadas pelo app acontecem quando você consulta atualizações no GitHub Releases, atualiza horários de ônibus ou envia voluntariamente uma mensagem de feedback.

### Leitura Segura de PDFs

Ao importar **Atestado de Matrícula**, **Histórico Escolar**, **Planos de Ensino** ou **Calendário Acadêmico** em PDF:

1. O documento é processado **100% offline** no próprio aparelho.
2. Apenas os dados estruturados necessários são gravados no seu banco local.
3. Qualquer arquivo temporário criado durante a leitura é **apagado imediatamente** após o processamento.

---

## 2. Bloqueio do Aplicativo (Senha e Biometria)

Se você quiser proteger seus dados acadêmicos contra acesso físico ao celular:

1. Acesse **Perfil → Configurações → Segurança & Privacidade**.
2. Toque em **Ativar bloqueio por senha** e defina uma senha com pelo menos **4 caracteres**.
3. Caso o aparelho tenha sensor biométrico cadastrado, habilite também o **desbloqueio por digital / biometria**.

> [!NOTE]
> Para evitar tentativas automatizadas, após **5 tentativas incorretas** de senha o aplicativo aplica um intervalo de proteção progressivo antes de liberar uma nova tentativa.

---

## 3. Backup Local Criptografado (`.ufopbackup`)

Antes de trocar de celular, formatar o aparelho ou testar alterações grandes na grade, gere um backup portátil protegido por senha:

### Como Exportar um Backup

1. Acesse **Perfil → Configurações → Segurança & Privacidade**.
2. Toque em **Exportar backup criptografado**.
3. Defina uma **senha forte** para proteger o arquivo. O aplicativo cifra seus dados com derivação de chave **PBKDF2-HMAC-SHA256** e criptografia **AES-256-GCM**, gerando um arquivo `.ufopbackup` (por padrão, `campus_ufop_backup.ufopbackup`).
4. Salve o arquivo em um local seguro (pasta Downloads, Google Drive pessoal, computador, etc.) usando o seletor ou botão de compartilhamento.

> [!CAUTION]
> **Guarde bem a senha do backup:** como a criptografia é feita localmente e não existe servidor nem recuperação de senha, não é possível abrir um arquivo `.ufopbackup` sem a senha definida na exportação.

### Como Restaurar um Backup

- **Em um aparelho já configurado:** acesse **Perfil → Configurações → Segurança & Privacidade → Restaurar backup**, selecione o arquivo `.ufopbackup` e digite sua senha.
- **Na primeira abertura do aplicativo (Onboarding):** na Etapa 1, toque em **Restaurar backup criptografado (`.ufopbackup`)** para recuperar todos os seus dados imediatamente.

### Sair da Conta com Segurança

Ao tocar em **Sair da conta** no Perfil, o aplicativo segue uma proteção em duas etapas:

1. Oferece primeiro a exportação de um backup protegido (`.ufopbackup`).
2. Exibe uma segunda confirmação explícita antes de apagar os dados locais do aparelho e encerrar a sessão.

---

## 4. Compartilhar e Comparar Grades (`.ufopgrade` e QR Code)

Você pode trocar sua grade horária com amigos para descobrir janelas livres em comum ou disciplinas compartilhadas **sem expor dados sensíveis**:

| O que é compartilhado | O que NÃO é incluído |
| :--- | :--- |
| Nome de exibição (e avatar opcional), curso, semestre, disciplinas da grade e horários semanais | Faltas, notas, CRE, Histórico Escolar, anotações pessoais ou avaliações |

### Como Usar

- **Por QR Code:** na **Grade Horária**, gere seu QR Code compacto (`UFOPG1:...`) para que um colega escaneie com a câmera dentro do próprio app, ou toque em ler QR Code para importar a grade dele.
- **Por arquivo `.ufopgrade`:** exporte o arquivo `.ufopgrade` (ou copie o código da grade em **Perfil → Configurações → Armazenamento & Compartilhamento**) e envie por qualquer mensageiro. Ao abrir ou importar no outro aparelho, o app exibe uma prévia com os dados encontrados antes de adicionar à comparação.

---

## 5. Canal Opcional de Feedback

Se encontrar algum erro visual, divergência de mapa/horário ou quiser sugerir melhorias, acesse **Perfil → Configurações → Enviar Feedback**:

- Escolha a categoria (**Bug / Erro**, **Sugestão**, **Visual** ou **Outro**), escreva sua mensagem e, se quiser, anexe até **3 prints de tela** (comprimidos localmente antes do envio).
- Se você estiver sem internet no momento, o feedback fica salvo em uma **fila local criptografada** no aparelho para ser enviado quando houver conexão.
- Esse envio só ocorre quando você toca explicitamente em enviar — nenhuma informação pessoal ou acadêmica é enviada fora da sua mensagem.
