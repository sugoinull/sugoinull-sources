# Projeto Aniyome / SugoiNull

Documentação central do projeto de extensões Aniyomi/Tachiyomi e do repositório publicado.

## Objetivo

- Manter extensões personalizadas atualizadas.
- Publicar APKs e índices em um repositório próprio.
- Disponibilizar o repositório em dois domínios:
  - `https://repo.sugoinull.space`
  - `https://sugoinull.github.io`

## Estrutura local

Diretório raiz: `/mnt/HDKross/SugoiNull`

- Código das extensões Android (fork próprio SugoiNull Kotlin/Gradle):
  - `aniyomi-extensions/`
- Código das extensões iOS (Paperback Toolchain TypeScript):
  - `paperback-extensions/`
- Repositório local (APKs Android, bundles iOS e índices publicados):
  - `sugoinull-repo/` (Android na raiz, iOS em `sugoinull-repo/paperback/`)
- Espelho GitHub Pages (`sugoinull.github.io`):
  - `sugoinull-github-io/`
- Assinatura de releases Android (não versionar segredos):
  - `aniyome/signingkey.jks`
  - `aniyome/.release-signing.env`
- Guia técnico Paperback iOS:
  - `docs/PAPERBACK_ARGON.md`

## Repositórios Git (Modo Local)

Os repositórios (`aniyomi-extensions/`, `sugoinull-repo/`, `sugoinull-github-io/`) estão configurados em **modo estritamente local** (sem remotes antigos/externos), prontos para receber uma nova conta GitHub dedicada no futuro.

## Política de atualização

Este projeto segue um **caminho próprio**. As extensões SugoiNull são mantidas de forma independente.

### O que NÃO fazer

- **Não** buscar atualizações em repositórios externos do Aniyomi/Tachiyomi (`aniyomiorg`, `keiyoushi`, forks comunitários etc.).
- **Não** fazer `git pull`, merge ou cherry-pick de extensões de terceiros para corrigir quebras.
- **Não** substituir módulos locais por versões upstream só porque saiu release nova em outro repo.
- **Não** publicar APK sem testar o fluxo completo no app com a extensão instalada.

### O que fazer ao atualizar

Toda atualização deve partir do **código local SugoiNull** e focar em mudanças do **site alvo**, não em releases de outros repositórios.

1. **Reproduzir o problema**
   - Abrir o site no navegador e confirmar se a página carrega.
   - Testar no Aniyomi/Tachiyomi: busca, abrir obra, listar episódios/capítulos, reproduzir/baixar.

2. **Verificar mudanças no HTML e na estrutura da página**
   - Seletores CSS/XPath usados no parser (`querySelector`, `select`, etc.).
   - Estrutura de listagem (cards, grids, paginação, lazy-load).
   - Atributos de mídia (`src`, `data-src`, `data-video`, scripts embutidos).
   - Redirecionamentos, páginas intermediárias, captcha ou bloqueio por região.

3. **Verificar mudanças de caminho, endpoint e URL**
   - `baseUrl` e domínio canônico (ex.: troca de `.io` para `.com`, subdomínio novo).
   - Paths de API/XHR (ex.: `/api/v1/...`, `/ajax/...`, GraphQL).
   - Query strings obrigatórias, tokens, IDs embutidos em script JSON.
   - URLs de vídeo/imagem (CDN, playlist `.m3u8`, embed, proxy interno).
   - Endpoints de busca, detalhe, episódio e player.

4. **Verificar mudanças de protocolo e headers**
   - Método HTTP (GET/POST), corpo da requisição, cookies exigidos.
   - `User-Agent`, `Referer`, `Origin`, headers anti-bot.
   - Resposta JSON vs HTML (site pode ter migrado de um para outro).

5. **Ajustar somente o módulo afetado**
   - Editar o parser/scraper da extensão específica em `aniyomi-extensions/src/...`.
   - Incrementar `extVersionCode` e `version` no `build.gradle` do módulo.
   - Documentar brevemente o que mudou (path, seletor, endpoint).

6. **Validar antes de publicar**
   - Build release assinado.
   - Teste manual no app: busca → detalhe → episódio/capítulo → stream/página.
   - Só então publicar no `sugoinull-repo`.

### Checklist rápido de diagnóstico

Quando uma extensão parar de funcionar, verificar nesta ordem:

| Verificação | O que observar |
|-------------|----------------|
| Domínio | Site mudou de URL? redireciona para mirror? |
| HTML | Seletores ainda encontram os elementos? |
| API/XHR | Endpoint mudou de path ou parâmetro? |
| Player | URL do vídeo ainda está no mesmo campo/script? |
| Headers | Site passou a exigir Referer/Cookie/User-Agent? |
| NSFW/bloqueio | Cloudflare, age gate ou geo-block novo? |

### Fluxo recomendado de update

```bash
# 1. Inspecionar o site alvo (DevTools → Network + Elements)
# 2. Ajustar o módulo local da extensão
cd /mnt/HDKross/SugoiNull/aniyomi-extensions

# 3. Build da extensão afetada
source /mnt/servidor/android/env.sh
source /mnt/HDKross/SugoiNull/aniyome/.release-signing.env
export ALIAS='sugoinull'
./gradlew :src:pt:animefire:assembleRelease --no-daemon   # exemplo

# 4. Testar APK no app antes de publicar
# 5. Publicar conforme seção "Publicação no repositório"
```

## URLs públicas do repositório

- Domínio customizado:
  - `https://repo.sugoinull.space/index.min.json`
  - `https://repo.sugoinull.space/repo.json`
