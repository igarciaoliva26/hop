#!/bin/sh
# Pruebas de la lógica en el PC, sin móvil
cd "$(dirname "$0")/.."; A=/usr/lib/android-sdk/platforms/android-23/android.jar; D=$(mktemp -d); S=app/src/main/java/es/ivan/hop
javac -encoding UTF-8 -nowarn -Xlint:-options -cp $A -source 8 -target 8 -d $D $S/Ficha.java $S/Motor.java $S/Nombres.java $S/Peticion.java $S/Textos.java $S/Mihon.java $S/Calculo.java $S/Obra.java $S/Ritmo.java $S/Datos.java $S/Fuentes.java $S/Imagenes.java $S/Guarda.java pruebas/Pruebas.java && java -cp $D:$A es.ivan.hop.Pruebas
