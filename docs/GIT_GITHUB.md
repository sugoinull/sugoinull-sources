# Guia de Git & GitHub — Multi-Conta (`sugoinull` vs `nullkalahar`)

Guia operacional obrigatório para fazer **commits**, **push** e gerenciar **GitHub Actions** no projeto **SugoiNull** sem conflito com a conta pessoal (`nullkalahar`) e sem vazar segredos.

---

## 1. Como funciona a autenticação neste servidor

O Git global está integrado ao `gh` CLI via:

```text
credential.https://github.com.helper=!/usr/bin/gh auth git-credential
```

Isso significa que **todo `git push` e `git pull` por HTTPS usa automaticamente a conta que estiver marcada como ativa (`Active account: true`) no `gh`**.

Contas configuradas no `gh` (ambas logadas simultaneamente, sem deslogar a outra):
- **`sugoinull`** — conta exclusiva do projeto SugoiNull (escopos: `repo`, `workflow`, `read:org`, `gist`).
- **`nullkalahar`** — conta pessoal/principal do servidor.

---

## 2. Regra Obrigatória Antes de Qualquer `git push` ou Comando `gh`

### Antes de trabalhar/enviar no projeto SugoiNull:
```bash
# 1. Conferir qual conta está ativa
gh auth status

# 2. Garantir que 'sugoinull' está ativa
gh auth switch -u sugoinull
```

### Ao voltar para outros projetos do servidor:
```bash
gh auth switch -u nullkalahar
```

---

## 3. Configuração Local de Autor de Commit (`--local`, NUNCA `--global`)

Para evitar commits atribuídos à conta errada e sem expor e-mail pessoal, configure sempre `user.name` e `user.email` **localmente** dentro de cada repositório de `/mnt/HDKross/SugoiNull`:

```bash
git config --local user.name "sugoinull"
git config --local user.email "275302645+sugoinull@users.noreply.github.com"
```

Para conferir antes de commitar:
```bash
git config --local --get user.name
git config --local --get user.email
```

---

## 4. Checklist Anti-Erro (Commit & Push)

Execute nesta ordem antes de dar `git commit` e `git push`:

1. **Conta ativa no `gh`:**
   ```bash
   gh auth status
   # Confirmar: account sugoinull -> Active account: true
   ```
2. **Remote correto (NUNCA apontar para terceiros):**
   ```bash
   git remote -v
   # Deve apontar SOMENTE para https://github.com/sugoinull/<repo>.git
   # (ou alias SSH git@github-sugoinull:sugoinull/<repo>.git)
   # NUNCA para aniyomiorg ou keiyoushi!
   ```
3. **Zero segredos ou artefatos temporários no staging:**
   ```bash
   git status -sb
   git diff --cached --name-only
   ```
   **Arquivos PROIBIDOS em qualquer commit/push:**
   - `aniyome/signingkey.jks` e `aniyomi-extensions/signingkey.jks`
   - `aniyome/.release-signing.env`
   - `aniyomi-extensions/local.properties`
   - `credenciais/`
   - `build/`, `.gradle/`, `node_modules/`, `paperback-extensions/bundles/`
4. **Preservação obrigatória:**
   - Nunca apagar `recovered/` nem `aniyomi-extensions/recovered/`.
5. **Commit e Push seguros:**
   ```bash
   git commit -m "tipo: resumo claro da alteração"
   git push origin main
   ```

---

## 5. Segredos para Builds no GitHub Actions

Para compilar e assinar APKs no GitHub Actions (sem consumir CPU/GPU do servidor local), as credenciais de assinatura ficam **apenas** em **GitHub → Settings → Secrets and variables → Actions**:

| Secret | Conteúdo |
| :--- | :--- |
| `SIGNING_KEY_BASE64` | Saída de `base64 -w 0 /mnt/HDKross/SugoiNull/aniyome/signingkey.jks` |
| `KEY_STORE_PASSWORD` | Senha da keystore (de `aniyome/.release-signing.env`) |
| `KEY_PASSWORD` | Senha da chave `sugoinull` (de `aniyome/.release-signing.env`) |
| `KEY_ALIAS` | `sugoinull` |

> **Atenção:** nunca imprima nem cole o valor de `SIGNING_KEY_BASE64` ou das senhas em logs, READMEs ou arquivos versionados.

---

## 6. (Opcional) Isolamento Permanente via Chave SSH Dedicada

Se quiser que `git push` dentro do SugoiNull **sempre** use a conta `sugoinull` mesmo quando `nullkalahar` estiver ativa no `gh`:

```bash
# 1. Gerar chave dedicada
ssh-keygen -t ed25519 -C "sugoinull" -f ~/.ssh/id_ed25519_sugoinull

# 2. Cadastrar a chave pública na conta sugoinull no GitHub
cat ~/.ssh/id_ed25519_sugoinull.pub
```

Adicionar em `~/.ssh/config`:
```sshconfig
Host github-sugoinull
  HostName github.com
  User git
  IdentityFile ~/.ssh/id_ed25519_sugoinull
  IdentitiesOnly yes
```

E configurar o remote do repositório com:
```bash
git remote set-url origin git@github-sugoinull:sugoinull/<repo>.git
```

---

## 7. Solução Rápida de Erros Comuns

| Erro | Causa | Como resolver |
| :--- | :--- | :--- |
| `remote: Permission to sugoinull/... denied to nullkalahar` (`403`) | A conta ativa no `gh` é `nullkalahar`. | Rode `gh auth switch -u sugoinull` e tente `git push` novamente. |
| `refusing to allow an OAuth App to create or update workflow` | Token sem escopo `workflow`. | Rode `gh auth switch -u sugoinull && gh auth refresh -s workflow`. |
| `Updates were rejected because the remote contains work that you do not have` (`non-fast-forward`) | O remoto tem commits mais recentes (ex.: deploy do Actions). | Rode `git pull --rebase origin main` antes de dar `git push`. |
| Commit saiu com autor/email errado (antes do push) | `user.name`/`user.email` local não configurado. | Configure `--local` (seção 3) e rode `git commit --amend --reset-author --no-edit`. |
| Erro de objeto corrompido ou `fsck` | Cache Git corrompido. | Verifique com `git fsck --strict` antes de fazer push. |
