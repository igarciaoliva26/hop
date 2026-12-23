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
E['abiertas']=[]; E['ajustes']['clave']=True; E['ajustes']['peli']='Movies/Pelis'
falso='''<script>
const E=__E__;
const av=(s)=>{let t=document.getElementById('av');if(!t){t=document.createElement('div');t.id='av';t.setAttribute('role','status');t.style.cssText='position:fixed;left:24px;right:24px;bottom:84px;padding:12px 16px;border-radius:16px;background:#F2F3EE;color:#101216;font-size:14px;line-height:19px;z-index:9';document.body.append(t)}t.textContent=s;t.hidden=false;clearTimeout(av.t);av.t=setTimeout(()=>t.hidden=true,2600)};
const ob=(g)=>E.obras.find((o)=>o.g===g),manda=()=>setTimeout(()=>llega(JSON.parse(JSON.stringify(E))),0);
const recalcula=(o)=>{o.vistos=o.caps.filter((c)=>c[5]).length;o.quedan=o.caps.length-o.vistos;const u=Math.max(0,...o.caps.filter((c)=>c[5]).map((c)=>c[2])),s=o.caps.find((c)=>c[0]>=0&&!c[5]&&(o.k==='peli'||c[2]>u||c[4]>60000));if(s){o.sig=s[0]}else delete o.sig;const f=o.caps.filter((c)=>c[0]<0&&!c[5]&&c[2]>u);if(f.length&&o.k!=='peli')Object.assign(o.falta=o.falta||{by:0,dias:0},{n:f.length,c:f[0][2]});else delete o.falta;o.ult=E.ahora};
const deMovil={ver:'En el móvil se abre Next Player en ese minuto',verCon:'En el móvil eliges con qué reproductor abrirlo',subtitulo:'En el móvil eliges el archivo de subtítulos',leer:'En el móvil se abre Mihon',carpeta:'En el móvil eliges la carpeta',copiar:'En el móvil se guarda la copia en tu carpeta',restaurar:'En el móvil eliges la copia',tmdb:'En el móvil se abre themoviedb.org',borrar:'En el móvil Android te pide confirmar el borrado',corregir:'En el móvil se corrige el nombre',permiso:''};
const hace={lista(){margenes(38,24);manda()},portapapeles(){},abierta(k){E.abiertas.push(k)},clave(c){claveLista(/^[0-9a-f]{32}$/i.test(c)?null:'Esa no es: la clave tiene 32 letras y números')},
desear(t,k,si){E.deseos=E.deseos.filter((d)=>d[0]!==t);if(si){E.deseos.unshift([t,k]);E.recs=E.recs.filter((r)=>r.t!==t)}manda()},abandonar(g,si){ob(g).ab=si?E.ahora:0;manda()},
marcar(g,t,c,v){const o=ob(g);for(const x of o.caps)if(x[1]===t&&x[2]===c){x[5]=v?1:0;x[4]=0;x[6]=E.ahora}recalcula(o);manda()},anteriores(g,t,c){const o=ob(g);for(const x of o.caps)if(x[2]<c){x[5]=1;x[6]=E.ahora}recalcula(o);manda()},
ajuste(k,v){if(k==='umbral')E.ajustes.umbral=+v;if(k==='catalogo')E.ajustes.catalogo=v==='1';if(k==='reproductor')E.ajustes.reproductores.forEach((r)=>r[2]=r[0]===v);manda()},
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
.b{position:absolute;right:-3px;width:3px;border-radius:0 2px 2px 0;background:#4A4E57}</style></head>
<body><div id="t"><span class="b" style="top:190px;height:96px"></span><span class="b" style="top:316px;height:54px"></span><div id="p"><iframe title="Hop" src="app.html"></iframe><div id="s" aria-hidden="true"><span>11:00</span><span>87 %</span></div><i id="g" aria-hidden="true"></i><div id="c" aria-hidden="true"></div></div></div>
<script>const t=document.getElementById('t'),q=()=>{t.style.transform='scale('+Math.min(1,(innerHeight-24)/897,(innerWidth-16)/417)+')'};addEventListener('resize',q);q()</script></body></html>'''
d=sys.argv[1]; os.makedirs(d,exist_ok=True); open(d+'/index.html','w').write(fuera); open(d+'/app.html','w').write(app)
