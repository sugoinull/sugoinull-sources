# Regras do Projeto SugoiNull

Diretrizes operacionais para qualquer trabalho em `/mnt/HDKross/SugoiNull`:

1. **Multi-conta GitHub (`gh`):**
   - Manter **`nullkalahar`** sempre como conta ativa padrão.
   - Antes de qualquer `git push` ou comando `gh` em repositórios `sugoinull/*`, rodar `gh auth switch -u sugoinull` com `trap 'gh auth switch -u nullkalahar >/dev/null 2>&1 || true' EXIT` e confirmar retorno para `nullkalahar` ao final.
   - Autor de commit sempre `--local`: `sugoinull <275302645+sugoinull@users.noreply.github.com>`.
2. **Fork 100% independente:**
   - Nunca puxar, copiar ou sincronizar extensões de repositórios comunitários externos (`aniyomiorg`, `keiyoushi`, etc.). Toda manutenção parte do código local e análise empírica dos sites alvo.
3. **Builds no GitHub Actions (poupar CPU/GPU do servidor):**
   - Preferir compilar e assinar APKs Android (`aniyomi-extensions/`, `mihon-extensions/`) e bundles Paperback iOS (`paperback-extensions/`) via GitHub Actions em `sugoinull/sugoinull-sources`, que publica automaticamente em `sugoinull/sugoinull.github.io` e `sugoinull/sugoinull-repo`.
   - Se algum build Gradle local for explicitamente solicitado, usar sempre `--no-daemon`.
4. **Segurança e Preservação:**
   - Nunca commitar `signingkey.jks`, `.release-signing.env`, `local.properties` ou `credenciais/`.
   - Nunca apagar `recovered/` ou `aniyomi-extensions/recovered/`.
   - Nunca exibir senhas, tokens ou conteúdo de chaves em saída de chat ou logs.
