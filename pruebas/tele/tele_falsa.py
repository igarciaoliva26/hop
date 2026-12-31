"""Una tele de mentira con Google Cast, para probar sin tele. Uso: tele_falsa.py cert.pem puerto. Descarga trozos del vídeo y los subtítulos como haría la de verdad y cuenta lo que ve."""
import json, socket, ssl, struct, sys, threading, time, urllib.request
def campos(b):
    i=0; r={}
    def ent():
        nonlocal i; v=d=0
        while True:
            x=b[i]; i+=1; v|=(x&127)<<d; d+=7
            if x<128: return v
    while i<len(b):
        c=ent()
        if c&7==0: r[c>>3]=ent()
        else: n=ent(); r[c>>3]=b[i:i+n].decode(); i+=n
    return r
def corto(n):
    o=b''
    while n>127: o+=bytes([n&127|128]); n>>=7
    return o+bytes([n])
abre=urllib.request.build_opener(urllib.request.ProxyHandler({})).open
def dime(*a): print(*a,flush=True)
class Tele:
    def __init__(s,c): s.c=c; s.n=0; s.est='IDLE'; s.pos=0; s.tic=time.time(); s.med=None; s.vol=.3
    def manda(s,de,ns,o):
        b=b'\x08\x00'
        for k,v in ((2,de),(3,'sender-hop'),(4,ns)): v=v.encode(); b+=bytes([k<<3|2])+corto(len(v))+v
        v=json.dumps(o).encode(); b+=b'\x28\x00\x32'+corto(len(v))+v; s.c.sendall(struct.pack('>I',len(b))+b)
    def va(s): return s.pos+(time.time()-s.tic if s.est=='PLAYING' else 0)
    def estado(s,q=0,**k): s.manda('tr-1','urn:x-cast:com.google.cast.media',{'type':'MEDIA_STATUS','requestId':q,'status':[dict(mediaSessionId=s.n,playerState=s.est,currentTime=s.va(),**k)] if s.med else []})
    def recep(s,q,app=True): s.manda('receiver-0','urn:x-cast:com.google.cast.receiver',{'type':'RECEIVER_STATUS','requestId':q,'status':{'volume':{'level':s.vol},'applications':[{'appId':'CC1AD845','sessionId':'se-1','transportId':'tr-1'}] if app else []}})
    def lee(s,n):
        b=b''
        while len(b)<n:
            x=s.c.recv(n-len(b))
            if not x: raise EOFError
            b+=x
        return b
    def pon(s,e,p=None): s.pos=s.va() if p is None else p; s.tic=time.time(); s.est=e
    def corre(s):
        while True:
            m=campos(s.lee(struct.unpack('>I',s.lee(4))[0])); o=json.loads(m[6]); t=o['type']; q=o.get('requestId',0)
            assert m[1]==0 and m[5]==0
            if t=='PING': s.manda(m[3],m[4],{'type':'PONG'}); continue
            if t=='PONG': dime('PONG'); continue
            dime(m[3],t,*[json.dumps(o[k]) for k in ('currentTime','autoplay','activeTrackIds','volume','textTrackStyle') if k in o])
            if t=='LAUNCH': s.recep(0,False); s.recep(q); s.manda('receiver-0',m[4].replace('receiver','tp.heartbeat'),{'type':'PING'})
            elif t=='LOAD':
                d=o['media']; s.med=d; u=d['contentId']; dime('tipo',d['contentType'],d['metadata']['title'])
                if d['contentType'] in RECHAZA: s.manda('tr-1',m[4],{'type':'LOAD_FAILED','requestId':q,'detailedErrorCode':104}); continue
                s.n+=1; s.pon('BUFFERING',o['currentTime']); s.estado(q)
                for r in ('bytes=0-99','bytes=-10','bytes=1000000-','bytes=5-5'):
                    x=abre(urllib.request.Request(u,headers={'Range':r})); b=x.read(); dime('rango',r,x.status,x.headers['Content-Range'],len(b),sum(b)%9973,x.headers['Access-Control-Allow-Origin'])
                x=abre(urllib.request.Request(u,method='HEAD')); dime('cabeza',x.status,x.headers['Content-Length'],x.headers['Content-Type'])
                for tr in d.get('tracks',[]): x=abre(tr['trackContentId']); dime('texto',x.headers['Content-Type'],repr(x.read().decode()))
                try: abre(u.rsplit('/',2)[0]+'/otra/video')
                except Exception as e: dime('sin clave',e)
                s.pon('PLAYING' if o['autoplay'] else 'PAUSED'); s.estado(q)
            elif t in('PLAY','PAUSE'): assert o['mediaSessionId']==s.n; s.pon('PLAYING' if t=='PLAY' else 'PAUSED'); s.estado(q)
            elif t=='SEEK': s.pon(s.est,o['currentTime']); s.estado(q)
            elif t=='GET_STATUS': s.estado(q)
            elif t=='SET_VOLUME': s.vol=o['volume']['level']; s.recep(q)
            elif t=='STOP': s.recep(q,False)
x=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); x.load_cert_chain(sys.argv[1]); RECHAZA=sys.argv[3:]
l=socket.create_server(('127.0.0.1',int(sys.argv[2]))); dime('lista')
while True:
    c,_=l.accept()
    try: Tele(x.wrap_socket(c,server_side=True)).corre()
    except EOFError: dime('fin de la conexión')
    except Exception as e: dime('ERROR',repr(e))
