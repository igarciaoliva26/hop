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
        g.evaluate("(f)=>{LET.fondo=f;LET.tipo='serif';abreLibro(S.lecturas.find(x=>x.t.includes('Olmos')),2)}",fondo); g.wait_for_timeout(700)
        t=g.evaluate("[...document.querySelectorAll('.bt img')].map(x=>x.classList.contains('tinta'))")
        if t!=[True]: mal+=1; print('MAL dibujo sin reconocer',t)
        g.screenshot(path='/tmp/li_%s.png'%fondo); g.evaluate('B.n=1;aPag(0,false)'); g.wait_for_timeout(200); g.screenshot(path='/tmp/li_%s2.png'%fondo)
    g.evaluate("LET.fondo='negro';abreLibro(S.lecturas.find(x=>x.t.includes('Olmos')),3)"); g.wait_for_timeout(700)
    if g.evaluate("document.querySelector('.bt img.tinta')"): mal+=1; print('MAL una lámina en color se invierte')
    g.screenshot(path='/tmp/li_color.png'); print('libros:',len(CASOS)+4-mal,'de',len(CASOS)+4)
