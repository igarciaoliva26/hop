"""Dibuja el widget a partir de sus archivos XML, con datos inventados, para ver cómo queda sin móvil. Imita a Widget.java."""
import os,sys,re,xml.etree.ElementTree as X
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import demo_datos as D
R=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../app/src/main/res/'); N='{http://schemas.android.com/apk/res/android}'
COL=['#F6E36F','#FFB3A8','#8FC7F5','#C9B8F5']; K=['serie','anime','peli','libro']
def forma(n):
    r=X.parse(R+f'drawable/{n}.xml').getroot()
    if r.tag!='shape': return None
    c=r.find('solid').get(N+'color'); k=r.find('corners'); return f'background:#{c[3:]};border-radius:'+('50%' if k is None else k.get(N+'radius').replace('dp','px'))+';'
def vector(n,col):
    r=X.parse(R+f'drawable/{n}.xml').getroot(); return '<svg viewBox="0 0 24 24" style="width:100%;height:100%;display:block">'+''.join(f'<path d="{p.get(N+"pathData")}" fill="{col if p.get(N+"fillColor") else "none"}" stroke="{col if p.get(N+"strokeColor") else "none"}" stroke-width="{p.get(N+"strokeWidth","0")}"/>' for p in r)+'</svg>'
def pinta(nom,v): return nodo(X.parse(R+f'layout/{nom}.xml').getroot(),v,None)
def nodo(e,v,padre):
    a=lambda k,d=None:e.get(N+k,d); i=(a('id') or '').split('/')[-1]; x=v.get(i,{})
    if x.get('fuera'): return ''
    px=lambda q:q.replace('dp','px').replace('sp','px'); s='box-sizing:border-box;min-width:0;min-height:0;'; fila=padre=='horizontal'
    for eje,k in (('width','layout_width'),('height','layout_height')):
        q=a(k); principal=(eje=='width')==fila and padre in('horizontal','vertical')
        if a('layout_weight') and principal: s+=f'flex:{a("layout_weight")} 1 0;'
        elif q=='match_parent': s+=(f'{eje}:100%;' if not padre or padre=='marco' or (eje=='width')!=fila else 'flex:1;')
        elif q!='wrap_content': s+=f'{eje}:{px(q)};'+('flex:none;' if principal or not a('layout_weight') else '')
        elif principal: s+='flex:none;'
    for k,c in (('Top','top'),('Bottom','bottom'),('Start','left'),('End','right')):
        if a('layout_margin'+k): s+=f'margin-{c}:{px(a("layout_margin"+k))};'
        if a('padding'+k): s+=f'padding-{c}:{px(a("padding"+k))};'
    if a('padding'): s+=f'padding:{px(a("padding"))};'
    f=x.get('fondo') or (a('background') or '').split('/')[-1]
    if f: s+=forma(f)
    if e.tag=='TextView':
        t=x.get('texto',a('text','')); n=x.get('lineas',int(a('maxLines','9'))); s+=f'color:{x.get("color") or "#"+a("textColor")[3:]};font-size:{str(x["letra"])+"px" if x.get("letra") else px(a("textSize"))};line-height:1.17;white-space:pre-line;'
        if a('textStyle')=='bold': s+="font-weight:700;"
        if 'condensed' in a('fontFamily',''): s+="font-stretch:75%;"
        if 'medium' in a('fontFamily',''): s+='font-weight:500;'
        if a('gravity')=='center': s+='display:flex;align-items:center;justify-content:center;'; return f'<div style="{s}">{t}</div>'
        return f'<div style="{s}overflow:hidden" data-t="{i}"><span style="display:-webkit-box;-webkit-line-clamp:{n};-webkit-box-orient:vertical;overflow:hidden">{t}</span></div>'
    if e.tag=='ImageView':
        if a('layout_gravity'): s+='position:absolute;right:0;top:0;'
        d=x.get('html') or (vector(x.get('src') or a('src').split('/')[-1],x.get('color','#fff')) if a('src') else ''); return f'<div style="{s}">{d}</div>'
    if e.tag=='FrameLayout': return f'<div style="{s}position:relative">{x.get("dentro","")}{"".join(nodo(h,v,"marco") for h in e)}</div>'
    o=a('orientation'); g=a('gravity',''); s+=f'display:flex;flex-direction:{"row" if o=="horizontal" else "column"};'
    if g=='center_vertical': s+='align-items:center;' if o=='horizontal' else 'justify-content:center;'
    if g=='bottom': s+='align-items:flex-end;'
    return f'<div style="{s}">{x.get("dentro","")}{"".join(nodo(h,v,o) for h in e)}</div>'
def foto(src,w,h,tanto,t,entera,lib):
    H=h-(11 if tanto else 0)-(3 if lib else 0); W=w-(3 if lib else 0)
    if entera: k=min(W/108,H/156); W,H=108*k,156*k
    caja=f'width:{W}px;height:{H}px;flex:none;position:relative;background:#2B2F39;display:flex;align-items:center;justify-content:center;font:700 48px Roboto;color:#F2F3EE;overflow:hidden;border-radius:{1 if lib else 16}px;'
    s=f'<div style="width:{w}px;height:{h}px;display:flex;flex-direction:column;align-items:center;justify-content:center"><div style="{"box-shadow:2px 2px 0 #F2F3EE,3px 3px 0 rgba(16,18,22,.45)" if lib else ""}"><div style="{caja}">'+(f'<img src="{src}" style="position:absolute;width:100%;height:100%;object-fit:cover">' if src else t[0])+('<i style="position:absolute;inset:0;background:linear-gradient(90deg,rgba(0,0,0,.28),rgba(255,255,255,.22) 3%,rgba(0,0,0,.2) 6%,transparent 10%)"></i>' if lib else '')+'</div></div>'
    if tanto: s+=f'<div style="flex:none;width:{W}px;height:4px;margin-top:{10 if lib else 7}px;border-radius:2px;background:rgba(16,18,22,.2)"><div style="height:4px;border-radius:2px;width:{tanto}%;background:#101216"></div></div>'
    return s+'</div>'
def boton(h): return dict(src='i_libro' if h['c']>2 else 'i_play_claro',color=COL[h['c']]) if h['d'] and not h.get('fuera') else dict(fuera=1)
def otra(h,tinta): return dict(color=tinta) if h.get('otra') else dict(fuera=1)
def vacio(t,alto): return pinta('w_vacio',dict(imagen=dict(html=CONEJO) if alto>=240 else dict(fuera=1),titulo=dict(texto=t[0]),detalle=dict(texto=t[1]),seguir=dict(texto=t[2])))
def grande(h,w,alto):
    c=h['c']; iw=w-16; li=2 if alto>400 and len(h['t'])*13.5>iw-(128 if h.get('otra') else 84) else 1; ih=alto-16-(124 if li==2 else 86); alta=ih>iw*1.1
    ar=alta or bool(h.get('fondo') and c<3 and alto>=230); tall=alto>290; ra=156/108; ba=11 if h['p'] else 0; pw=round(min((alto-20-ba)/ra,w/(3.4 if w<264 else 2 if tall else 2.5)))
    v=dict(tarjeta=dict(fondo='c_'+K[c]),cat=dict(texto='Para empezar' if h.get('cat') else 'Sigue leyendo' if c>2 else 'Sigue viendo'),titulo=dict(texto=h['t'],letra=22 if not ar and (alto<134 or w<264) else 0,lineas=li if ar else 1 if alto<150 else 2 if alto<230 else 4),
      detalle=dict(texto=(', ' if ar else '\n').join(h['d'])),play=boton(h),otra=otra(h,'#101216'),
      imagen=dict(html=foto(h.get('img') if alta or not h.get('fondo') else h['fondo'],iw,ih,h['p'],h['t'],alta or not h.get('fondo'),c>2) if ar else foto(h.get('img'),pw,round(pw*ra)+ba,h['p'],h['t'],True,c>2)))
    return pinta('w_foto' if ar else 'w_portada',v)
def chica(h,cual):
    c=h['c']; f=cual=='w_fila'; claro=f or h.get('fuera'); t='#F2F3EE' if claro else '#101216'
    return pinta(cual,dict(tarjeta=dict(fondo='caja' if claro else 'c_'+K[c]),palo=dict(fondo='palo_'+K[c]),cat=dict(texto=h.get('cat') or D.NOM[c],color=COL[c] if claro else t),
      titulo=dict(texto=h['t'],color=t),detalle=dict(texto=((h['cat']+'. ') if f and h.get('cat') else '')+(', ' if f else '\n').join(h['d']),color='#B9BDC7' if claro else t),play=boton(h),otra=otra(h,t)))
def widget(l,ancho,alto,hoy):
    nada=isinstance(l[0],tuple); n=len(l); q=alto-16; me=150 if nada else 126; fino=ancho<280; dos=not fino and n>2 and q>=me+184; uso=not fino and not dos and n>1 and q>=me+148; par=dos or uso; dia=not uso and q-148*dos>=max(130,me)+100; corto=not dia and not uso; q-=148*par+(100 if dia else 36*corto); fila=(n>1 if fino else n>3 and dia) and q-76>=126; q-=76*fila
    v=dict(grande=dict(dentro=vacio(l[0],q) if nada else grande(l[0],ancho-16,q)),par={} if par else dict(fuera=1),filas=dict(dentro=chica(l[1 if fino else 3],'w_fila')) if fila else dict(fuera=1),hoy={} if dia else dict(fuera=1),corto={} if corto else dict(fuera=1))
    if par: v['par1']=dict(dentro=chica(l[1],'w_medio')); v['par2']=dict(dentro=chica(l[2],'w_medio')) if dos else None
    v['horas']=dict(texto=hoy[0]); v['semana']=dict(texto=hoy[1]); v['reparto']=dict(html='<div style="display:flex;gap:3px;height:100%">'+(''.join(f'<div style="flex:{m};border-radius:5px;background:{COL[c]}"></div>' for c,m in hoy[2]) or '<div style="flex:1;border-radius:5px;background:#2B2F39"></div>')+'</div>')
    v['horas2'],v['reparto2']=v['horas'],v['reparto']
    if uso: v['par2']=dict(dentro=pinta('w_uso',dict(horas=dict(texto=hoy[0].replace(' hoy','')),semana=v['semana'],reparto=v['reparto'])))
    if fino: v['semana']=dict(fuera=1)
    v['leyenda']=dict(texto=' &nbsp; '.join(f'<span style="color:{COL[c]}">{D.NOM[c].split()[0]} {m}</span>' for c,m in hoy[2]) or 'Aún no has visto ni leído nada hoy')
    return f'<div style="width:{ancho}px;height:{alto}px">{pinta("w_marco",v)}</div>'
CONEJO='<svg viewBox="0 0 108 108" style="width:100%;height:100%;display:block"><path fill="#F2F3EE" d="'+re.search(r'pathData="(M37[^"]+)"',open(R+'drawable/icono_dibujo.xml').read()).group(1)+'"/><path fill="#F6E36F" stroke="#101216" stroke-width="5" d="M46,54.5a1.5,1.5 0,0 1,2.3 -1.3L64.5,64.2a1.5,1.5 0,0 1,0 2.6L48.3,77.8A1.5,1.5 0,0 1,46 76.5z"/></svg>'
if __name__=='__main__':
    from playwright.sync_api import sync_playwright
    casos=D.CASOS
    h='<body style="margin:0;padding:24px;background:#3A4A5C;font-family:Roboto;display:flex;flex-wrap:wrap;gap:24px;width:1170px;align-items:flex-start">'+''.join(f'<div><div style="color:#fff;font:500 15px Roboto;margin:0 0 8px 6px">{t}</div>{widget(l,w,a,h_)}</div>' for t,l,w,a,h_ in casos)
    with sync_playwright() as p:
        b=p.chromium.launch(); g=b.new_page(viewport=dict(width=1218,height=2700),device_scale_factor=1.5); g.set_content(h); g.wait_for_timeout(300); g.screenshot(path='/tmp/widget.png',full_page=True); g.locator('body>div>div:nth-child(2)').first.screenshot(path='/tmp/vista.png')
        print('Textos cortados:',g.evaluate("[...document.querySelectorAll('[data-t]')].filter(e=>e.firstChild.scrollHeight>e.clientHeight+3||e.firstChild.scrollHeight>e.firstChild.clientHeight+3).map(e=>e.dataset.t+': '+e.innerText)"))
