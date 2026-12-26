import {readFileSync} from 'node:fs'
import {randomBytes,createCipheriv,createDecipheriv} from 'node:crypto'
import assert from 'node:assert/strict'
const [url,token]=readFileSync(process.argv[2],'utf8').trim().split('#')
// With --local, execute the same Worker against an in-memory KV substitute.
if(process.argv.includes('--local')){
  const worker=(await import('./worker.mjs')).default
  const values=new Map()
  const env={ACCESS:token,BOX:{
    get:async k=>values.get(k),
    put:async(k,b,opt)=>{assert.equal(opt.expirationTtl,604800);values.set(k,b)}
  }}
  globalThis.fetch=async (url,opt={})=>{
    const req=new Request(url,opt)
    if(opt.body)req.headers.set('content-length',String(opt.body.length))
    return worker.fetch(req,env)
  }
}
const headers={authorization:'Bearer '+token}
const id=randomBytes(32).toString('hex'), path=url+'/'+id
assert.equal((await fetch(path)).status,403)
console.log('Unauthorized read denied')
assert.equal(await (await fetch(url+'/health',{headers})).text(),'Atelier52')
const key=randomBytes(32), iv=randomBytes(12)
const enc=createCipheriv('aes-256-gcm',key,iv)
const sample=randomBytes(80000)
const body=Buffer.concat([iv,enc.update(sample),enc.final(),enc.getAuthTag()])
assert.equal((await fetch(path,{method:'PUT',headers,body})).status,204)
console.log('Encrypted upload accepted')
const r=await fetch(path,{headers})
assert.equal(r.status,200)
const bytes=Buffer.from(await r.arrayBuffer())
const dec=createDecipheriv('aes-256-gcm',key,bytes.subarray(0,12))
dec.setAuthTag(bytes.subarray(-16))
assert.deepEqual(Buffer.concat([dec.update(bytes.subarray(12,-16)),dec.final()]),sample)
console.log('Decrypted sample matches original')
