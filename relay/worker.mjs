export default {
  async fetch(req,env) {
    const respond=(status,body=null)=>new Response(body,{status,headers:{"Cache-Control":"no-store","Content-Type":"application/octet-stream"}})
    if (!env.ACCESS || req.headers.get('authorization')!=='Bearer '+env.ACCESS) return respond(403)
    const path=new URL(req.url).pathname
    if(path==='/health' && req.method==='GET') return respond(200,'Atelier52')
    if(!/^\/[a-f0-9]{64}$/.test(path)) return respond(400)
    const key=path.slice(1)
    if(req.method==='GET'){
      const content=await env.BOX.get(key,'stream')
      return content ? respond(200,content) : respond(404)
    }
    if(req.method!=='PUT') return respond(405)
    const n=Number(req.headers.get('content-length'))
    if(!Number.isInteger(n)||n<28||n>3200000)return respond(413)
    const bytes=await req.arrayBuffer()
    if(bytes.byteLength!==n)return respond(400)
    await env.BOX.put(key,bytes,{expirationTtl:604800})
    return respond(204)
  }
}
