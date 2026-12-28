"""Títulos inventados o de muestra para ver el widget."""
from demo import E
NOM=['Series','Anime','Pelis','Manga','Libros']
o={x['t']:x for x in E['obras']+E['lecturas']}
def h(c,t,d,p=0,**k): return dict(c=c,t=t,d=d,p=p,img=o.get(t,{}).get('img'),fondo=o.get(t,{}).get('fondo'),**k)
dark=h(0,'Dark',['T1 E3','quedan 19 min'],58); stone=h(1,'Dr. Stone',['T1 E6','24 min']); olmos=h(4,'El tranvía de Olmos',['37 %'],37); vaga=h(3,'Vagabond',['Tomo 5','página 9'],11); heat=h(2,'Heat',['quedan 1 h 12'],58)
P=dict(cat='Te propongo'); HOY=('1 h 35 min hoy','9 h 12 min en 7 días',[(0,45),(1,24),(4,26)]); CERO=('0 min hoy','2 h 40 min en 7 días',[]); NUEVO=('0 min hoy','',[])
sev=h(0,'Severance',['T1 E1','48 min'],otra=1,**P); fri=h(1,'Frieren',['T1 E1','26 min'],**P); dune=h(2,'Dune',['2 h 35'],**P); isla=h(4,'Islas pequeñas',['Sin empezar'],**P); mind=h(0,'Mindhunter',['T1 E1','50 min'],**P)
baja=lambda c,t,d:dict(c=c,t=t,d=[d],p=0,cat='Para descargar',fuera=1)
al,td,an=baja(2,'Alien','Lo tienes apuntado'),baja(0,'True Detective','Si te gustó Dark'),baja(2,'El señor de los anillos','Lo tienes apuntado')
CASOS=[('Lo normal',[dark,olmos,stone,heat],361,690,HOY),('Una peli a medias y nada más en el móvil',[heat],361,690,CERO),('Una peli y, para bajar, lo que apuntaste',[heat,an,td,al],361,690,CERO),
 ('Una peli y el resto sin empezar',[heat,sev,isla,fri],361,690,CERO),('Nada a medias: todo propuestas',[dict(sev),fri,dune,isla],361,690,CERO),('Solo libros o manga',[olmos],361,690,HOY),
 ('Lo has acabado todo',[('Lo has acabado todo','No te queda nada por ver ni leer en el móvil','Abrir Hop'),an,td,al],361,690,CERO),('Recién instalado',[('Aún no hay nada','Copia tus vídeos, manga y libros al móvil y elige sus carpetas','Elegir carpetas')],361,690,NUEVO),('Dos cosas',[vaga,dark],361,690,HOY),
 ('Más bajo',[dark,vaga,stone],361,440,HOY),('Muy bajo',[sev],361,215,HOY),('Muy bajo y vacío',[('Aún no hay nada','Copia tus vídeos, manga y libros al móvil y elige sus carpetas','Elegir carpetas')],361,215,HOY)]
