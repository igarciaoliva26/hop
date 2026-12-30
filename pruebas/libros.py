"""Los títulos de capítulo, según cómo los traiga cada libro: tiene que quedar uno solo. Usa la demo ya hecha: python3 pruebas/libros.py /ruta/app.html"""
import sys
from playwright.sync_api import sync_playwright
L='<p>'+'Texto largo del capítulo para que cuente como párrafo de verdad. '*4+'</p>'
CASOS=[('1. La casa','<h1>1</h1><h2>La casa</h2>','1|La casa'),('La casa','<h1>La casa</h1><p>La casa</p>','La casa'),('La casa','<p><b>LA CASA</b></p>','LA CASA'),('La casa','','La casa'),
('Capítulo 1: La casa','<p>Capítulo 1</p><p>La casa</p>','Capítulo 1|La casa'),('Capítulo 1','<div><div><p></p><p>CAPÍTULO 1</p></div></div>','CAPÍTULO 1'),('Capítulo 1. La casa','<h1>Capítulo 1. La casa</h1><p>Capítulo 1</p><p>La casa</p>','Capítulo 1|La casa'),
('La casa','<h2>Capítulo 1</h2><h2>Capítulo 1</h2><h3>La casa</h3>','Capítulo 1|La casa'),('La casa','<p>PRIMERA PARTE</p><h1>La casa</h1>','PRIMERA PARTE|La casa'),('La casa','<p>1 - La casa</p>','1 - La casa'),
('Tres','<p>—No.</p><p>—No.</p>','Tres|—No.|—No.'),('Lámina','<img src="x">','')]
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=393,height=873)); mal=0; g.goto('file://'+sys.argv[1]); g.wait_for_timeout(600)
    for nom,h,quiero in CASOS:
        r=g.evaluate("([n,h])=>{const t=document.createElement('div');t.innerHTML=h;titula(t,n);return [...t.querySelectorAll('p,h1,h2,h3')].map(x=>x.textContent.trim()).filter(x=>x&&x.length<120).join('|')}",[nom,h+(L if 'img' not in h else '')])
        if r!=quiero: mal+=1; print('MAL',repr(h),'->',r,'| quería',quiero)
    for fondo in ('negro','papel','claro'):
        g.evaluate("(f)=>{LET.fondo=f;abreLibro(S.lecturas.find(x=>x.t.includes('Olmos')),2)}",fondo); g.wait_for_timeout(700)
        t=g.evaluate("[...document.querySelectorAll('.bt img')].map(x=>x.classList.contains('tinta'))")
        if t!=[True]: mal+=1; print('MAL dibujo sin reconocer',t)
        g.screenshot(path='/tmp/li_%s.png'%fondo); g.evaluate('B.n=1;aPag(0,false)'); g.wait_for_timeout(200); g.screenshot(path='/tmp/li_%s2.png'%fondo)
    g.evaluate("LET.fondo='negro';abreLibro(S.lecturas.find(x=>x.t.includes('Olmos')),3)"); g.wait_for_timeout(700)
    if g.evaluate("document.querySelector('.bt img.tinta')"): mal+=1; print('MAL una lámina en color se invierte')
    g.screenshot(path='/tmp/li_color.png'); print('libros:',len(CASOS)+4-mal,'de',len(CASOS)+4)
