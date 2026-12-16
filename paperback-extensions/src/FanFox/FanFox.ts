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
    SourceManga,
    Request,
    Response
} from '@paperback/types'

const DOMAIN = 'https://fanfox.net'
const MOBILE_DOMAIN = 'https://m.fanfox.net'
const DEFAULT_ICON = 'https://sugoinull.github.io/icon/default.png'
const USER_AGENT = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36'

export const FanFoxInfo: SourceInfo = {
    version: '1.0.0',
    name: 'FanFox (SugoiNull)',
    icon: 'icon.png',
    author: 'SugoiNull',
    authorWebsite: 'https://sugoinull.github.io',
    description: 'Catálogo FanFox / MangaFox com leitura direta via mobile roll_manga (SugoiNull).',
    contentRating: ContentRating.MATURE,
    websiteBaseURL: DOMAIN,
    intents: SourceIntents.MANGA_CHAPTERS | SourceIntents.HOMEPAGE_SECTIONS
}

export class FanFox extends Source {
    requestManager: RequestManager = App.createRequestManager({
        requestsPerSecond: 4,
        requestTimeout: 20000,
        interceptor: {
            interceptRequest: async (request: Request): Promise<Request> => {
                const isImage = /\.(jpe?g|png|webp|gif)(\?|$)/i.test(request.url) || request.url.includes('zjcdn') || request.url.includes('fmcdn')
                request.headers = {
                    ...(request.headers ?? {}),
                    'user-agent': USER_AGENT,
                    referer: isImage ? `${MOBILE_DOMAIN}/` : `${DOMAIN}/`,
                    cookie: 'isAdult=1'
                }
                return request
            },
            interceptResponse: async (response: Response): Promise<Response> => {
                return response
            }
        }
    })