- GitHub Pages:
  - `https://sugoinull.github.io/index.min.json`
  - `https://sugoinull.github.io/repo.json`

## Servidor em produção

O repositório publicado em produção roda separadamente em:

- `/opt/sugoinull-repo`
- Porta `9099` via `sugoinull-repo.service`

## Extensões publicadas

Consulte `sugoinull-repo/index.json`. Tabela consolidada de pacotes:

| Tipo | Nome | Pacote | Versão publicada |
|------|------|--------|------------------|
| Aniyomi PT | Anime Fire - SugoiNull | `eu.kanade.tachiyomi.animeextension.pt.animefire` | 14.10 |
| Aniyomi PT | Aniture PT - SugoiNull | `eu.kanade.tachiyomi.animeextension.pt.aniturept` | 14.6 |
| Aniyomi PT | AnimesDrive - SugoiNull | `eu.kanade.tachiyomi.animeextension.pt.animesdrive` | 14.5 |
| Aniyomi PT | Otakulogia - SugoiNull | `eu.kanade.tachiyomi.animeextension.pt.otakulogia` | 14.3 |
| Aniyomi ALL | HStream - SugoiNull | `eu.kanade.tachiyomi.animeextension.all.hstream` | 14.3 |
| Tachiyomi ALL | E-Hentai - SugoiNull | `eu.kanade.tachiyomi.extension.all.ehentai` | 1.4.27 |
| Tachiyomi ALL | Hitomi - SugoiNull | `eu.kanade.tachiyomi.extension.all.hitomi` | 1.4.42 |
| Tachiyomi ALL | nHentai - SugoiNull | `eu.kanade.tachiyomi.extension.all.nhentaiupdated` | 1.4.6 |
| Tachiyomi ALL | Pururin - SugoiNull | `eu.kanade.tachiyomi.extension.all.pururin` | 1.4.11 |
| Tachiyomi EN | Hentai20 - SugoiNull | `eu.kanade.tachiyomi.extension.en.hentai20` | 1.4.40 |
| Tachiyomi EN | Hentai2Read - SugoiNull | `eu.kanade.tachiyomi.extension.en.hentai2read` | 1.4.19 |
| Tachiyomi EN | nHentai EN - SugoiNull | `eu.kanade.tachiyomi.extension.en.nhentaiupdateden` | 1.4.2 |

## Assinatura e build

Keystore ativa (jul/2026): `aniyome/signingkey.jks`, alias `sugoinull`.

Variáveis em `aniyome/.release-signing.env` (não commitar).

Fingerprint SHA-256 publicada em `sugoinull-repo/repo.json`:
`fcc1deddc40bb5bb19ccb6983d167a2e37c4e3790361286d0464d3c5ce475cd7`

```bash
cd /mnt/HDKross/SugoiNull/aniyomi-extensions
source /mnt/servidor/android/env.sh
ln -sfn ../aniyome/signingkey.jks ./signingkey.jks
source /mnt/HDKross/SugoiNull/aniyome/.release-signing.env
export ALIAS='sugoinull'
./gradlew :src:pt:aniturept:assembleRelease --no-daemon
```

## Publicação no repositório

1. Copiar APK release para `sugoinull-repo/apk/` e `sugoinull-github-io/apk/`.
2. Atualizar `index.json` (`apk`, `version`, `code`, `baseUrl`).
3. Regenerar `index.min.json`:

```bash
jq -c . /mnt/HDKross/SugoiNull/sugoinull-repo/index.json \
  > /mnt/HDKross/SugoiNull/sugoinull-repo/index.min.json
```

4. Commit local em `sugoinull-repo` e `sugoinull-github-io` (push somente quando a nova conta GitHub for configurada).

5. Sincronizar produção (opcional):

```bash
rsync -av /mnt/HDKross/SugoiNull/sugoinull-repo/ /opt/sugoinull-repo/
sudo systemctl restart sugoinull-repo
```

## Validações rápidas

```bash
# Android
curl -I https://repo.sugoinull.space/index.min.json
curl -I https://sugoinull.github.io/index.min.json
curl -s https://repo.sugoinull.space/index.min.json | jq 'length'

# iOS (Paperback)
curl -I https://repo.sugoinull.space/paperback/versioning.json
curl -s https://repo.sugoinull.space/paperback/versioning.json | jq '.sources[].name'
```

## Recuperação e Preservação do Código-Fonte (Novembro 2026)

Todas as 10 extensões publicadas foram recuperadas e descompiladas integralmente a partir dos APKs de produção via engenharia reversa.

- **Códigos-fonte recuperados**: mantidos permanentemente em `/mnt/HDKross/SugoiNull/recovered/` e duplicados em `/mnt/HDKross/SugoiNull/aniyomi-extensions/recovered/`. **Não apagar estes diretórios**.
- **Desenvolvimento e compilação**: integrados na árvore ativa em `aniyomi-extensions/src/`.
- **Prevenção de processos zumbis**: ao executar tarefas Gradle, adicionar sempre `--no-daemon` para evitar processos em segundo plano travando recursos do servidor.

## Segurança e Permissões

- Tokens e segredos devem ficar fora de arquivos versionados (`.release-signing.env` nunca deve ser commitado).
- Os repositórios remotos `sugoinull/sugoinull-repo` e `sugoinull/sugoinull.github.io` exigem permissões de escrita da organização SugoiNull. Commits locais devem ser realizados e o push efetuado com a conta/token apropriado.