"""Títulos inventados o de muestra para ver el widget."""
from demo import E
NOM=['Series','Anime','Pelis','Manga','Libros']
o={x['t']:x for x in E['obras']+E['lecturas']}
def h(c,t,d,p=0,**k): return dict(c=c,t=t,d=d,p=p,img=o.get(t,{}).get('img'),fondo=o.get(t,{}).get('fondo'),**k)
dark=h(0,'Dark',['T1 E3','quedan 19 min'],58); stone=h(1,'Dr. Stone',['T1 E6','24 min']); olmos=h(4,'El tranvía de Olmos',['37 %'],37); vaga=h(3,'Vagabond',['Tomo 5','página 9'],11); heat=h(2,'Heat',['quedan 1 h 12'],58)
A=[dark,olmos,stone,vaga]; B=[olmos,dark,heat,stone]
C=[stone,vaga,h(0,'Severance',['T1 E1','48 min'],cat='Te propongo',otra=1),dict(c=2,t='Nada a medias',d=['Tienes 3 sin ver'],recomendar=1,p=0)]
HOY=('1 h 35 min hoy','9 h 12 min en 7 días',[(0,45),(1,24),(4,26)])