    private normalizeUrl(raw: string | undefined, base: string = DOMAIN): string {
        if (!raw) return DEFAULT_ICON
        const cleaned = raw.trim()
        if (cleaned.startsWith('http://')) return cleaned.replace(/^http:\/\//i, 'https://')
        if (cleaned.startsWith('https://')) return cleaned
        if (cleaned.startsWith('//')) return `https:${cleaned}`
        if (cleaned.startsWith('/')) return `${base}${cleaned}`
        return `${base}/${cleaned}`
    }

    private extractMangaId(href: string | undefined): string {
        if (!href) return ''
        const m = href.match(/\/manga\/([^/?#]+)/i)
        return m ? m[1] : href.replace(/^\/+|\/+$/g, '')
    }

    private parseListing($: any, selector: string): any[] {
        const items: any[] = []
        const seen = new Set<string>()
        $(selector).each((_: number, el: any) => {
            const node = $(el)
            const link = node.find('p.manga-list-1-item-title a, p.manga-list-4-item-title a, a[href*="/manga/"]').first()
            const href = link.attr('href')
            const mangaId = this.extractMangaId(href)
            if (!mangaId || seen.has(mangaId)) return
            seen.add(mangaId)

            const title = (link.attr('title') || link.text() || mangaId).trim()
            const img = node.find('img').first().attr('src')
            const subtitle = node.find('p.manga-list-1-item-subtitle, p.manga-list-4-item-part').first().text().trim()

            items.push(App.createPartialSourceManga({
                mangaId,
                image: this.normalizeUrl(img),
                title,
                subtitle: subtitle || undefined
            }))
        })
        return items
    }

    async getHomePageSections(sectionCallback: (section: HomeSection) => void): Promise<void> {
        const sectionPopular = App.createHomeSection({
            id: 'popular',
            title: 'Populares no FanFox',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        const sectionLatest = App.createHomeSection({
            id: 'latest',
            title: 'Últimos Lançamentos',
            containsMoreItems: true,
            type: HomeSectionType.singleRowNormal
        })

        sectionCallback(sectionPopular)
        sectionCallback(sectionLatest)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/directory/`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            sectionPopular.items = this.parseListing($, 'ul.manga-list-1-list li').slice(0, 24)
        } catch {
            sectionPopular.items = []
        }
        sectionCallback(sectionPopular)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/releases/`, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            sectionLatest.items = this.parseListing($, 'ul.manga-list-4-list > li, ul.manga-list-1-list li').slice(0, 24)
        } catch {
            sectionLatest.items = []
        }
        sectionCallback(sectionLatest)
    }

    async getViewMoreItems(homepageSectionId: string, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const isLatest = homepageSectionId === 'latest'
        const url = isLatest
            ? (page === 1 ? `${DOMAIN}/releases/` : `${DOMAIN}/releases/${page}.html`)
            : (page === 1 ? `${DOMAIN}/directory/` : `${DOMAIN}/directory/${page}.html`)

        try {
            const res = await this.requestManager.schedule(App.createRequest({ url, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            const selector = isLatest ? 'ul.manga-list-4-list > li, ul.manga-list-1-list li' : 'ul.manga-list-1-list li'
            const results = this.parseListing($, selector)
            const hasNext = $('div.pager-list-left a[href]').filter((_: number, el: any) => $(el).text().trim() === '>').length > 0
            return App.createPagedResults({
                results,
                metadata: hasNext ? { page: page + 1 } : undefined
            })
        } catch {
            return App.createPagedResults({ results: [] })
        }
    }

    async getSearchResults(query: SearchRequest, metadata: any): Promise<PagedResults> {
        const page = metadata?.page ?? 1
        const title = (query.title || '').trim()
        if (!title) {
            return this.getViewMoreItems('popular', metadata)
        }
        try {
            const url = `${DOMAIN}/search?title=${encodeURIComponent(title)}&page=${page}`
            const res = await this.requestManager.schedule(App.createRequest({ url, method: 'GET' }), 1)
            const $ = this.cheerio.load(res.data as string)
            const results = this.parseListing($, 'ul.manga-list-4-list > li')
            const hasNext = $('div.pager-list-left a[href]').filter((_: number, el: any) => $(el).text().trim() === '>').length > 0
            return App.createPagedResults({
                results,
                metadata: hasNext ? { page: page + 1 } : undefined
            })
        } catch {
            return App.createPagedResults({ results: [] })
        }
    }

    async getMangaDetails(mangaId: string): Promise<SourceManga> {
        const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga/${mangaId}/`, method: 'GET' }), 1)
        const $ = this.cheerio.load(res.data as string)
        const title = $('span.detail-info-right-title-font').first().text().trim() || mangaId
        const image = this.normalizeUrl($('img.detail-info-cover-img').first().attr('src'))
        const author = $('p.detail-info-right-say a').map((_: number, el: any) => $(el).text().trim()).get().join(', ') || 'FanFox'
        const desc = ($('p.fullcontent').first().text() || $('p.detail-info-right-content').first().text() || '').trim()
        const statusRaw = $('span.detail-info-right-title-tip').first().text().trim().toLowerCase()
        const status = statusRaw.includes('completed') ? 'Completed' : 'Ongoing'

        return App.createSourceManga({
            id: mangaId,
            mangaInfo: App.createMangaInfo({
                titles: [title],
                image,
                status,
                author,
                artist: author,
                desc,
                tags: []
            })
        })
    }

    async getChapters(mangaId: string): Promise<Chapter[]> {
        const res = await this.requestManager.schedule(App.createRequest({ url: `${DOMAIN}/manga/${mangaId}/`, method: 'GET' }), 1)
        const $ = this.cheerio.load(res.data as string)
        const chapters: Chapter[] = []

        $('div#chapterlist ul.detail-main-list li a[href]').each((index: number, el: any) => {
            const node = $(el)
            const href = (node.attr('href') || '').trim()
            if (!href) return
            const chapterId = href.replace(/^\/manga\//, '').replace(/^\/+/, '')
            const name = (node.find('p.title3').text() || node.attr('title') || node.text()).trim()
            const numMatch = href.match(/\/c(\d+(?:\.\d+)?)/i) || name.match(/ch\.?\s*(\d+(?:\.\d+)?)/i)
            const chapNum = numMatch ? parseFloat(numMatch[1]) : (index + 1)
            const dateStr = node.find('p.title2').text().trim()
            const parsedDate = Date.parse(dateStr)

            chapters.push(App.createChapter({
                id: chapterId,
                chapNum: Number.isFinite(chapNum) ? chapNum : 0,
                name,
                time: Number.isNaN(parsedDate) ? new Date() : new Date(parsedDate),
                langCode: 'en'
            }))
        })

        return chapters
    }

    async getChapterDetails(mangaId: string, chapterId: string): Promise<ChapterDetails> {
        const cleanPath = chapterId.replace(/^\/manga\//, '').replace(/^\/+/, '')
        const url = `${MOBILE_DOMAIN}/roll_manga/${cleanPath}`
        const res = await this.requestManager.schedule(App.createRequest({
            url,
            method: 'GET',
            headers: { referer: `${MOBILE_DOMAIN}/`, cookie: 'isAdult=1' }
        }), 1)
        const $ = this.cheerio.load(res.data as string)
        const pages: string[] = []
        const seen = new Set<string>()

        let imgs = $('div#viewer img')
        if (imgs.length === 0) imgs = $('img[data-original]')

        imgs.each((_: number, el: any) => {
            const raw = ($(el).attr('data-original') || $(el).attr('src') || '').trim()
            if (!raw || raw.includes('/cover') || raw.includes('loading')) return
            const full = this.normalizeUrl(raw, MOBILE_DOMAIN)
            if (!seen.has(full)) {
                seen.add(full)
                pages.push(full)
            }
        })

        return App.createChapterDetails({
            id: chapterId,
            mangaId,
            pages: pages.length > 0 ? pages : [DEFAULT_ICON]
        })
    }
}
