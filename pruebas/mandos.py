"""Recorre el reproductor y el lector en la demo. Antes: python3 pruebas/demo.py /home/claude/hop-demo"""
from playwright.sync_api import sync_playwright
import re
with sync_playwright() as p:
    b=p.chromium.launch(); g=b.new_page(viewport=dict(width=1000,height=920)); er=[]
    g.on('pageerror',lambda e:er.append(str(e))); g.route('**/fonts.g*/**',lambda r:r.abort())
    g.goto('file:///home/claude/hop-demo/index.html'); g.wait_for_timeout(700)
    f=g.frames[1]; n=0
    def foto():
        global n; n+=1; g.screenshot(path=f'/tmp/r{n}.png')
    def ok(c,q): 
        if not c: er.append('FALLA '+q)
    w=g.wait_for_timeout
    f.click('[aria-label="Seguir con Dark"]'); w(600); foto()
    ok(f.evaluate('innerWidth')==873,'apaisado'); f.click('[data-j=panel]'); w(350); foto(); f.click('[data-v="1.5"]'); ok(f.evaluate('V.vel')==1.5,'vel'); f.evaluate('atras()')
    f.evaluate('a(V.dur-40000)'); w(4200); foto(); ok(f.is_visible('.jn [data-j=sig]'),'botón siguiente')
    f.click('.jn [data-j=sig]'); w(500); ok(f.evaluate('V.x[2]')==4,'pasa al 4'); ok(f.evaluate("S.obras[0].caps[2][5]")==1,'3 visto'); f.evaluate('a(V.dur-300)'); w(1500); foto(); ok(f.evaluate("V.fin&&S.obras[0].caps[3][5]===1"),'fin visto')
    f.click('.jn [data-j=sig]'); w(300); f.evaluate('a(V.dur)'); w(500); ok('No tienes el 6' in f.inner_text('#j'),'falta el 6'); foto(); f.click('.jn [data-j=sale]'); w(600); ok(f.evaluate('innerWidth')==393,'vuelve'); 
    f.click('[aria-label="Seguir con Dark"]'); w(4500); ok(f.evaluate("$('j').classList.contains('no')"),'se esconden'); f.click('#j',position=dict(x=430,y=200)); w(300); ok(not f.evaluate("$('j').classList.contains('no')"),'salen'); t=f.evaluate('V.t'); f.dblclick('#j',position=dict(x=800,y=120)); w(300); ok(f.evaluate('V.t')-t>9000,'doble toque'); f.click('[data-j=cerrojo]'); w(300); f.evaluate('atras()'); ok(f.evaluate('!!V'),'bloqueo'); f.click('.jl button'); f.evaluate('atras()'); w(500); ok(f.evaluate('!V'),'sale')
    f.evaluate("pest('biblioteca')"); w(500); f.click('section >> button:has-text("Vagabond")'); w(500); foto(); f.click('.gran'); w(500); foto(); ok(f.evaluate('L.n')==8,'página 9')
    f.click('#l',position=dict(x=30,y=400)); w(400); ok(f.evaluate('L.n')==9,'izquierda avanza'); f.click('#l',position=dict(x=196,y=400)); w(500); foto(); f.click('[data-l=sentido]'); w(300); foto(); f.click('[role=option]:has-text("Tira")'); w(500); ok(f.evaluate('L.n')==9,'tira conserva'); foto(); f.click('[data-l=sentido]'); w(300); f.click('[role=option]:has-text("Cómic")'); w(300)
    f.evaluate("$('l').classList.add('no')"); w(250); f.dblclick('#l',position=dict(x=196,y=300)); w(300); ok(f.evaluate('L.z')>2,'zoom'); f.evaluate('hojas()')
    bx=f.locator('#l').bounding_box(); g.mouse.move(bx['x']+300,bx['y']+400); g.mouse.down(); g.mouse.move(bx['x']+100,bx['y']+400,steps=5); g.mouse.up(); w(400); ok(f.evaluate('L.n')==10,'arrastrar')
    for i in range(30):
        if f.evaluate('L.n>=L.tot'): break
        f.evaluate('pagina(1)'); w(20)
    w(400); foto(); f.click('#l [data-l=sig]'); w(400); ok(f.evaluate('L.i')==5 and f.evaluate('L.n')==0,'tomo 6'); f.evaluate('atras()'); w(300); ok('5 de 37' in f.inner_text('#v'),'cuenta leídos'); f.evaluate("pest('hoy')"); w(500); foto()
    print(er or 'todo bien',n)
