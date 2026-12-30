"""Títulos inventados o de muestra para ver el widget."""
from demo import E
NOM=['Series','Anime','Pelis','Lectura']
o={x['t']:x for x in E['obras']+E['lecturas']}
def h(c,t,d,p=0,**k): return dict(c=c,t=t,d=d,p=p,img=o.get(t,{}).get('img'),fondo=o.get(t,{}).get('fondo'),**k)
dark=h(0,'Dark',['T1 E3','quedan 19 min'],58); stone=h(1,'Dr. Stone',['T1 E6','24 min']); olmos=h(3,'El tranvía de Olmos',['37 %'],37); vaga=h(3,'Vagabond',['Tomo 5','página 9'],11); heat=h(2,'Heat',['quedan 1 h 12'],58)
P=dict(cat='Te propongo'); HOY=('1 h 35 min hoy','9 h 12 min en 7 días',[(0,45),(1,24),(3,26)]); CERO=('0 min hoy','2 h 40 min en 7 días',[]); NUEVO=('0 min hoy','',[])
sev=h(0,'Severance',['T1 E1','48 min'],otra=1,**P); fri=h(1,'Frieren',['T1 E1','26 min'],**P); dune=h(2,'Dune',['2 h 35'],**P); isla=h(3,'Islas pequeñas',['Sin empezar'],**P); mind=h(0,'Mindhunter',['T1 E1','50 min'],**P)
baja=lambda c,t,d:dict(c=c,t=t,d=[d],p=0,cat='Para descargar',fuera=1)
al,td,an=baja(2,'Alien','Lo tienes apuntado'),baja(0,'True Detective','Si te gustó Dark'),baja(2,'El señor de los anillos','Lo tienes apuntado')
T=('Lo has acabado todo','No te queda nada por ver ni leer en el móvil','Abrir Hop'); U=('Aún no hay nada','Ábreme y preparo la carpeta para tus vídeos y libros','Empezar')
CASOS=[('Lo normal',[dark,olmos,stone,heat],361,690,HOY),('Tu caso: un libro y pelis',[olmos,heat],361,328,HOY),('El mismo, más alto',[olmos,heat],361,690,HOY),('Tres, tamaño del tuyo',[olmos,heat,td],361,328,HOY),('El mismo, a dos filas',[olmos,heat],361,215,HOY),('El mínimo',[olmos,heat],361,180,HOY),
 ('Solo una peli',[heat],361,690,CERO),('Solo una peli, bajo',[heat],361,328,CERO),('Nada a medias: todo propuestas',[dict(sev),fri,dune,isla],361,690,CERO),
 ('Lo has acabado todo',[T,an,td],361,690,CERO),('Recién instalado',[U],361,690,NUEVO),('Vacío y bajo',[U],361,215,NUEVO),('Tres, medio',[dark,vaga,stone],361,440,HOY),('Dos, estrecho',[olmos,heat],220,328,HOY),('Muy bajo, propuesta',[sev],361,215,HOY)]
