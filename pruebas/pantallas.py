"""Abre app/src/main/assets/index.html en Chromium con datos inventados, toca todo y guarda capturas en /tmp/pdi."""
import json,os,random,sys,datetime as D
from playwright.sync_api import sync_playwright
random.seed(4)
tz=D.timezone(D.timedelta(hours=1)); AH=D.datetime(2026,12,23,11,0,tzinfo=tz); ms=lambda d:int(d.timestamp()*1000); MIN=60000
ratos=[]; n=0
def rato(k,t,d,dia,h,m,o='video'):
    global n; n+=1; ratos.append([n,k,t,d,ms(D.datetime(dia.year,dia.month,dia.day,tzinfo=tz)+D.timedelta(hours=h)),m*MIN,o])
dia=D.date(2026,10,20); e=0
while dia<D.date(2026,12,23):
    w=dia.weekday()
    if random.random()<(.9 if w>=4 else .6):
        for j in range(random.choice([1,1,2,4] if w==5 else [1,1,2])):
            e+=1; k,t,m=random.choice([('serie','Severance',48),('serie','Fargo',52),('anime','Dr. Stone',24),('anime','Cowboy Bebop',24),('manga','Vagabond',9)]); rato(k,t,'T1 E%d'%(e%20+1),dia,21.5+j*.9,m,'mihon' if k=='manga' else 'video')
        if w==5: rato('peli',random.choice(['Heat','Alien','Your Name']),'',dia,17,118)
    dia+=D.timedelta(1)
rato('serie','Dark','T1 E2',D.date(2026,12,23),7.9,19); rato('anime','Dr. Stone','T1 E5',D.date(2026,12,23),8.3,24); rato('serie','Dark','T1 E3',D.date(2026,12,23),9.1,26)
ratos.sort(key=lambda r:-r[4])
def obra(k,t,tot,vis,tengo,med=0,ult=None,**x):
    pre='p|' if k=='peli' else 's|'; caps=[]; dur=x.pop('dur',45); u=ms(ult or AH) if (vis or med) else 0
    for c in range(1,tot+1): caps.append([len(caps)+100*len(t) if c in tengo else -1,1,c if k!='peli' else -1,dur*MIN if c in tengo else 0,med*MIN if c==vis+1 else 0,1 if c<=vis else 0,u-(vis-c)*864e5 if c<=vis else u if c==vis+1 and med else 0,600<<20 if c in tengo else 0])
    fal=[c for c in range(vis+1,tot+1) if c not in tengo]; o=dict(g=pre+t.lower(),k=k,t=t,ult=u,ab=0,hecha=u if vis==tot else 0,vistos=vis,quedan=tot-vis,quedaMs=(tot-vis)*dur*MIN,fin=15 if vis else -1,rec=30.2,nor=20.4,pun=1,anio=2017,sin='Sinopsis de prueba con un texto de un par de líneas para ver cómo queda.' if x.get('sin') else '',gen='misterio, drama' if x.get('sin') else '',temps=[[1,u]] if vis==tot and k!='peli' else [],caps=caps)
    s=[c for c in caps if c[0]>=0 and not c[5]]
    if s: o['sig']=s[0][0]; o['hueco']=bool(fal and fal[0]<s[0][2])
    if fal and k!='peli': o['falta']=dict(txt='Del %d al %d'%(fal[0],fal[-1]) if len(fal)>1 else 'Solo el %d'%fal[0],n=len(fal),by=len(fal)*(600<<20),dias=0 if fal[0]==vis+1 else 4,t=1,c=fal[0])
    o.update({a:b for a,b in x.items() if a not in('sin',)}); return o
al=lambda a,b:set(range(a,b+1))
obras=[obra('serie','Dark',10,2,al(1,5)|al(7,10),26,AH,sin=1),obra('serie','Fargo',10,4,al(1,10),32,AH-D.timedelta(4),sin=1,fin=70,dur=52),obra('serie','Mindhunter',10,2,al(3,10),0,AH-D.timedelta(20)),obra('serie','Severance',9,9,al(1,9),0,D.datetime(2026,11,21,tzinfo=tz)),obra('serie','Westworld <b>',10,3,al(1,10),0,AH-D.timedelta(50),ab=ms(D.datetime(2026,11,9,tzinfo=tz))),
 obra('anime','Dr. Stone',24,5,al(1,10),0,AH-D.timedelta(hours=2),dur=24),obra('anime','Monster',74,11,al(1,11),0,AH-D.timedelta(3),dur=24),obra('anime','Frieren',28,0,al(1,28),dur=26),
 obra('peli','Dune',1,0,{1},dur=155),obra('peli','Heat',1,0,{1},98,AH-D.timedelta(6),dur=170),obra('peli','Your Name',1,1,{1},0,D.datetime(2026,11,14,23,tzinfo=tz),dur=106)]
