"""Monta la app real (assets/index.html) en una página para probarla en el navegador, con datos inventados."""
import json,sys,os
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
from pantallas import E,html
from urllib.parse import quote
F={'Dark':('#16262B','#4E8A8C','M54 40a44 44 0 0 1 44 44v72H10V84a44 44 0 0 1 44-44z'),'Fargo':('#3B4A55','#C9D6DC','M0 156v-50l108-14v64zM48 40h12v56H48z'),'Severance':('#DDE8E4','#2E6E62','M20 30h68v40H20zM20 86h68v40H20z'),'Mindhunter':('#4A3B2C','#C08A4E','M20 50h68v8H20zM20 76h50v8H20zM20 102h60v8H20z'),'Westworld':('#5A3414','#F0A040','M54 40l40 90H14z'),
'Dr. Stone':('#2F4A2C','#C9D86A','M54 34l34 40-14 52H34L20 74z'),'Monster':('#4A2230','#D8707F','M54 36a34 34 0 1 1 0 68 34 34 0 0 1 0-68z'),'Frieren':('#BFD5E4','#4F6F8F','M0 156v-60q54-40 108 0v60z'),'Dune':('#C98A4B','#6E3F1E','M0 156V104q40-34 70-10t38-6v68z'),'Heat':('#17324F','#5E93C4','M0 156v-40h20V70h22v46h14V50h20v66h32v40z'),'Your Name':('#24457A','#F2B8A0','M0 156V120l108-60v96z'),'Vagabond':('#E6E2DA','#23262F','M12 130L84 18l8 6-66 112z')}
for o in E['obras']+E['lecturas']:
    o['t']=o['t'].replace(' <b>','')
    a,b,p=F.get(o['t'],('#2B2F39','#A9AEB9','M20 40h68v76H20z'))
    svg=lambda vb:'data:image/svg+xml,'+quote(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" width="{vb.split()[2]}" height="{vb.split()[3]}"><rect width="300" height="200" fill="{a}"/><path d="{p}" fill="{b}"'+(' transform="translate(96 20)"' if vb.startswith('0 0 300') else '')+'/></svg>')
    o['img']=svg('0 0 108 156'); o['fondo']=svg('0 0 300 160')
E['propio']=E['demo']=True; E['ajustes']['manga']='Libros/Manga · 37 tomos'
E['lecturas'][0].update(uni='tomo',d='Tomo 5, página 62',vistos=4,total=37,quedan=33,fin=208,sen='manga',caps=[[i,'Tomo %d'%i,[24,18,21,20][i%4],0 if i!=5 else 8,1 if i<5 else 0] for i in range(1,38)])
E['lecturas'][0]['d']='Tomo 5, página 9'
E['abiertas']=[]; E['ajustes']['clave']=True; E['ajustes']['peli']='Movies/Pelis'
falso='''<script>
const E=__E__;
const av=(s)=>{let t=document.getElementById('av');if(!t){t=document.createElement('div');t.id='av';t.setAttribute('role','status');t.style.cssText='position:fixed;left:24px;right:24px;bottom:84px;padding:12px 16px;border-radius:16px;background:#F2F3EE;color:#101216;font-size:14px;line-height:19px;z-index:40';document.body.append(t)}t.textContent=s;t.hidden=false;clearTimeout(av.t);av.t=setTimeout(()=>t.hidden=true,2600)};
const ob=(g)=>E.obras.find((o)=>o.g===g),manda=()=>setTimeout(()=>llega(JSON.parse(JSON.stringify(E))),0);
const recalcula=(o)=>{o.vistos=o.caps.filter((c)=>c[5]).length;o.quedan=o.caps.length-o.vistos;const u=Math.max(0,...o.caps.filter((c)=>c[5]).map((c)=>c[2])),s=o.caps.find((c)=>c[0]>=0&&!c[5]&&(o.k==='peli'||c[2]>u||c[4]>60000));if(s){o.sig=s[0]}else delete o.sig;const f=o.caps.filter((c)=>c[0]<0&&!c[5]&&c[2]>u);if(f.length&&o.k!=='peli')Object.assign(o.falta=o.falta||{by:0,dias:0},{n:f.length,c:f[0][2]});else delete o.falta;o.ult=E.ahora};
const deMovil={subtitulo:'En el móvil eliges el archivo de subtítulos',leer:'En el móvil se abre Mihon',carpeta:'En el móvil eliges la carpeta',copiar:'En el móvil se guarda la copia en tu carpeta',restaurar:'En el móvil eliges la copia',tmdb:'En el móvil se abre themoviedb.org',borrar:'En el móvil Android te pide confirmar el borrado',corregir:'En el móvil se corrige el nombre',permiso:''};
const lec=(g)=>E.lecturas.find((o)=>o.g===g),cuentaL=(o)=>{o.vistos=o.caps.filter((c)=>c[4]).length;o.quedan=o.caps.length-o.vistos;const c=o.caps.find((x)=>!x[4]);o.d=c?c[1]+(c[3]?', página '+(c[3]+1):''):'Al día';o.ult=E.ahora};
// Páginas inventadas: viñetas al azar, siempre las mismas para cada tomo y página
window.pagDemo=(id,n)=>{let s=id*7919+n*104729+13;const z=(a=1)=>{s=(s*1103515245+12345)%2147483648;return s/2147483648*a},W=1000,H=1450,m=40,e=18;let d='',k=0;
const vin=(x,y,w,h)=>{const c='c'+k++,t=Math.floor(z(5)),cx=x+w*(.3+z(.4)),by=y+h;let q='';
if(t===0){q=`<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="#fff"/>`;for(let i=0;i<64;i++){const a=i*.0982+z(.06),r=Math.min(w,h)*(.28+z(.12));q+=`<path d="M${cx+Math.cos(a)*r} ${y+h/2+Math.sin(a)*r}L${cx+Math.cos(a)*1500} ${y+h/2+Math.sin(a)*1500}" stroke="#111" stroke-width="${2+z(9)}"/>`}q+=`<circle cx="${cx}" cy="${y+h/2}" r="${Math.min(w,h)*.13}" fill="#111"/>`}
else if(t===1){q=`<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="#141414"/><circle cx="${cx}" cy="${y+h*.32}" r="${Math.min(w,h)*.17}" fill="#f4f4f4"/><path d="M${x} ${by}V${y+h*.74}l${w*.25} ${-h*.18} ${w*.2} ${h*.12} ${w*.25} ${-h*.2} ${w*.3} ${h*.24}V${by}z" fill="#555"/>`}
else if(t===2){q=`<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="#eee"/><path d="M${x} ${by}V${y+h*.6}q${w*.3} ${-h*.5} ${w*.55} ${-h*.08}t${w*.45} ${h*.02}V${by}z" fill="#bbb"/><path d="M${x} ${by}v${-h*.2}q${w*.5} ${-h*.12} ${w} ${h*.02}V${by}z" fill="#222"/><path d="M${cx} ${by-h*.16}v${-h*.26}m-18 0h36" stroke="#111" stroke-width="12"/>`}
else{const r=Math.min(w,h)*.2,cy=y+h*.46;q=`<rect x="${x}" y="${y}" width="${w}" height="${h}" fill="${t===3?'#fff':'#ccc'}"/><path d="M${cx-r*2} ${by}q${r*.3} ${-h*.3} ${r*2} ${-h*.32}t${r*2} ${h*.32}z" fill="#222"/><ellipse cx="${cx}" cy="${cy}" rx="${r*.8}" ry="${r}" fill="#fff" stroke="#111" stroke-width="6"/><path d="M${cx-r} ${cy}q${-r*.1} ${-r*1.500} ${r} ${-r*1.400}t${r} ${r*1.400}q${-r*.5} ${-r*.8} ${-r} ${-r*.7}t${-r} ${r*.7}z" fill="#111"/><path d="M${cx-r*.4} ${cy+r*.12}h${r*.25}M${cx+r*.18} ${cy+r*.12}h${r*.25}M${cx-r*.15} ${cy+r*.6}h${r*.3}" stroke="#111" stroke-width="7"/>`;
const bx=x+w*(cx>x+w/2?.2:.78),bw=Math.min(105,w*.17);q+=`<ellipse cx="${bx}" cy="${y+h*.24}" rx="${bw}" ry="${bw*.8}" fill="#fff" stroke="#111" stroke-width="5"/>`;for(let i=-1;i<2;i++)q+=`<path d="M${bx-bw*.5} ${y+h*.24+i*24}h${bw*(.6+z(.4))}" stroke="#777" stroke-width="7"/>`}
d+=`<clipPath id="${c}"><rect x="${x}" y="${y}" width="${w}" height="${h}"/></clipPath><g clip-path="url(#${c})">${q}</g><rect x="${x}" y="${y}" width="${w}" height="${h}" fill="none" stroke="#111" stroke-width="7"/>`};
if(n===0)vin(m,m,W-2*m,H-2*m-60);else{const f=[[.3,.4,.3],[.45,.55],[.36,.28,.36],[.55,.45]][Math.floor(z(4))];let y=m;const alto=H-2*m-50-e*(f.length-1);for(const a of f){const h=alto*a,c=z()<.35?1:2,p=c===1?1:.36+z(.28),w=W-2*m-(c-1)*e;vin(m,y,w*p,h);if(c===2)vin(m+w*p+e,y,w*(1-p),h);y+=h+e}}
return 'data:image/svg+xml,'+encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" width="${W}" height="${H}" viewBox="0 0 ${W} ${H}"><rect width="${W}" height="${H}" fill="#fff"/>${d}<text x="500" y="${H-28}" font-family="sans-serif" font-size="26" text-anchor="middle" fill="#111">${n+1}</text></svg>`)};
const hace={pantalla(m){parent.postMessage({hop:m},'*');margenes(m==='video'?0:38,m==='video'?0:24)},motor(){},sitio(g,t,c,m){const o=ob(g),x=o.caps.find((y)=>y[1]===t&&y[2]===c&&y[0]>=0);if(!x[5])x[4]=m;x[6]=E.ahora;recalcula(o);manda()},
pagina(g,i,n){const o=lec(g);if(!o.caps[i][4])o.caps[i][3]=n;cuentaL(o);manda()},leido(g,i,v){const o=lec(g);o.caps[i][4]=v?1:0;o.caps[i][3]=0;cuentaL(o);manda()},sentido(g,s){lec(g).sen=s},lista(){margenes(38,24);manda()},portapapeles(){},abierta(k){E.abiertas.push(k)},clave(c){claveLista(/^[0-9a-f]{32}$/i.test(c)?null:'Esa no es: la clave tiene 32 letras y números')},
desear(t,k,si){E.deseos=E.deseos.filter((d)=>d[0]!==t);if(si){E.deseos.unshift([t,k]);E.recs=E.recs.filter((r)=>r.t!==t)}manda()},abandonar(g,si){ob(g).ab=si?E.ahora:0;manda()},
marcar(g,t,c,v){const o=ob(g);for(const x of o.caps)if(x[1]===t&&x[2]===c){x[5]=v?1:0;x[4]=0;x[6]=E.ahora}recalcula(o);manda()},anteriores(g,t,c){const o=ob(g);for(const x of o.caps)if(x[2]<c){x[5]=1;x[6]=E.ahora}recalcula(o);manda()},
ajuste(k,v){if(k==='umbral')E.ajustes.umbral=+v;if(k==='catalogo')E.ajustes.catalogo=v==='1';manda()},
apuntar(c,t,d,m,i){E.ratos.push([Date.now(),c,t,d,+i,m*60000,'manual']);E.ratos.sort((a,b)=>b[4]-a[4]);manda()},borrarRato(i){E.ratos=E.ratos.filter((r)=>String(r[0])!==i);manda()},
buscar(q){q=q.toLowerCase();const n=(q.match(/(\\d+) *min/)||[])[1],k=/anime/.test(q)?'anime':/peli/.test(q)?'peli':/serie/.test(q)?'serie':'',c=/cort/.test(q)?(k==='peli'?100:30):+n||0;const p=E.obras.find((o)=>q.includes(o.t.toLowerCase()));return JSON.stringify(p?[p.g]:E.obras.filter((o)=>{const s=o.caps.find((x)=>x[0]===o.sig);return s&&!o.ab&&(!k||o.k===k)&&(!c||(s[3]-s[4])<=c*60000)}).map((o)=>o.g))}};
window.P=new Proxy({},{get:(_,k)=>(...a)=>hace[k]?hace[k](...a):av(deMovil[k]||'Esto solo funciona en el móvil')});
</script>
'''.replace('__E__',json.dumps(E,ensure_ascii=False).replace('</','<\\/'))
app=html.replace("<script>\n'use strict';",falso+"<script>\n'use strict';",1); assert falso in app
app=app.replace('sans-serif-condensed','Roboto Condensed').replace('<style>','<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Roboto:wght@400;500;700&family=Roboto+Condensed:wght@700&display=swap"><style>',1)
# Pantalla del Mi 11 Lite 5G: 1080 x 2400 px a 440 ppp son 393 x 873 puntos, a pantalla completa
fuera='''<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>Hop para probar</title><meta name="claude:search" content="Maqueta interactiva de Hop, una app de Android para llevar la cuenta de series, anime, pelis y manga. Es la app real a tamaño de pantalla de un Xiaomi Mi 11 Lite 5G, con datos inventados: se toca, se navega por sus pestañas y se prueban calendario, biblioteca, resumen y ajustes.">
<style>:root{color-scheme:dark}html,body{height:100%}body{margin:0;background:#C9CED6;overflow:hidden;font:500 13px/16px Roboto,system-ui,sans-serif;color:#F2F3EE}
#t{position:absolute;left:50%;top:50%;width:417px;height:897px;margin:-448.5px 0 0 -208.5px;border-radius:54px;background:#08090B;box-shadow:inset 0 0 0 2px #4A4E57,0 18px 50px rgba(16,18,22,.45)}
#p{position:absolute;left:12px;top:12px;width:393px;height:873px;border-radius:42px;overflow:hidden;background:#101216;display:flex;flex-direction:column}
#s{position:absolute;left:60px;right:26px;top:0;height:38px;display:flex;justify-content:space-between;align-items:center;pointer-events:none;text-shadow:0 0 4px #000}#g{position:absolute;left:142px;bottom:9px;width:108px;height:4px;border-radius:2px;background:#F2F3EE;pointer-events:none}#c{position:absolute;left:24px;top:9px;width:22px;height:22px;border-radius:11px;background:#000;box-shadow:inset 0 0 0 1px #2B2F39,inset 0 0 6px 2px #1E2A44}
iframe{flex:1;width:393px;border:0;display:block}
#t,#p{transition:width .3s,height .3s,margin .3s}
#t.video{width:897px;height:417px;margin:-208.5px 0 0 -448.5px}.video #p{width:873px;height:393px}.video iframe{width:873px}
.video #s,.video #g,.lector #s,.lector #g,.video .b{display:none}.video #c{left:9px;top:347px}
@media (prefers-reduced-motion:reduce){#t,#p{transition:none}}
.b{position:absolute;right:-3px;width:3px;border-radius:0 2px 2px 0;background:#4A4E57}</style></head>
<body><div id="t"><span class="b" style="top:190px;height:96px"></span><span class="b" style="top:316px;height:54px"></span><div id="p"><iframe title="Hop" src="app.html"></iframe><div id="s" aria-hidden="true"><span>11:00</span><span>87 %</span></div><i id="g" aria-hidden="true"></i><div id="c" aria-hidden="true"></div></div></div>
<script>const t=document.getElementById('t'),q=()=>{t.style.transform='scale('+(t.className==='video'?Math.min(1.25,(innerHeight-24)/417,(innerWidth-16)/897):Math.min(1,(innerHeight-24)/897,(innerWidth-16)/417))+')'};addEventListener('message',(e)=>{if(e.data&&typeof e.data.hop==='string'){t.className=e.data.hop;q()}});addEventListener('resize',q);q()</script></body></html>'''
d=sys.argv[1]; os.makedirs(d,exist_ok=True); open(d+'/index.html','w').write(fuera); open(d+'/app.html','w').write(app)
