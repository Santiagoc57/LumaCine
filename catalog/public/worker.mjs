// A public, read-only API. No account operations, user sessions, API keys or upstream URLs in input.
const headers = {'content-type':'application/json; charset=utf-8', 'cache-control':'no-store',
  'x-content-type-options':'nosniff', 'referrer-policy':'no-referrer'}
export const reply = (status, obj = {}) => new Response(JSON.stringify(obj), {status, headers})
const positive = (n, max) => Number.isSafeInteger(n) && n > 0 && n <= max
const hasOnly = (o, allowed) => Object.keys(o).every(key => allowed.includes(key))

export function requestURL(o) {
  if (!o || typeof o !== 'object' || !['es-ES','en-US'].includes(o.language)) return null
  const base = 'https://api.themoviedb.org/3'
  let url
  if (o.action === 'film' && positive(o.id,2147483647) && hasOnly(o, ['action','id','language'])) {
    url = new URL(base + '/movie/' + o.id)
    url.searchParams.set('append_to_response','videos,credits')
    url.searchParams.set('include_video_language','es,en,null')
  } else if (o.action === 'trending' && positive(o.page,500) && hasOnly(o, ['action','page','language'])) {
    url = new URL(base + '/trending/movie/week')
    url.searchParams.set('page',o.page)
  } else if (o.action === 'search' && positive(o.page,500) && hasOnly(o,['action','page','language','year','title'])
             && typeof o.title === 'string' && o.title.trim() && o.title.length <= 160) {
    url = new URL(base + '/search/movie')
    url.searchParams.set('query',o.title.trim())
    url.searchParams.set('page',o.page)
    url.searchParams.set('include_adult','false')
    if (o.year !== undefined) {
      if (!Number.isInteger(o.year) || o.year < 1800 || o.year > 2099) return null
      url.searchParams.set('primary_release_year',o.year)
    }
  } else return null
  url.searchParams.set('language',o.language)
  return url
}

const fields = ['id','title','original_title','overview','release_date','poster_path','backdrop_path',
  'genre_ids','vote_average','vote_count','popularity','runtime']
function card(raw) {
  if (!raw || raw.adult || !positive(raw.id,2147483647)) return null
  return Object.fromEntries(fields.filter(k => raw[k] != null).map(k=>[k,raw[k]]))
}

function toClient(input, raw) {
  if (input.action !== 'film') {
    if (!Array.isArray(raw.results)) return null
    return {page:input.page, total_pages:positive(raw.total_pages,Number.MAX_SAFE_INTEGER) ? Math.min(500,raw.total_pages) : 1,
      results:raw.results.map(card).filter(Boolean)}
  }
  const film=card(raw)
  if (!film || film.id !== input.id) return null
  film.director=(raw.credits?.crew ?? []).filter(person=>person.job==='Director').map(person=>person.name).join(', ')
  const videos=(raw.videos?.results ?? []).filter(video=>video.site==='YouTube' && video.type==='Trailer'
    && typeof video.key==='string' && /^[a-zA-Z0-9_-]{11}$/.test(video.key))
  const score=v => (v.iso_639_1===input.language.slice(0,2) ? 4 : v.iso_639_1==='en'? 2:0)+(v.official?1:0)
  film.trailer=videos.sort((a,b)=>score(b)-score(a))[0]?.key ?? ''
  return film
}

export function typeOfCredential(value) {
  if (typeof value !== 'string') return null
  if (/^[a-f0-9]{32}$/i.test(value)) return 'key'
  return /^eyJ[\w-]+\.[\w-]+\.[\w-]+$/.test(value) ? 'token' : null
}

export async function handle(request, env, upstream = fetch) {
  try {
    const endpoint = new URL(request.url)
    if (request.method!=='POST' || endpoint.pathname!=='/movies' || endpoint.search) return reply(404)
    if (request.headers.has('origin') || request.headers.get('content-type')?.split(';')[0].trim() !== 'application/json') return reply(415)
    if (!request.body || Number(request.headers.get('content-length')) > 2048) return reply(413)
    const reader=request.body.getReader(), decoder=new TextDecoder()
    let text='', length=0
    while (true) {
      const {done,value}=await reader.read()
      if (done) break
      length+=value.length
      if (length>2048) { await reader.cancel(); return reply(413) }
      text+=decoder.decode(value,{stream:true})
    }
    let input
    try { input=JSON.parse(text+decoder.decode()) } catch { return reply(400) }
    const url=requestURL(input)
    if (!url) return reply(400)
    const secret=env.TMDB_CREDENTIAL?.trim()
    const kind=typeOfCredential(secret)
    if (!kind) return reply(503)
    const ip=request.headers.get('cf-connecting-ip') || 'local'
    if (!(await env.PER_CLIENT.limit({key:ip})).success ||
        !(await env.BUDGET.limit({key:'luma-catalog'})).success) return reply(429)
    const options={accept:'application/json','user-agent':'LumaCine/Android'}
    if (kind==='token') options.authorization='Bearer '+secret
    else url.searchParams.set('api_key',secret)
    // The selected Workers compatibility date supports manual redirects. Reject every 3xx below.
    const response=await upstream(url,{method:'GET',headers:options,redirect:'manual',signal:AbortSignal.timeout(9000)})
    if (!response.ok) {
      await response.body?.cancel()
      return reply(response.status===429 ? 429 : response.status===404 ? 404 : 502)
    }
    const data=toClient(input, await response.json())
    if (!data || JSON.stringify(data).includes(secret)) return reply(502)
    return reply(200,data)
  } catch { return reply(502) }
}

export default {fetch(request,env) {return handle(request,env)}}