lec=[dict(g='m|vagabond',k='manga',t='Vagabond',d='Tomo 5, página 9',autor='',uni='tomo',sen='manga',vistos=4,total=37,quedan=33,caps=[[('t%d'%i) if i!=2 else '','Tomo %d'%i,[24,18,21,20][i%4],0 if i!=5 else 8,1 if i<5 else 0,'tomo %d'%i] for i in range(1,38)],ult=ms(AH-D.timedelta(1)),fin=208,rec=11,nor=11)]
aj=dict(umbral=88,clave=False,catalogo=True,error='',manga='Libros/Manga',libro='Libros/Novelas',entrada='Entrada',fallos=0,subs=True,subsAuto=True,subsEstado='Faltan 6. Has llegado al límite de descargas de hoy',copias='Última vez: 23 dic, 03:10',hayCopias=True,version='0.9',serie='Movies/Series',anime='Movies/Anime',peli='',vlc=True)
E=dict(ahora=ms(AH),permiso=True,libre=38<<30,disco=119<<30,obras=obras,lecturas=lec,ratos=ratos,abiertas=['2026-11:top'],letra='',sub={'s|dark|1|3':'exacto','s|dark|1|4':'parecido'},entrada=[['e1','Fargo.S01E11.mkv','serie','Fargo','T1 E11',900<<20,'Movies/Series/Fargo',1],['e2','[G] Frieren - 29.mkv','anime','Frieren','T1 E29',400<<20,'Movies/Anime/Frieren',0],['e3','Vagabond 38.cbz','manga','Vagabond','Tomo 38',120<<20,'Libros/Manga/Vagabond',0],['e4','Alien (1979).mkv','peli','Alien','1979',4<<30,'',0]],deseos=[['El señor de los anillos','peli']],recs=[dict(t='True Detective',k='serie',de='Dark')],ajustes=aj)
VACIO=dict(E,obras=[],lecturas=[],ratos=[],deseos=[],recs=[],abiertas=[],permiso=False,ajustes=dict(aj,hayCopias=False,serie='',anime='',copias='Sin elegir',manga='',libro='',entrada='',subs=False,vlc=False),entrada=[],sub={})
os.makedirs('/tmp/pdi',exist_ok=True)
html=open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'../app/src/main/assets/index.html')).read()
if __name__=='__main__':
  with sync_playwright() as p:
    b=p.chromium.launch(); errores=[]; mal=0
    def pag(datos,w=393,h=873):
        g=b.new_page(viewport=dict(width=w,height=h),device_scale_factor=1); g.on('pageerror',lambda e:errores.append(str(e)))
        g.route('**/*',lambda r:r.fulfill(body=html,content_type='text/html; charset=utf-8') if r.request.url.endswith('index.html') else r.fulfill(status=404,body=''))
        g.add_init_script('window.LOG=[];const E=%s;window.P=new Proxy({},{get:(_,k)=>(...a)=>{LOG.push([k,...a]);if(k==="lista"){margenes(38,24);setTimeout(()=>llega(E),0)};if(k==="buscar")return JSON.stringify(["s|frieren","s|dr. stone"]);if(k==="clave")claveLista(a[0].length===32?null:"Esa no es");}})'%json.dumps(datos).replace('</','<\\/'))
        g.goto('https://hop.invalid/index.html'); g.wait_for_timeout(100); return g
    g=pag(E); foto=lambda n,full=False:g.screenshot(path=f'/tmp/pdi/{n}.png')
    def ok(c,q):
        global mal_
        if not c: errores.append('FALLA: '+q)
    def ancho(q): ok(g.evaluate("(()=>{const v=document.getElementById('v');return v.scrollWidth<=v.clientWidth+1})()"),'se sale de ancho en '+q)
    txt=lambda:g.inner_text('body'); log=lambda:g.evaluate('LOG.at(-1)'); at=lambda:(g.evaluate('atras()'),g.wait_for_timeout(350))[0]; toca=lambda s:(g.wait_for_timeout(320),g.click(s,timeout=3000),g.wait_for_timeout(320))
    ok('Dark' in txt() and 'quedan 19 min' in txt(),'hoy: último'); ok('5 caps. y 20 min' in txt(),'hoy: Fargo'); ok('No tienes el 12' in txt(),'hoy: Monster'); ancho('hoy'); foto('hoy')
    toca('[aria-label="Seguir con Dark"]'); ok(log()[0]=='ver','seguir abre el vídeo'); ok(g.locator('[aria-label="Marcar como visto"]').count()==0,'sin botón de visto en Hoy'); toca('button:has-text("Sigue viendo")'); ok('No está en el móvil' in txt(),'el título abre la ficha'); toca('text=Marcar T1 E3 como visto'); ok(log()==['marcar','s|dark',1,3,True],'marcar visto desde la ficha'); at()
    toca('[aria-label="Día 19"]'); foto('dia'); ok('El sábado 19' in txt(),'ventana del día'); toca('text=Apuntar algo de este día'); g.fill('#at','Peli en el cine'); g.fill('#am','120'); foto('apuntar'); toca('text=Guardar'); ok(log()[:3]==['apuntar','serie','Peli en el cine'],'apuntar'); ok(not g.is_visible('#m'),'se cierra')
    toca('[aria-label="Mes anterior"]'); ok('Noviembre' in txt(),'mes anterior'); toca('[aria-label="Mes siguiente"]')
    toca('nav >> text=Biblioteca'); ancho('biblioteca'); foto('biblioteca'); toca('#v >> text=20 min'); ok('Frieren' not in txt() and 'Dark' in txt(),'filtro de 20 minutos'); toca('text=Da igual')
    toca('section:has-text("Series") >> text=Ver todo'); ok('Mindhunter' in txt() and 'Vagabond' not in txt(),'ver todo'); foto('vertodo'); ok(at() and 'Vagabond' in txt(),'atrás desde ver todo')
    g.fill('[name=q]','algo corto'); g.press('[name=q]','Enter'); g.wait_for_timeout(300); ok('Esto encaja' in txt() and 'Dune' not in txt(),'búsqueda'); foto('buscar'); at()
    toca('button:has-text("Me falta")'); ancho('falta'); foto('falta'); ok('Solo el 6' in txt() and 'Del 12 al 74' in txt() and 'te toca' not in txt(),'me falta'); toca('.pas:has-text("Apuntar") >> nth=0'); g.fill('#qt','Blade Runner'); g.click('#m >> text=Pelis'); toca('#m .gran'); ok(log()==['desear','Blade Runner','peli',True],'desear'); toca('.fila:has-text("True Detective") >> text=Apuntar'); ok(log()[1]=='True Detective','recomendación'); at()
    toca('button:has-text("Liberar")'); toca('button:has-text("Severance")'); ancho('liberar'); foto('liberar'); toca('.gran'); ok(log()[0]=='borrar' and len(log()[1].split(','))==9,'borrar 9 archivos'); at()
    toca('section >> button:has-text("Dark")'); ancho('ficha'); foto('ficha'); toca('.fila:has-text("Sin ver") >> nth=0'); foto('capitulo'); ok('45 min' in txt() and 'Usar un archivo' not in txt(),'menú corto con la duración'); toca('text=Más'); foto('mas'); ok('Usar un archivo' in txt() and 'Corregir el nombre' in txt(),'más opciones'); toca('text=Usar un archivo de subtítulos'); ok(log()[0]=='subtitulo','subtítulos'); toca('.fila:has-text("A medias")'); foto('medias'); ok('Seguir en el minuto 26' in txt(),'seguir desde el menú'); toca('#m >> text=Seguir en el minuto'); ok(log()[0]=='ver','ver desde el menú'); toca('.fila:has-text("No está")'); foto('nohay'); ok(g.locator('#m .gran').count()==2,'sin ver si no está'); g.evaluate('atras()'); toca('.fila:has-text("Sin ver") >> nth=0'); toca('#m >> text=Marcar como visto'); ok(log()==['marcar','s|dark',1,4,True],'marcar'); toca('text=Abandonar serie'); foto('abandonar'); toca('#m .gran'); ok(log()==['abandonar','s|dark',True],'abandonar')
    toca('nav >> text=Biblioteca'); toca('section >> button:has-text("Dune")'); ancho('peli'); foto('peli'); ok(not g.is_visible('.mini'),'sin play arriba si no se desliza'); toca('text=Más'); ok('anteriores' not in g.inner_text('#m'),'peli sin anteriores'); g.evaluate('atras()'); at()
    toca('nav >> text=Resumen'); ancho('resumen'); foto('resumen'); toca('section:has-text("A tu ritmo") >> text=Ver todo'); ancho('ritmo'); foto('ritmo'); ok('Lo normal, 20' in txt() and 'Vagabond' in txt(),'ritmo completo'); at(); toca('text=Mes >> nth=0'); ancho('resumen mes'); foto('resumenmes'); toca('text=Año'); foto('resumenanio'); ancho('resumen año'); 
    toca('text=Tu noviembre'); ancho('rewind'); foto('rewind'); ok(g.locator('.cuad').count()==8,'ocho cuadros')
    qs=g.evaluate("[...document.querySelectorAll('.cuad')].map(x=>x.innerText)"); ok(sum('\n' in q for q in qs)==1,'solo uno descubierto al entrar')
    for i in range(8):
        g.locator('.cuad').nth(i).click(); g.wait_for_timeout(380); ancho('tarjeta %d'%i); foto('t%d'%i); ok(at(),'cerrar tarjeta')
    foto('rewindabierto'); toca('text=Año'); g.wait_for_timeout(100); foto('rewindanio'); g.locator('.cuad').nth(0).click(); g.wait_for_timeout(380); foto('t_anio'); ancho('año'); at(); at()
    toca('nav >> text=Ajustes'); ancho('ajustes'); foto('ajustes'); n0=g.evaluate('LOG.length'); alto0=g.evaluate("document.getElementById('v').scrollHeight"); toca('button:has-text("Dar por visto")'); foto('des1'); ancho('desplegable'); ok(g.evaluate('LOG.length')==n0,'abrir no cambia nada'); ok(g.evaluate("document.getElementById('v').scrollHeight")==alto0,'el resto no se mueve'); toca('[role=option]:has-text("90 %")'); ok(log()==['ajuste','umbral','90'] and g.locator('[role=option]').count()==0,'umbral'); ok('VLC' not in txt(),'con VLC instalado no se menciona'); toca('button:has-text("Dar por visto")'); ok(at() and g.locator('[role=option]').count()==0,'atrás cierra el desplegable'); toca('button:has-text("Dar por visto")'); g.mouse.click(30,120); g.wait_for_timeout(100); ok(g.locator('[role=option]').count()==0,'tocar fuera lo cierra'); foto('ajustes2'); toca('text=Títulos abandonados'); ok('Westworld <b>' in txt(),'texto con símbolos'); toca('text=Recuperar'); ok(log()[2]==False,'recuperar'); at()
    toca('text=Clave de TMDB'); ancho('clave'); g.fill('#k','corta'); toca('text=Comprobar y guardar'); ok('Esa no es' in txt(),'clave mala'); g.fill('#k','a'*32); toca('text=Comprobar y guardar'); ok('Guardada' in txt(),'clave buena'); foto('clave'); at(); ok(at() and 'Sigue viendo' in txt(),'atrás va a Hoy'); ok(at() is False,'atrás sale')
    g=pag(E); toca('nav >> text=Biblioteca'); toca('button:has-text("Me falta")'); g.evaluate('atras();atras();atras()'); g.wait_for_timeout(500); ok('Sigue viendo' in txt(),'tres atrás seguidos')
    toca('button:has-text("Sigue viendo")'); g.evaluate("document.getElementById('v').scrollTop=600"); g.wait_for_timeout(200); ok(g.evaluate("(()=>{const t=document.querySelector('.tit h1').getBoundingClientRect(),m=document.querySelector('.mini').getBoundingClientRect(),c=getComputedStyle(document.querySelector('.mini'));return t.top>=38&&t.bottom<=98&&m.top>=38&&+c.opacity===1&&t.right<m.left+1})()"),'cabecera pegada con título y play'); toca('.mini'); ok(log()[0]=='ver','play de la cabecera')
    g=pag(VACIO); foto('v_hoy'); ok('Falta un permiso' in txt(),'sin permiso')
    for t in ['Biblioteca','Resumen','Ajustes']: toca('nav >> text='+t); ancho('vacío '+t); foto('v_'+t)
    ok('Falta instalar VLC' in txt(),'avisa si falta VLC')
    g=pag(E,320,640); 
    for t in ['Hoy','Biblioteca','Resumen','Ajustes']: toca('nav >> text='+t); ancho('estrecho '+t); foto('e_'+t)
    # 0.9
    g=pag(E); toca('text=Ordenar'); ancho('ordenar'); foto('ordenar'); ok('Falta elegir carpeta' in txt() and 'Ordenar 3 archivos' in txt(),'ordenar: lo que se puede'); toca('button:has-text("Tomo 38")'); ok('Ordenar 2 archivos' in txt(),'quitar uno'); toca('[aria-label="Cambiar categoría"] >> nth=0'); toca('[role=option]:has-text("Anime")'); ok(log()==['obligar','e1','anime'],'cambiar categoría'); toca('text=Ordenar 2 archivos'); ok(g.evaluate("LOG.find((x)=>x[0]==='ordenar')")==['ordenar','["e1","e2"]'],'ordenar')
    toca('button:has-text("Sigue viendo")'); toca('.fila:has-text("A medias")'); toca('text=Cambiar subtítulos'); ok(log()==['buscarSubs','402'],'buscar subtítulos'); g.evaluate("subsLista('402',[{id:7,v:'<b>x',exacto:true}],null)"); foto('subs'); ok('<b>x' in txt(),'nombre sin interpretar'); toca('text=Para tu archivo exacto'); ok(log()==['bajarSub','402','7'],'bajar'); g.evaluate("subPuesto(null)"); ok('Subtítulo puesto' in txt(),'puesto'); g.evaluate('atras()'); toca('.fila:has-text("Sin ver") >> nth=0'); ok('versión parecida' in txt(),'avisa si puede ir desfasado'); foto('capitulo'); g.evaluate('atras()'); g.evaluate('atras()')
    toca('nav >> text=Ajustes'); ancho('ajustes 0.9'); g.evaluate("document.getElementById('v').scrollTop=500"); g.wait_for_timeout(200); foto('ajustes3'); toca('text=Buscar actualizaciones'); g.evaluate("versionLista('1.0','Cosas',null)"); ok('Hop 1.0' in txt(),'versión nueva'); toca('text=Descargar e instalar'); ok(log()==['instalar'],'instalar'); toca('text=Buscar actualizaciones'); g.evaluate("versionLista(null,null,null)"); ok('Estás al día' in txt(),'al día'); g.evaluate('atras()'); toca('text=Cuenta de OpenSubtitles'); ancho('subs'); foto('clavesubs'); g.fill('#k','a'*32); toca('text=Comprobar y guardar'); ok(log()==['claveSubs','a'*32,'',''],'clave de subtítulos'); at()
    toca('nav >> text=Biblioteca'); toca('section >> button:has-text("Vagabond")'); foto('tomos'); toca('button:has-text("Tomo 2")'); ok('Ya no está' in txt() and g.locator('#m .gran').count()==1,'tomo borrado'); g.evaluate('atras()'); toca('.gran >> nth=0'); g.click('#l',position=dict(x=20,y=400)); g.wait_for_timeout(300); ok(['pagina','m|vagabond','tomo 5','Tomo 5',9,18] in g.evaluate('LOG'),'guarda la página'); g.evaluate('atras()'); ok(log()[0]=='cerrado' or g.evaluate("LOG.some((x)=>x[0]==='cerrado')"),'cierra')
    g.evaluate("abreDe('m|vagabond')"); ok(g.evaluate('!!L'),'abrir desde el widget'); g.wait_for_timeout(300)
    for x in b.contexts: x.close()
    print('Errores:',errores or 'ninguno')
