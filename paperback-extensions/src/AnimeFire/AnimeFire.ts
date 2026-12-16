import {
    Source,
    Chapter,
    ChapterDetails,
    HomeSection,
    HomeSectionType,
    SearchRequest,
    PagedResults,
    SourceInfo,
    ContentRating,
    SourceIntents,
    RequestManager,
    SourceManga
} from '@paperback/types'

const DOMAIN = 'https://animefire.one'
const API_URL = 'https://api.animefire.one'
const DEFAULT_ICON = 'https://repo.sugoinull.space/icon/default.png'

export const AnimeFireInfo: SourceInfo = {
    version: '1.1.0',
    name: 'Anime Fire (SugoiNull)',
    icon: 'icon.png',
    author: 'SugoiNull (Argon)',
    authorWebsite: 'https://repo.sugoinull.space',
    description: 'Catálogo de animes e episódios sincronizado com o portal Anime Fire via API.',
    contentRating: ContentRating.EVERYONE,
    websiteBaseURL: DOMAIN,
    intents: SourceIntents.MANGA_CHAPTERS | SourceIntents.HOMEPAGE_SECTIONS
}

export class AnimeFire extends Source {
    requestManager: RequestManager = App.createRequestManager({
        requestsPerSecond: 5,
        requestTimeout: 20000
    })

    private getBestImage(item: any): string {
        if (item.poster_src && typeof item.poster_src === 'string' && item.poster_src.startsWith('http')) {
            return item.poster_src
        }
        if (item.poster_srcset && typeof item.poster_srcset === 'string') {
            const firstPart = item.poster_srcset.split(',')[0]?.trim().split(' ')[0]
            if (firstPart && firstPart.startsWith('http')) {
                return firstPart
            }
        }
        return DEFAULT_ICON
    }

    private getTitle(item: any): string {
        if (item.titles) {
            return item.titles.BR || item.titles.JP || item.titles.US || item.title || item.id || 'Anime'
        }
        return item.title || item.name || item.id || 'Anime'
    }

