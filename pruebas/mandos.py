"""Recorre el reproductor y el lector en la demo. Antes: python3 pruebas/demo.py /home/claude/hop-demo"""
from playwright.sync_api import sync_playwright
import re
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=1000,height=920)); er=[]
    g.on('pageerror',lambda e:er.append(str(e))); g.route('**/fonts.g*/**',lambda r:r.abort())
    g.goto('file:///home/claude/hop-demo/index.html'); g.wait_for_timeout(700); g.screenshot(path='/tmp/r0.png')
    f=g.frames[1]; n=0
    def foto():
        global n; n+=1; g.screenshot(path=f'/tmp/r{n}.png')
    def ok(c,q): 
        if not c: er.append('FALLA '+q)
    w=g.wait_for_timeout
    f.click('[aria-label="Seguir con Dark"]'); w(600); foto()
    ok(f.evaluate('innerWidth')==873,'apaisado'); f.click('[data-j=panel]'); w(350); foto(); f.click('[data-j=mas3]'); w(200); f.click('[data-j=ajusta]'); w(200); f.click('[data-j=solo]'); w(1900); g.screenshot(path='/tmp/raj.png'); ok('-4,0 s' in f.inner_text('.jx'),'recolocar'); f.click('[data-j=listo]'); f.evaluate('mandos(true)'); w(250); f.click('[data-j=panel]'); w(250); ok('Velocidad' not in f.inner_text('.jp'),'sin velocidad'); f.evaluate('atras()')
    f.evaluate('a(V.dur-40000)'); w(4200); foto(); ok(f.is_visible('.jn [data-j=sig]'),'botón siguiente')
    HR="/^\\d+:\\d\\d$/.test(document.querySelector('%s .reloj').textContent)"; ok(f.evaluate(HR%'#j') and not f.is_visible('#j .reloj'),'vídeo: hora solo con los mandos'); f.evaluate('mandos(true)'); w(250); ok(f.is_visible('#j .reloj'),'vídeo: hora con los mandos')
    f.click('.jn [data-j=sig]'); w(500); ok(f.evaluate('V.x[2]')==4,'pasa al 4'); ok(f.evaluate("S.obras[0].caps[2][5]")==1,'3 visto'); f.evaluate('a(V.dur-300)'); w(1500); foto(); ok(f.evaluate("V.fin&&S.obras[0].caps[3][5]===1"),'fin visto')
    f.click('.jn [data-j=sig]'); w(300); f.evaluate('a(V.dur)'); w(500); ok('No tienes el 6' in f.inner_text('#j'),'falta el 6'); foto(); f.click('.jn [data-j=sale]'); w(600); ok(f.evaluate('innerWidth')==393,'vuelve'); 
    f.click('[aria-label="Seguir con Dark"]'); w(4500); ok(f.evaluate("$('j').classList.contains('no')"),'se esconden'); f.click('#j',position=dict(x=430,y=200)); w(300); ok(not f.evaluate("$('j').classList.contains('no')"),'salen'); t=f.evaluate('V.t'); f.dblclick('#j',position=dict(x=800,y=120)); w(300); ok(f.evaluate('V.t')-t>9000,'doble toque'); f.click('[data-j=cerrojo]'); w(300); f.evaluate('atras()'); ok(f.evaluate('!!V'),'bloqueo'); f.click('.jl button'); f.evaluate('atras()'); w(500); ok(f.evaluate('!V'),'sale')
    f.evaluate("pest('biblioteca')"); w(500); f.click('section >> button:has-text("Vagabond")'); w(500); foto(); f.click('.gran'); w(500); foto(); ok(f.evaluate('L.n')==8,'página 9'); ok(g.is_visible('#s'),'manga: hora y batería siempre')
    f.click('#l',position=dict(x=30,y=400)); w(400); ok(f.evaluate('L.n')==9,'izquierda avanza'); f.click('#l',position=dict(x=196,y=400)); w(500); foto(); f.click('[data-l=sentido]'); w(300); foto(); f.click('[role=option]:has-text("Tira")'); w(500); ok(f.evaluate('L.n')==9,'tira conserva'); foto(); f.click('[data-l=sentido]'); w(300); f.click('[role=option]:has-text("Cómic")'); w(300)
    f.evaluate("$('l').classList.add('no')"); w(250); f.dblclick('#l',position=dict(x=196,y=300)); w(300); ok(f.evaluate('L.z')>2,'zoom'); f.evaluate('hojas()')
    bx=f.locator('#l').bounding_box(); g.mouse.move(bx['x']+300,bx['y']+400); g.mouse.down(); g.mouse.move(bx['x']+100,bx['y']+400,steps=5); g.mouse.up(); w(400); ok(f.evaluate('L.n')==10,'arrastrar')
    ok('quedan' not in f.inner_text('#l'),'manga sin tiempo')
    for i in range(30):
        if f.evaluate('L.n>=L.tot'): break
        f.evaluate('pagina(1)'); w(20)
    w(400); foto(); f.click('#l [data-l=sig]'); w(400); ok(f.evaluate('L.i')==5 and f.evaluate('L.n')==0,'tomo 6'); f.evaluate('atras()'); w(300); ok('5 de 37' in f.inner_text('#v'),'cuenta leídos'); f.evaluate("pest('hoy')"); w(500); foto()
    # el botón aprende
    f.evaluate("ver(S.obras.find((o)=>o.t==='Frieren'),S.obras.find((o)=>o.t==='Frieren').caps[0])"); w(400); ok(f.evaluate('V.des')==90000,'empieza en 90 s')
    for k in (150000,148000): f.evaluate('a(V.dur-%d)'%k); w(100); f.evaluate('mandos(true)'); f.click('.jc [data-j=sig]'); w(300)
    foto(); d=f.evaluate('V.des'); ok(148000<d<153000,'aprende %s'%d); f.evaluate('a(V.dur-140000)'); w(300); ok(f.is_visible('.jn'),'sale cuando toca')
    for k in range(4): f.evaluate('a(V.dur-V.des-300)'); w(900); f.click('.jn [data-j=sig]'); w(250)
    ok(abs(f.evaluate('V.des')-d)<3000,'no se va moviendo %s'%f.evaluate('V.des')); f.evaluate('a(60000)'); f.evaluate('mandos(true)'); f.click('.jc [data-j=sig]'); w(200); ok(abs(f.evaluate('V.des')-d)<3000,'un salto a mitad no cuenta'); f.evaluate('cierraVideo()'); w(500)
    # libros
    f.evaluate("pest('hoy')"); w(400); ok('Sigue leyendo' in f.inner_text('#v'),'hoy con lectura')
    f.evaluate("pest('biblioteca')"); w(400); f.evaluate("$('v').scrollTop=9999"); w(300); foto(); f.click('section >> button:has-text("Olmos")'); w(500); foto(); f.click('.gran'); w(500); foto()
    x0=f.evaluate('[B.i,B.n]'); ok(g.is_visible('#s'),'libro: hora y batería siempre'); f.click('#b',position=dict(x=360,y=400)); w(300); ok(f.evaluate('B.n')==x0[1]+1,'pasa página'); f.click('#b',position=dict(x=196,y=400)); w(300); foto(); f.click('[data-b=letra]'); w(300); fr=f.evaluate('B.f'); f.click('[data-b=mide][data-v="1"]'); f.click('[data-v=papel]'); w(300); foto(); ok(abs(f.evaluate('B.n/B.tot')-fr)<.06,'mantiene el sitio'); f.evaluate('atras()'); f.click('[data-b=indice]'); w(300); foto(); f.click('[data-b=va] >> nth=5'); w(300)
    ok(f.evaluate("(()=>{const t=document.querySelector('.bt');return Math.abs((t.scrollWidth+40)/innerWidth-B.tot)<.02})()"),'páginas exactas')
    w(200); g.screenshot(path='/tmp/rp.png'); ok(g.evaluate("document.getElementById('s').className")=='o','barra oscura sobre papel'); f.evaluate('pasaB(-1)'); w(250); ok(f.evaluate('B.i')==4 and f.evaluate('B.n===B.tot-1'),'atrás va al final del anterior'); f.evaluate('pasaB(1)'); 
    v0=f.evaluate('B.vel'); f.evaluate("B.i=0;B.f=0;capitula()")
    for k in range(12): f.evaluate("B.desde=Date.now()-60000;pasaB(1)")
    v1=f.evaluate('B.vel'); ok(v1<v0*.75,'aprende tu velocidad %s %s'%(v0,v1))
    for k in range(8): f.evaluate("B.desde=Date.now()-500;pasaB(1)")
    ok(f.evaluate('B.vel')==v1,'pasar de largo no cuenta'); f.evaluate("B.desde=Date.now()-3600000;pasaB(1)"); ok(f.evaluate('B.vel')==v1,'dejarlo quieto no cuenta')
    for i in range(200):
        if f.evaluate('B.fin'): break
        f.evaluate('pasaB(1)')
    w(300); ok('Has acabado' in f.inner_text('#b'),'fin del libro'); ok(g.evaluate("document.getElementById('s').className")=='','barra clara sobre panel'); f.click('.bp [data-b=sale]'); w(500); ok('100 %' in f.inner_text('#v'),'leído'); f.evaluate("pest('resumen')"); w(400); foto(); f.evaluate("pest('ajustes')"); w(400); ok('Carpeta de Hop' in f.inner_text('#v'),'ajustes')
    print(er or 'todo bien',n)
