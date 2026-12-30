import {test} from 'node:test'
import assert from 'node:assert/strict'
import {catalog, route} from './server.mjs'

test('ordinary discovery and account operations have different requirements', () => {
  for (const path of ['/trending/movie/week','/search/movie?query=Dune&language=en-US','/movie/841?append_to_response=videos,credits','/authentication/token/new']) {
    assert.equal(route({method:'GET', path}).origin,'https://api.themoviedb.org')
  }
  assert.equal(route({method:'GET',path:'/account'}),null)
  assert.ok(route({method:'GET',path:'/account?session_id=test'}))
  assert.ok(route({method:'POST',path:'/authentication/session/new',body:{request_token:'test'}}))
  assert.ok(route({method:'POST',path:'/account/7/watchlist?session_id=test',body:{media_id:841,media_type:'movie',watchlist:true}}))
  assert.ok(route({method:'DELETE',path:'/authentication/session',body:{session_id:'test'}}))
})

test('invalid configuration and unknown actions never reach the provider', () => {
  assert.throws(() => catalog(''))
  for (const path of ['/other', '/movie/1?api_key=invalid','/search/movie?callback=x','https://example.org/movie/1']) {
    assert.equal(route({method:'GET',path}),null)
  }
  assert.equal(route({method:'POST',path:'/account/7/watchlist',body:{}}),null)
})

test('local service keeps the application token server-side and does not cache sessions',async t => {
  const requests = []
  const app=catalog('local-test-value',async (url, opt) => {
    requests.push({url, opt})
    if (url.pathname.endsWith('/1')) return Response.json({error:'private'}, {status:401})
    return Response.json({results:[]})
  })
  await new Promise(ok => app.listen(0,'127.0.0.1',ok))
  t.after(()=>app.close())
  const post = (path) => fetch('http://127.0.0.1:'+app.address().port+'/catalog',{method:'POST',
    headers:{'content-type':'application/json'},body:JSON.stringify({method:'GET',path})})
  const res=await post('/trending/movie/week')
  assert.equal(res.status,200)
  assert.equal(res.headers.get('cache-control'),'private, no-store')
  assert.deepEqual(await res.json(),{results:[]})
  assert.equal(requests[0].opt.headers.authorization,'Bearer local-test-value')
  assert.equal(requests[0].opt.redirect,'error')
  assert.equal((await post('/other')).status,400)
  const failure=await post('/movie/1')
  assert.equal(failure.status,401)
  assert.deepEqual(await failure.json(),{})
  assert.equal(requests.length,2)
})
