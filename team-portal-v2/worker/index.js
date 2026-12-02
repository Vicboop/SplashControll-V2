const FIREBASE_PROJECT='__FIREBASE_PROJECT_ID__';
const encoder=new TextEncoder(),lifetime=8*3600000;
const styles=['Freestyle','Backstroke','Breaststroke','Butterfly','Medley','Open Water'];
class HttpError extends Error{constructor(status,message){super(message);this.status=status;}}
const fail=(status,message)=>{throw new HttpError(status,message);};
const json=(data,status=200,headers={})=>new Response(JSON.stringify(data),{status,headers:{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store',...headers}});
const hex=b=>Array.from(new Uint8Array(b),x=>x.toString(16).padStart(2,'0')).join('');
const random=()=>hex(crypto.getRandomValues(new Uint8Array(32)));
const digest=async s=>hex(await crypto.subtle.digest('SHA-256',encoder.encode(s)));
export async function passwordHash(password,salt){const key=await crypto.subtle.importKey('raw',encoder.encode(password),'PBKDF2',false,['deriveBits']);return hex(await crypto.subtle.deriveBits({name:'PBKDF2',hash:'SHA-256',iterations:100000,salt:encoder.encode(salt)},key,256));}
function equal(a,b){if(typeof a!=='string'||typeof b!=='string'||a.length!==b.length)return false;let d=0;for(let i=0;i<a.length;i++)d|=a.charCodeAt(i)^b.charCodeAt(i);return d===0;}
async function body(request){
 if(!request.headers.get('Content-Type')?.startsWith('application/json'))fail(415,'Pedido inválido.');const max=2*1024*1024;
 if(Number(request.headers.get('Content-Length'))>max)fail(413,'Pedido demasiado grande.');const reader=request.body?.getReader();if(!reader)fail(400,'Pedido vazio.');const chunks=[];let n=0;
 while(true){const {value,done}=await reader.read();if(done)break;n+=value.byteLength;if(n>max){await reader.cancel();fail(413,'Pedido demasiado grande.');}chunks.push(value);}
 const data=new Uint8Array(n);let offset=0;for(const chunk of chunks){data.set(chunk,offset);offset+=chunk.byteLength;}try{return JSON.parse(new TextDecoder().decode(data));}catch{fail(400,'Pedido inválido.');}
}
export async function authenticatedCoach(request,fetcher=fetch){
 const auth=request.headers.get('Authorization')||'';if(!/^Bearer [A-Za-z0-9_.-]+$/.test(auth))fail(401,'Inicia sessão na app.');let uid;
 try{uid=JSON.parse(atob(auth.slice(7).split('.')[1].replace(/-/g,'+').replace(/_/g,'/'))).sub;}catch{fail(401,'Sessão inválida.');}
 if(typeof uid!=='string'||!uid||uid.length>128)fail(401,'Sessão inválida.');
 const r=await fetcher('https://firestore.googleapis.com/v1/projects/'+FIREBASE_PROJECT+'/databases/(default)/documents/users/'+encodeURIComponent(uid),{headers:{Authorization:auth},signal:AbortSignal.timeout(12000)});
 if(!r.ok)fail(r.status>=500?503:401,'Não foi possível confirmar a sessão do treinador.');const doc=await r.json();if(doc.fields?.accountType?.stringValue!=='coach')fail(403,'Apenas o treinador pode gerir o link.');if(doc.fields?.isActive?.booleanValue===false||doc.fields?.isDeactivated?.booleanValue===true)fail(403,'Conta desativada.');return uid;
}
const text=(v,n)=>typeof v==='string'?v.trim().slice(0,n):'';
export function sanitizeSnapshot(input){if(!input||!Array.isArray(input.athletes)||input.athletes.length>2000)fail(400,'Equipa inválida.');let count=0;return {athletes:input.athletes.map(a=>{if(!a||!Array.isArray(a.times))fail(400,'Tempos inválidos.');count+=a.times.length;if(count>20000)fail(413,'Demasiados tempos.');return {id:text(a.id,128),name:text(a.name,160),times:a.times.filter(t=>t&&['training','race'].includes(t.kind)&&styles.includes(t.style)).map(t=>({kind:t.kind,style:t.style,distance:text(t.distance,24),time:text(t.time,32),date:text(t.date,48),title:text(t.title,200),comment:text(t.comment,2000)}))};})};}
export function scopeSnapshot(snapshot, athleteId, requireMatch=false, groupId=null) {
 const clean=sanitizeSnapshot(snapshot);
 if(groupId!==null){
  const group=snapshot?.group;
  if(!group||group.id!==groupId||!Array.isArray(group.athleteIds)){
   if(requireMatch)fail(400,'Escolhe um grupo válido.');
   return {athletes:[]};
  }
  if(group.athleteIds.length>2000||group.athleteIds.some(id=>typeof id!=='string'||id.length>128))fail(400,'Grupo inválido.');
  const ids=new Set(group.athleteIds);
  return {athletes:clean.athletes.filter(a=>ids.has(a.id)),group:{id:groupId,name:text(group.name,160),athleteIds:[...ids]}};
 }
 if(athleteId===null)return clean;
 const athletes=clean.athletes.filter(a=>a.id===athleteId);
 if(requireMatch&&athletes.length!==1)fail(400,'Escolhe um atleta válido da tua equipa.');
 return {athletes};
}
async function limit(db,bucket,max){const now=Date.now();const r=await db.prepare(`INSERT INTO attempts(bucket,count,expires_at) VALUES (?,1,?) ON CONFLICT(bucket) DO UPDATE SET count=CASE WHEN expires_at<=? THEN 1 ELSE count+1 END,expires_at=CASE WHEN expires_at<=? THEN excluded.expires_at ELSE expires_at END RETURNING count`).bind(bucket,now+900000,now,now).first();if(r.count>max)fail(429,'Demasiadas tentativas. Tenta novamente dentro de 15 minutos.');}
const cookie=(token='',age=0)=>'__Secure-team_session='+token+'; Path=/api/team/; HttpOnly; Secure; SameSite=Strict; Max-Age='+age;
function browserOrigin(request){const o=request.headers.get('Origin');if(o&&o!==new URL(request.url).origin||request.headers.get('Sec-Fetch-Site')==='cross-site')fail(403,'Origem inválida.');}
async function handle(request,env,ctx){
 const url=new URL(request.url);
 if(request.method==='GET'&&(url.pathname==='/'||/^\/t\/[a-f0-9]{64}$/.test(url.pathname)))return new Response(PAGE,{headers:{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store'}});
 if(url.pathname==='/health'&&request.method==='GET')return json({ok:true,version:'v2'});
 if(url.pathname==='/api/manage'){
  if(!['GET','POST','PUT','DELETE'].includes(request.method))fail(405,'Operação inválida.');browserOrigin(request);const uid=await authenticatedCoach(request),team=await env.DB.prepare('SELECT * FROM teams WHERE coach_id=?').bind(uid).first();
  const info=t=>t?{id:t.id,enabled:!!t.enabled,title:t.title,updatedAt:t.updated_at,athleteId:t.athlete_id??null,groupId:t.group_id??null,url:url.origin+'/t/'+t.id}:{id:'',enabled:false,title:'',url:'',updatedAt:0,athleteId:null,groupId:null};
  if(request.method==='GET')return json(info(team));
  if(request.method==='DELETE'){if(team)await env.DB.batch([env.DB.prepare('UPDATE teams SET enabled=0,version=version+1,snapshot=? WHERE coach_id=?').bind('{"athletes":[]}',uid),env.DB.prepare('DELETE FROM sessions WHERE team_id=?').bind(team.id)]);return json({...info(team),enabled:false});}
  const input=await body(request),title=text(input.title,120)||'Tempos partilhados',now=Date.now();
  if(request.method==='PUT'){
   if(!team?.enabled)fail(409,'A partilha está desativada.');
   const snapshot=JSON.stringify(scopeSnapshot(input.snapshot,team.athlete_id??null,false,team.group_id??null));
   await env.DB.prepare('UPDATE teams SET snapshot=?,updated_at=? WHERE coach_id=? AND enabled=1 AND version=?').bind(snapshot,now,uid,team.version).run();
   return json({...info(team),updatedAt:now});
  }
  const athleteId=input.athleteId??null,groupId=input.groupId??null;
  if((athleteId===null)===(groupId===null))fail(400,'Escolhe um grupo ou um atleta.');
  if(groupId!==null&&(typeof groupId!=='string'||!groupId.trim()||groupId.length>128))fail(400,'Escolhe um grupo válido.');
  if(athleteId!==null&&(typeof athleteId!=='string'||!athleteId.trim()||athleteId.length>128))fail(400,'Escolhe um atleta válido.');
  const snapshot=JSON.stringify(scopeSnapshot(input.snapshot,athleteId,true,groupId));
  if(typeof input.password!=='string'||input.password.length<10||input.password.length>128)fail(400,'Usa uma palavra-passe entre 10 e 128 caracteres.');
  const salt=random(),hash=await passwordHash(input.password,salt);
  const id=team&&(team.athlete_id??null)===athleteId&&(team.group_id??null)===groupId?team.id:random();
  await env.DB.batch([
   env.DB.prepare('DELETE FROM sessions WHERE team_id=?').bind(team?.id||id),
   env.DB.prepare(`INSERT INTO teams(id,coach_id,title,password_hash,salt,enabled,snapshot,updated_at,athlete_id,group_id) VALUES (?,?,?,?,?,1,?,?,?,?) ON CONFLICT(coach_id) DO UPDATE SET id=excluded.id,title=excluded.title,password_hash=excluded.password_hash,salt=excluded.salt,enabled=1,version=teams.version+1,snapshot=excluded.snapshot,updated_at=excluded.updated_at,athlete_id=excluded.athlete_id,group_id=excluded.group_id`).bind(id,uid,title,hash,salt,snapshot,now,athleteId,groupId)
  ]);
  return json({id,title,enabled:true,updatedAt:now,athleteId,groupId,url:url.origin+'/t/'+id});
 }
 const match=url.pathname.match(/^\/api\/team\/([a-f0-9]{64})\/(login|data|logout)$/);if(!match)fail(404,'Página não encontrada.');const [,id,action]=match,team=await env.DB.prepare('SELECT * FROM teams WHERE id=? AND enabled=1').bind(id).first();if(!team)fail(404,'Link indisponível. Contacta o treinador.');
 if(action==='login'&&request.method==='POST'){
  browserOrigin(request);await limit(env.DB,'ip:'+id+':'+await digest(request.headers.get('CF-Connecting-IP')||'unknown'),8);await limit(env.DB,'team:'+id,200);const input=await body(request);
  if(typeof input.password!=='string'||input.password.length>128||!equal(await passwordHash(input.password,team.salt),team.password_hash))fail(401,'Palavra-passe incorreta.');const token=random();
  await env.DB.prepare('INSERT INTO sessions(token_hash,team_id,version,expires_at) VALUES (?,?,?,?)').bind(await digest(token),id,team.version,Date.now()+lifetime).run();ctx.waitUntil(env.DB.batch([env.DB.prepare('DELETE FROM sessions WHERE expires_at<?').bind(Date.now()),env.DB.prepare('DELETE FROM attempts WHERE expires_at<?').bind(Date.now())]));return json({ok:true},200,{'Set-Cookie':cookie(token,lifetime/1000)});
 }
 const token=(request.headers.get('Cookie')||'').match(/(?:^|;\s*)__Secure-team_session=([a-f0-9]{64})(?:;|$)/)?.[1];
 if(action==='logout'&&request.method==='POST'){browserOrigin(request);if(token)await env.DB.prepare('DELETE FROM sessions WHERE token_hash=? AND team_id=?').bind(await digest(token),id).run();return json({ok:true},200,{'Set-Cookie':cookie()});}
 if(action!=='data'||request.method!=='GET')fail(405,'Operação inválida.');if(!token)fail(401,'Introduz a palavra-passe da equipa.');
 const session=await env.DB.prepare('SELECT token_hash FROM sessions WHERE token_hash=? AND team_id=? AND version=? AND expires_at>?').bind(await digest(token),id,team.version,Date.now()).first();if(!session)fail(401,'A sessão terminou. Introduz novamente a palavra-passe.');const exported=scopeSnapshot(JSON.parse(team.snapshot),team.athlete_id??null,false,team.group_id??null);return json({title:team.title,updatedAt:team.updated_at,scope:team.group_id?"group":team.athlete_id?"athlete":"team",groupName:exported.group?.name||'',athletes:exported.athletes});
}
export default {async fetch(request,env,ctx){let r;try{r=await handle(request,env,ctx);}catch(e){r=json({error:e instanceof HttpError?e.message:'Não foi possível concluir o pedido. Tenta novamente.'},e.status||500);}const h=new Headers(r.headers);h.set('X-Content-Type-Options','nosniff');h.set('Referrer-Policy','no-referrer');h.set('X-Frame-Options','DENY');h.set('Content-Security-Policy',"default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");return new Response(r.body,{status:r.status,headers:h});}};
const PAGE = __HTML__;
