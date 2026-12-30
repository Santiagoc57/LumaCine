// Node.js 22+. Bind to loopback. Only the HTTPS origin is part of a distributed Android build.
import {createServer} from 'node:http'
import {pathToFileURL} from 'node:url'

const reads = [
  /^\/(movie|tv)\/(popular|now_playing|on_the_air|upcoming|top_rated)$/,
  /^\/(movie|tv)\/\d+(\/(credits|external_ids|images|keywords|lists|recommendations|release_dates|reviews|similar|videos|watch\/providers|content_ratings|aggregate_credits|season\/\d+))?$/,
  /^\/trending\/(movie|tv|person)\/(day|week)$/,
  /^\/search\/(movie|tv|person|multi|keyword|company|collection)$/,
  /^\/discover\/(movie|tv)$/,
  /^\/watch\/providers\/(movie|tv)$/,
  /^\/person\/\d+(\/(combined_credits|movie_credits|tv_credits|images|external_ids))?$/,
  /^\/(list|collection|company|keyword)\/\d+$/,
  /^\/find\/tt\d+$/,
  /^\/authentication\/token\/new$/
]
const privateRead = /^\/(account(\/\d+\/(lists|(watchlist|rated|favorite|recommendations)\/(movies|tv)))?|(movie|tv)\/\d+\/account_states)$/
const write = /^\/(account\/\d+\/(watchlist|favorite)|(movie|tv)\/\d+\/rating|list(\/\d+\/(add_item|remove_item))?)$/
const remove = /^\/((movie|tv)\/\d+\/rating|list\/\d+)$/

export function route(input) {
  if (!input || typeof input.path !== 'string' || input.path.length > 4096) return null
  const {method, path, body} = input
  // The client can select one known TMDB operation, never an origin or arbitrary headers.
  const resource = path.split('?')[0]
  if (!/^\/[A-Za-z0-9_/]+$/.test(resource) || /[\r\n#]/.test(path)) return null
  const url = new URL('https://api.themoviedb.org/3' + path)
  const query = url.searchParams
  for (const k of query.keys()) {
    if (!/^[a-zA-Z0-9_.]+$/.test(k) || /^(api_key|callback|access_token|redirect_to)$/i.test(k) || query.getAll(k).length !== 1) return null
  }
  const session = !!query.get('session_id')
  const data = body && typeof body === 'object' && !Array.isArray(body)
  let valid = false
  if (method === 'GET' && body == null) valid = reads.some(r => r.test(resource)) || (session && privateRead.test(resource))
  if (method === 'POST' && data) {
    valid = resource === '/authentication/session/new' ? typeof body.request_token === 'string' && !!body.request_token
      : session && write.test(resource)
  }
  if (method === 'DELETE') {
    valid = resource === '/authentication/session' ? data && typeof body.session_id === 'string' && !!body.session_id
      : session && remove.test(resource)
  }
  return valid ? url : null
}

export function catalog(token, upstream = fetch) {
  if (!token?.trim() || /\s/.test(token)) throw new Error('Falta TMDB_READ_TOKEN')
  let second = 0, used = 0, active = 0
  return createServer(async (req, res) => {
    const reply = (code, data = '{}') => {
      res.writeHead(code, {'content-type':'application/json; charset=utf-8','cache-control':'private, no-store','x-content-type-options':'nosniff'})
      res.end(data)
    }
    if (req.method !== 'POST' || req.url !== '/catalog') return reply(404)
    if (req.headers['content-type']?.split(';')[0].trim() !== 'application/json' || req.headers.origin) return reply(415)
    const now = Math.floor(Date.now()/1000)
    if (second !== now) { second = now; used = 0 }
    if (++used > 20 || active >= 16) return reply(429)
    active++
    try {
      const chunks = []
      let bytes = 0
      for await (const chunk of req) {
        bytes += chunk.length
        if (bytes > 32768) return reply(413)
        chunks.push(chunk)
      }
      const input = JSON.parse(Buffer.concat(chunks).toString('utf8'))
      const url = route(input)
      if (!url) return reply(400)
      const response = await upstream(url, {
        method:input.method,
        headers:{authorization:'Bearer ' + token, accept:'application/json', 'content-type':'application/json','user-agent':'LumaCine/Android'},
        body:input.body == null ? undefined : JSON.stringify(input.body),
        redirect:'error', signal:AbortSignal.timeout(15000)
      })
      if (!response.ok) {
        await response.body?.cancel()
        return reply(response.status >= 400 ? response.status : 502)
      }
      const raw = await response.text()
      if (raw.includes(token)) return reply(502)
      const result = raw ? JSON.parse(raw) : {}
      return reply(200, JSON.stringify(result))
    } catch (e) {
      return reply(e instanceof SyntaxError ? 400 : 502)
    } finally { active-- }
  })
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const app = catalog(process.env.TMDB_READ_TOKEN)
  app.requestTimeout = 20000
  app.listen(8787, '127.0.0.1', () => console.log('Luma Cine · 127.0.0.1:8787'))
}
