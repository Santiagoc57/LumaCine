import test from 'node:test'
import assert from 'node:assert/strict'
import {handle,requestURL,typeOfCredential} from './worker.mjs'

const token = 'eyJmock.payload.signature', key = 'b'.repeat(32)
const limit = {limit: async()=>({success:true})}
const env = {PER_CLIENT:limit, BUDGET:limit, TMDB_CREDENTIAL:token}
const search = {action:'search', language:'es-ES', title:'Duna', year:1984, page:2}
const req = (input, headers={})=>new Request('https://worker.invalid/movies',{
  method:'POST',headers:{'Content-Type':'application/json',...headers},body:JSON.stringify(input)
})
test('fixed endpoint, explicit title, year, language and page, no account requests',()=>{
  const url=requestURL(search)
  assert.equal(url.origin,'https://api.themoviedb.org')
  assert.equal(url.pathname,'/3/search/movie')
  assert.deepEqual(Object.fromEntries(url.searchParams),{query:'Duna', page:'2', include_adult:'false',primary_release_year:'1984',language:'es-ES'})
  for(const extra of [{action:'watchlist'},{url:'https://example.com'},{session_id:'test'}, {year:'1984'},
    {page:501},{page:0},{title:' '},{language:'en'},{title:'X'.repeat(161)}]) assert.equal(requestURL({...search,...extra}), null)
  assert.equal(requestURL({action:'film',language:'es-ES',id:0}),null)
})
test('accept application credentials only at the worker, use minimal movie metadata', async()=>{
  assert.equal(typeOfCredential('fake'), null)
  for (const secret of [key,token]) {
    const r=await handle(req(search),{...env,TMDB_CREDENTIAL:secret},async(url,options)=>{
      assert.equal(options.method,'GET')
      assert.equal(options.redirect,'manual')
      assert.equal(options.headers.authorization,secret===token ? 'Bearer '+token : undefined)
      assert.equal(url.searchParams.get('api_key'),secret===key ? key : null)
      return Response.json({total_pages:720,results:[{id:841,title:'Duna',other:secret},{id:1,adult:true},{id:-1}]})
    })
    assert.equal(r.status,200)
    assert.equal(r.headers.get('cache-control'),'no-store')
    assert.deepEqual(await r.json(),{results:[{id:841,title:'Duna'}],page:2,total_pages:500})
  }
})
test('prefer localized trailer, verify movie identity, discard crew data',async()=>{
  const film = {action:'film',id:841,language:'es-ES'}
  const videos={results:['en','es'].map(lang=>({key:lang+'123456789',site:'YouTube',type:'Trailer',iso_639_1:lang}))}
  const credits={crew:[{name:'Lynch',job:'Director'},{job:'Writer',name:'Other'}]}
  const get=id=>handle(req(film),env,async()=>Response.json({id,credits,videos}))
  assert.deepEqual(await (await get(841)).json(),{id:841,trailer:'es123456789',director:'Lynch'})
  assert.equal((await get(2)).status,502)
})
test('deny malformed requests, closed if secret missing, throttle before upstream',async()=>{
  let count=0
  const blocked = {limit:async()=>({success:false})}
  for (const [request,config,expected] of [
    [req(search),{TMDB_CREDENTIAL:undefined},503],[req(search),{PER_CLIENT:blocked},429],
    [req(search),{BUDGET:blocked},429],[req({}),{},400],[req('x'.repeat(2100)),{},413],
    [req(search,{origin:'https://example.org'}),{},415],[new Request('https://worker.invalid/catalog'),{},404]
  ]) assert.equal((await handle(request,{...env,...config},()=>{count++})).status,expected)
  assert.equal(count,0)
})
test('no upstream error, secrets or redirects leak to the app',async()=>{
  for (const [fn,status] of [
    [()=>Response.redirect('https://example.org/'),502],
    [()=>new Response(token,{status:401}),502],[()=>new Response(key,{status:429}),429],
    [()=>Response.json({results:[{id:22,title:token}]}),502],[()=>{throw Error(token)},502]
  ]) {
    const res=await handle(req(search),env,fn)
    assert.equal(res.status,status)
    assert.deepEqual(await res.json(),{})
  }
})

const movie = {action:'film', id:841, language:'es-ES', region:'CO'}
const provider = {provider_id:8,provider_name:'Netflix',unused:'drop'}
const availability = data => handle(req(movie),env,async url=>{
  assert.equal(url.searchParams.get('append_to_response'),'videos,credits,watch/providers')
  return Response.json({id:841, runtime:137, 'watch/providers':data})
}).then(r=>r.json())

test('only this country, no cross-mode merge or arbitrary links',async()=>{
  const row = await availability({id:841, results:{
    US:{flatrate:[{provider_id:9,provider_name:'US'}]},
    CO:{flatrate:[provider,provider],rent:[{provider_id:2,provider_name:'Apple TV'}],
        free:[provider],ads:[provider],buy:[{provider_id:0,provider_name:'ignore'}],
        link:'https://example.org/'}
  }})
  assert.deepEqual(row.offers,{region:'CO',flatrate:[{id:8,name:'Netflix'}],free:[{id:8,name:'Netflix'}],
    ads:[{id:8,name:'Netflix'}],rent:[{id:2,name:'Apple TV'}],buy:[]})
  assert.equal(row.runtime,137)
})
test('missing or mismatched provider info does not break a film, empty country has no offers',async()=>{
  for(const bad of [null,{}, {id:99,results:{CO:{flatrate:[provider]}}},{results:{CO:{rent:42}}}]) {
    const card=await availability(bad)
    assert.equal(card.offers,null)
    assert.equal(card.id,841)
  }
  const card=await availability({id:841,results:{ES:{flatrate:[provider]}}})
  assert.deepEqual(card.offers,{region:'CO',flatrate:[],rent:[],buy:[],ads:[],free:[]})
})
test('regional subscription search only accepts bounded IDs, country, page and time',async()=>{
  const services={action:'services',region:'CO',language:'es-ES'}
  const discover={...services,action:'discover',providers:[8,2,8],maxMinutes:90,page:1}
  const response=await handle(req(services),env,async url=>{
    assert.equal(url.pathname,'/3/watch/providers/movie')
    assert.equal(url.searchParams.get('watch_region'),'CO')
    return Response.json({results:[provider,provider,null]})
  })
  assert.deepEqual(await response.json(),{region:'CO',services:[{id:8,name:'Netflix'}]})
  const url=requestURL(discover)
  assert.equal(url.pathname,'/3/discover/movie')
  assert.equal(url.searchParams.get('with_watch_monetization_types'),'flatrate')
  assert.equal(url.searchParams.get('watch_region'),'CO')
  assert.equal(url.searchParams.get('with_watch_providers'),'8|2')
  assert.equal(url.searchParams.get('with_runtime.lte'),'90')
  for(const input of [{...movie,region:'ZZ'},{...movie,region:'CO&foo=2'},{...services,region:'co'},
      {...services,account:'123'},...[{providers:[]},{providers:[1,'2']},{page:6},{maxMinutes:-1},{providers:Array(17).fill(2)},
      {providers:[-1]},{providers:['8&region=US']},{session:'fake'}].map(v=>({...discover,...v}))]) {
    assert.equal(requestURL(input),null)
  }
})
