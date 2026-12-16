# Extensões Aniyomi & Mihon — Fork SugoiNull

Árvore de código-fonte das extensões mantidas pelo projeto **SugoiNull**.

---

## 📌 Diretrizes de Desenvolvimento

1. **Fork Independente**: Não sincronizar nem puxar de repositórios externos (`aniyomiorg`, `keiyoushi`). O desenvolvimento é guiado pelas necessidades da infraestrutura SugoiNull e pela engenharia reversa empírica dos sites provedores.
2. **Preservação de Fontes (`recovered/`)**: A pasta `recovered/` na raiz do módulo contém as cópias descompiladas e recuperadas de todas as extensões. **Nunca apagar ou mover esses arquivos**.
3. **Sem Daemons Zumbis**: Sempre utilizar `--no-daemon` nas execuções de Gradle para não prender memória ou CPU do servidor.

---

## 🛠️ Como Compilar Extensões

Para compilar uma extensão com a assinatura oficial do repositório SugoiNull:

```bash
# 1. Carregar ambiente Android (JDK 21 + SDK) e variáveis de assinatura
source /mnt/servidor/android/env.sh
source /mnt/HDKross/SugoiNull/aniyome/.release-signing.env
export ALIAS='sugoinull'

# 2. Garantir symlink relativo para a keystore
ln -sfn ../aniyome/signingkey.jks ./signingkey.jks

# 3. Compilar release (exemplo AnimeFire)
./gradlew :src:pt:animefire:assembleRelease --no-daemon
```

O APK gerado ficará em:
`src/pt/animefire/build/outputs/apk/release/animefire-release.apk`

---

## 📂 Organização das Fontes

* `src/pt/`: Extensões em Português (ex.: AnimeFire, AniturePT, AnimesDrive, Otakulogia).
* `src/all/`: Extensões multilíngues / genéricas (ex.: HStream, E-Hentai, Hitomi, nHentai, Pururin).
* `src/en/`: Extensões em Inglês (ex.: Hentai20, Hentai2Read, nHentai EN).
* `recovered/`: Salvaguarda integral dos fontes recuperados via descompilação.