# Un capítulo con varios estilos, como los de las novelas con mensajes de sistema
import json
CSS='''body{margin:5%;font-family:"Minion"} p{margin:0;text-indent:1.2em;text-align:justify;font-size:1em} .avi{font-family:"Open Sans",sans-serif;font-weight:bold;text-align:center;text-indent:0;margin:1em 0} .dat{font-family:Arial;text-indent:0;margin-left:2em;text-align:left}
.caja{border:1px solid #333;background:#ddd;margin:1em 0} .chat{font-family:"Courier New",monospace;font-size:.85em;text-indent:0} .oc{display:none} .car{color:#c00} .it{font-style:italic;margin:1em 2em} .vers{font-variant:small-caps} span.g{font-size:1.4em}'''
P='<p>El suelo tembló. Llevábamos <i>horas</i> esperando y nadie se había atrevido a decir en voz alta lo que todos pensábamos: que aquella puerta no iba a abrirse sola, por mucho que la mirásemos.</p>'
CAP='<p class="im0"><img src="%s" alt=""></p><p class="avi">Bienvenido, viajero, al tercer nivel</p><p class="dat">Visitas: 13 millones</p><p class="dat">Puesto: 3</p><p class="oc">OCULTO</p>'%("data:image/svg+xml,<svg xmlns='http://www.w3.org/2000/svg' width='600' height='120'><rect width='600' height='120' fill='white'/><text x='60' y='90' font-size='80' font-family='sans-serif'>1 |</text></svg>")+P+'<div class="caja"><p class="avi">Nuevo logro</p><p class="chat">Has abierto <span class="car">una puerta</span> con la cabeza.</p></div>'+P*2+'<p class="it">Querido diario: hoy tampoco.</p><p><span class="vers">Marta</span> cerró el libro.</p>'+P*5
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=393,height=873)); err=[]; g.on('pageerror',lambda e:err.append(str(e))); g.goto('file://'+sys.argv[1]); g.wait_for_timeout(600)
    g.evaluate("(x)=>{window.textoDemo=()=>x;const o=S.lecturas.find(x=>x.t.includes('Olmos'));o.caps[0][0]='Capítulo 1';abreLibro(o,0)}",json.dumps([[CSS+'.todo{margin:0 1% 0 9%}','','','<div class="todo">'+CAP+P*30+'</div>']])); g.wait_for_timeout(700); g.screenshot(path='/tmp/li_estilos.png')
    r=g.evaluate("""(()=>{const t=document.querySelector('.bt'),q=(x)=>[...t.querySelectorAll('p')].find(e=>e.textContent.includes(x)),c=(x)=>getComputedStyle(q(x));return {titulo:!!t.querySelector('.ct'),oculto:t.textContent.includes('OCULTO'),normal:q('El suelo').getAttribute('style'),aviso:[c('Bienvenido').textAlign,c('Bienvenido').fontWeight,c('Bienvenido').fontFamily],dato:c('Visitas').textIndent,chat:c('Has abierto').fontFamily,caja:getComputedStyle(q('Nuevo logro').parentNode).borderTopWidth,clases:t.querySelectorAll('[class=avi],[id]').length}})()""")
    bien=not r['titulo'] and not r['oculto'] and r['normal'] in (None,'text-align: justify;') and r['aviso'][:2]==['center','700'] and 'Roboto' in r['aviso'][2] and r['dato']=='0px' and r['chat']=='monospace' and r['caja']=='1px' and not r['clases'] and not err
    g.add_style_tag(content='#b{right:.45px}'); g.evaluate('compon();B.n=B.tot-2;aPag(0,false)'); g.wait_for_timeout(200)
    h=g.evaluate("(()=>{const w=document.querySelector('.bw').getBoundingClientRect(),l=[...document.querySelectorAll('.bt p')].flatMap(p=>[...p.getClientRects()]).filter(r=>r.left>=0&&r.left<300);return [B.n,Math.min(...l.map(r=>r.left))-w.left,w.right-Math.max(...l.map(r=>r.right))]})()")
    if h[0]<4 or abs(h[1]-20)>.2 or abs(h[2]-20)>.2: bien=False; r=h
    g.evaluate("B.n=0;aPag(0,false);$('b').classList.remove('no')"); g.wait_for_timeout(300); g.screenshot(path='/tmp/li_barra.png'); 
    print('estilos:','bien' if bien else 'MAL %s %s'%(r,err))
    g.evaluate("cierraLibro();pest('biblioteca')"); g.wait_for_timeout(600); g.screenshot(path='/tmp/li_bib.png'); g.locator('section:has-text("Lectura")').last.scroll_into_view_if_needed(); g.wait_for_timeout(300); g.screenshot(path='/tmp/li_bib2.png')
    g.set_viewport_size(dict(width=873,height=393)); g.evaluate("abreVer(S.obras.find(o=>o.k==='serie').caps.find(c=>c[0]>=0)[0])"); g.wait_for_timeout(700); g.evaluate("mandos(true)"); g.click('[data-j=panel]'); g.wait_for_timeout(400); g.click('[data-j=mas3]'); g.wait_for_timeout(300); g.screenshot(path='/tmp/li_v.png')
# La letra del libro: se sirve como en la app, desde hop.invalid
LETRA='/usr/share/fonts/truetype/dejavu/DejaVuSerif.ttf'
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=393,height=873)); app=open(sys.argv[1],'rb').read(); ped=[]
    def sirve(r):
        u=r.request.url
        if u.endswith('index.html'): r.fulfill(body=app,content_type='text/html; charset=utf-8')
        elif 'libro/' in u: ped.append(u); r.fulfill(body=open(LETRA,'rb').read(),content_type='font/ttf')
        else: r.fulfill(status=404,body='')
    g.route('**/*',sirve); g.goto('https://hop.invalid/index.html'); g.wait_for_timeout(600)
    g.evaluate("(x)=>{window.textoDemo=()=>x;abreLibro(S.lecturas.find(x=>x.t.includes('Olmos')),0)}",json.dumps([["@font-face{font-family:'Minion';src:url(\"libro/a/f.ttf\")}"+CSS,'','',CAP]])); g.wait_for_timeout(900)
    r=g.evaluate("[letraPon(),document.fonts.check(\"19px 'lib minion'\"),[...document.fonts].filter(f=>f.family.includes('minion')).map(f=>f.status).join(),getComputedStyle([...document.querySelectorAll('.bt p')].find(e=>e.textContent.includes('El suelo'))).fontFamily]")
    g.evaluate("$('b').classList.remove('no');BH.letra()"); g.wait_for_timeout(400); g.screenshot(path='/tmp/li_letra.png')
    print('letra del libro:','bien' if r[1] and r[2]=='loaded' and 'minion' in r[3] and ped else 'MAL %s %s'%(r,ped))