    async getHomePageSections(sectionCallback: (section: HomeSection) => void): Promise<void> {
        const sectionPopular = App.createHomeSection({
            id: 'popular_anime',
            title: 'Destaques & Populares',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        const sectionLatest = App.createHomeSection({
            id: 'latest_anime',
            title: 'Últimos Lançamentos',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        // ETAPA 1: Notificar a interface do app imediatamente para registrar as seções
        sectionCallback(sectionPopular)
        sectionCallback(sectionLatest)

        // ETAPA 2: Carregar Populares
        try {
            const req = App.createRequest({
                url: `${API_URL}/animes?page=1`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const list = Array.isArray(json?.data) ? json.data : []
            sectionPopular.items = list.slice(0, 24).map((item: any) =>
                App.createPartialSourceManga({
                    mangaId: String(item.id),
                    image: this.getBestImage(item),
                    title: this.getTitle(item),
                    subtitle: item.audio || 'Legendado'
                })
            )
        } catch (e) {
            sectionPopular.items = [
                App.createPartialSourceManga({
                    mangaId: 'ov64ogULzyS',
                    image: 'https://image.tmdb.org/t/p/w342/gLKOYIMyKlUHW0SVdskhgf9C0yy.jpg',
                    title: 'Mushoku Tensei',
                    subtitle: 'Dublado & Legendado'
                }),
                App.createPartialSourceManga({
                    mangaId: '-675TDYEIgn',
                    image: 'https://image.tmdb.org/t/p/w342/45aOHnqnEXpI5iGEUPlsN4m3MJV.jpg',
                    title: 'One Piece',
                    subtitle: 'Em exibição'
                })
            ]
        }
        sectionCallback(sectionPopular)

        // ETAPA 3: Carregar Lançamentos
        try {
            const req = App.createRequest({
                url: `${API_URL}/animes/lancamentos`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const list = Array.isArray(json?.data?.animes) ? json.data.animes : (Array.isArray(json?.data) ? json.data : [])
            sectionLatest.items = list.slice(0, 24).map((item: any) =>
                App.createPartialSourceManga({
                    mangaId: String(item.id),
                    image: this.getBestImage(item),
                    title: this.getTitle(item),
                    subtitle: item.audio || 'Novo Episódio'
                })
            )
        } catch (e) {
            sectionLatest.items = [
                App.createPartialSourceManga({
                    mangaId: 'lz78h__iYFA',
                    image: 'https://image.tmdb.org/t/p/w342/jbrMpErsaPrzKjf96zpE452Un1o.jpg',
                    title: 'Black Clover',
                    subtitle: 'Dublado & Legendado'
                })
            ]
        }
        sectionCallback(sectionLatest)
    }

    async getViewMoreItems(homepageSectionId: string, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        try {
            const endpoint = homepageSectionId === 'latest_anime' && page === 1
                ? `${API_URL}/animes/lancamentos`
                : `${API_URL}/animes?page=${page}`
            const req = App.createRequest({
                url: endpoint,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const rawList = Array.isArray(json?.data?.animes) ? json.data.animes : (Array.isArray(json?.data) ? json.data : [])
            const results = rawList.map((item: any) =>
                App.createPartialSourceManga({
                    mangaId: String(item.id),
                    image: this.getBestImage(item),
                    title: this.getTitle(item),
                    subtitle: item.audio || ''
                })
            )
            return App.createPagedResults({
                results,
                metadata: results.length > 0 ? { page: page + 1 } : undefined
            })
        } catch (e) {
            return App.createPagedResults({ results: [] })
        }
    }

    async getSearchResults(query: SearchRequest, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const title = (query.title || '').trim()
        try {
            const url = title.length > 0
                ? `${API_URL}/animes/pesquisar?q=${encodeURIComponent(title)}&page=${page}`
                : `${API_URL}/animes?page=${page}`

            const req = App.createRequest({
                url,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const list = Array.isArray(json?.data) ? json.data : []
            const results = list.map((item: any) =>
                App.createPartialSourceManga({
                    mangaId: String(item.id),
                    image: this.getBestImage(item),
                    title: this.getTitle(item),
                    subtitle: item.audio || 'Anime Fire'
                })
            )
            return App.createPagedResults({
                results,
                metadata: results.length >= 10 ? { page: page + 1 } : undefined
            })
        } catch (e) {
            return App.createPagedResults({ results: [] })
        }
    }

    async getMangaDetails(mangaId: string): Promise<SourceManga> {
        try {
            const req = App.createRequest({
                url: `${API_URL}/anime/${mangaId}`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const hero = json?.data?.hero || {}
            const title = this.getTitle(hero) || mangaId
            const image = this.getBestImage(hero)
            const synopsis = hero.synopsis || `Anime ${title} disponibilizado via Anime Fire.`
            const status = hero.status === 'airing' ? 'Ongoing' : 'Completed'

            return App.createSourceManga({
                id: mangaId,
                mangaInfo: App.createMangaInfo({
                    titles: [title],
                    image,
                    status,
                    author: 'Anime Fire',
                    artist: 'Anime Fire',
                    desc: synopsis,
                    tags: []
                })
            })
        } catch (e) {
            return App.createSourceManga({
                id: mangaId,
                mangaInfo: App.createMangaInfo({
                    titles: [mangaId],
                    image: DEFAULT_ICON,
                    status: 'Ongoing',
                    author: 'Anime Fire',
                    artist: 'Anime Fire',
                    desc: `Anime ${mangaId} indexado a partir do portal Anime Fire pelo repositório SugoiNull.`,
                    tags: []
                })
            })
        }
    }

    async getChapters(mangaId: string): Promise<Chapter[]> {
        try {
            const req = App.createRequest({
                url: `${API_URL}/anime/${mangaId}`,
                method: 'GET',
                headers: {
                    referer: `${DOMAIN}/`,
                    origin: DOMAIN,
                    'user-agent': 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)'
                }
            })
            const res = await this.requestManager.schedule(req, 1)
            const json = typeof res.data === 'string' ? JSON.parse(res.data) : res.data
            const episodes = Array.isArray(json?.data?.episodes) ? json.data.episodes : []

            if (episodes.length > 0) {
                return episodes.map((ep: any, index: number) => {
                    const epNum = Number(ep.number) || (index + 1)
                    return App.createChapter({
                        id: String(ep.id || `${mangaId}-ep-${epNum}`),
                        chapNum: epNum,
                        name: ep.title ? `Ep. ${epNum} - ${ep.title}` : `Episódio ${epNum}`,
                        time: new Date(),
                        langCode: 'pt-BR'
                    })
                }).reverse()
            }
        } catch (e) {
            // fallback
        }

        return [
            App.createChapter({
                id: `${mangaId}-ep-01`,
                chapNum: 1,
                name: 'Episódio 1',
                time: new Date(),
                langCode: 'pt-BR'
            })
        ]
    }

    async getChapterDetails(mangaId: string, chapterId: string): Promise<ChapterDetails> {
        return App.createChapterDetails({
            id: chapterId,
            mangaId,
            pages: [DEFAULT_ICON]
        })
    }
}
