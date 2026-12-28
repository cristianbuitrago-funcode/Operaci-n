# Fibo Analyzer: informe de las fases 6 y 7

Versión de prueba 0.4.0. La app ya emite **SUBIR, BAJAR o NO OPERAR**.

> **Ninguna señal está validada.** Las pruebas demuestran que el programa aplica las reglas acordadas, **no que las reglas ganen dinero**. La puntuación mide calidad técnica, no probabilidad de ganar.

## Funcionalidades

**Fase 6: confirmaciones**

- Patrones en vela cerrada: envolvente, martillo o estrella fugaz, estrella del amanecer o del atardecer, perforación o nube oscura, harami, y tres soldados o cuervos. El doji no da dirección.
- Rechazo de la zona de Fibonacci.
- Soporte o resistencia con dos reacciones previas como mínimo.
- Media de 21, RSI de 14 y volatilidad (ATR). La app los calcula; no hace falta añadirlos al gráfico.

**Fase 7: decisión**

- Primero los bloqueos y después los puntos. Un bloqueo anula cualquier puntuación.
- Señal con 75 puntos o más, con mínimo de 15 en Fibonacci y 12 en velas.
- El 38,2 % exige tendencia fuerte y dos confluencias. La zona de 61,8–78,6 % exige patrón y rechazo a la vez.
- Una señal como máximo por impulso.
- La señal desaparece al cerrar otra vela, al cumplirse su tiempo, si el precio se aleja más de 0,25 ATR o si cambia el activo, la temporalidad, el vencimiento o el tipo de opción.
- Semáforo con acción, puntos, vencimiento y hora límite. Al tocarlo muestra zona, confirmaciones y desglose.
- Pausa por noticias que marcas tú: 30 minutos antes y 30 después.

**Estrategias complementarias (0.4.0, a petición del usuario)**

Fibonacci sigue siendo la principal y sus reglas no cambian. Las otras solo se consultan donde él no puede trazar nada útil. Si encontró su zona y la rechazó, o hay un bloqueo de noticias, vencimiento, vela anómala o falta de velas, se mantiene NO OPERAR.

| Mercado | Estrategia | Condiciones |
|---|---|---|
| Tendencia con retroceso válido | Fibonacci | Las ya aprobadas |
| Tendencia sin zona de Fibonacci | Medias exponenciales de 9 y 21 | Medias ordenadas e inclinadas a favor durante 5 velas, retroceso hasta la de 9, cierre que la recupera y vela de confirmación |
| Lateral | Rebote en rango | Dos reacciones previas en cada extremo, altura de 3 ATR, RSI de 45 o menos en el suelo (55 o más en el techo), llegada sin fuerza y vela de confirmación |

- Mismo umbral de 75 puntos y mismos avisos. El semáforo dice qué estrategia da la señal y los detalles explican por qué se descartó la otra.
- Medias y rango no repiten dirección durante diez velas en el mismo activo.
- No se añaden MACD ni estocástico: repiten información de las medias y del RSI (Indicadores, p. 4, 16–18, 20, 28).
- Los valores numéricos son iniciales y **no están validados**.

Se conservan la arquitectura, las funciones y la seguridad de las fases anteriores: sin internet, sin accesibilidad y sin tocar IQ Option.

## Reglas de bloqueo

| Regla | Estado |
|---|---|
| V01, V03 a V10, V12 y V13 | Activas |
| V11 tocar la zona sin confirmación | Activa |
| V14 señales contradictorias | Activa |
| V15 noticias | Activa, si las marcas |
| V02 cuenta | Retirada por decisión tuya: solo informa |
| **V16 límite diario o mensual** | **Pendiente**: necesita el registro de operaciones de las fases 9 y 10 |

## Pruebas y resultados

### Automáticas

94 pruebas correctas: 44 del motor, 37 de lectura visual, 8 de captura y detención y 5 del semáforo. Incluyen tus cinco capturas, que no se guardan en el repositorio. Sin ellas, las 5 pruebas de imágenes externas no comprueban nada.

| Prueba | Resultado |
|---|---|
| Señal comprobada a mano, y su espejo para BAJAR | Correcto |
| 1.500 mercados generados: simetría y ninguna señal con bloqueo activo | Correcto |
| Decisión desde la imagen frente a datos exactos | 785 de 788 iguales. 3 señales no emitidas, 0 inventadas y 0 opuestas |
| Errores introducidos a propósito en el motor | 14: 13 detectados tras ampliar las pruebas. El restante (patrón que empieza antes del extremo del impulso) no tiene prueba propia |

### Corrección 0.3.1: el aviso cambiaba sin parar

En el teléfono, la 0.3 alternaba entre «No se distinguen velas japonesas» y «Confirmando la lectura». Se reprodujo con un gráfico animado que copia las medidas y colores de las capturas del usuario.

| Causa | Corrección |
|---|---|
| La línea vertical de cierre de compra y la vela recién nacida parecían velas ilegibles | Se reconocen y ya no descartan la imagen |
| Una sola imagen dudosa reiniciaba toda la confirmación | Se admiten dos seguidas. Mientras dura la duda no se muestra ninguna señal |
| La línea de precio tapaba el borde de una vela o una vela plana | Se tolera hasta 6 píxeles en pocas velas y se vuelve a medir cuando la línea se aparta |
| La barra PUT/CALL podía leerse como una vela | Se excluye |
| El semáforo podía tapar media vela y falsear su tamaño | Las velas tapadas no se usan; si son las últimas, pide apartarlo |

Resultado en 18 simulaciones de 3 minutos (1.044 imágenes): ningún cambio de aviso después de confirmar, 6 imágenes en duda y un error máximo de 3,5 píxeles. En los primeros segundos de cada vela la lectura puede ir una vela por detrás. **Falta comprobarlo en el teléfono.**

### Corrección 0.3.2: «imagen negra» y opciones digitales

| Causa | Corrección |
|---|---|
| La captura conservaba la forma vertical al girar el teléfono: el gráfico llegaba en una franja, con el 80 % en negro. Es la causa más probable del aviso; no se reprodujo en el teléfono del usuario | La captura cambia de forma con el giro |
| En Digital, la vela en curso queda bajo el anillo del precio | El punto o anillo del precio indica cuál es la vela en curso |
| El icono rojo del reloj podía leerse como una vela | Nada a la derecha del punto del precio cuenta como vela |
| El precio «STR» del panel podía confundirse con el actual | Se descarta lo que queda más allá del eje de precios |

- **Giro, en emulador Android 14:** la captura pasó de 720×1560 a 1560×720 y volvió. Tras cada giro leyó las velas. En horizontal no leyó la temporalidad, con la letra muy pequeña del simulador.
- **Captura real en Digital:** 65 velas, activo, cuenta, temporalidad, vencimiento y precio correctos, con los textos transcritos a mano.
- **Gráfico en movimiento:** 32 simulaciones de 3 minutos (1.856 imágenes), ningún cambio de aviso tras confirmar, 6 imágenes en duda y un error máximo de 3,5 píxeles.

**Falta comprobarlo en el teléfono.**

### Corrección 0.3.3: «No se pudo leer la escala de precios»

En la captura de USD/JPY, la app solo conservaba 5 velas de 116 y perdía el máximo y el mínimo que necesita para la escala.

| Causa | Corrección |
|---|---|
| Las velas grises, sin cuerpo, tienen un tono azulado que quedaba fuera del límite de color | Se reconocen |
| La línea de precio tapaba velas sin cuerpo o cortaba su mecha | Se deducen de la mecha visible. Sin mecha visible no se inventan |
| Con pocos números en el eje, la escala dependía del máximo y el mínimo | Cada número se une a su línea de cuadrícula |
| Los dos colores del precio podrían partir su lectura | Se usa la altura del punto del precio |

- **Captura real:** 115 velas cerradas y la vela en curso. Máximo y mínimo a menos de 0,001 de los que escribe IQ Option, con los textos transcritos a mano.
- **Gráfico en movimiento, ahora con velas grises:** 32 simulaciones de 3 minutos, ningún cambio de aviso tras confirmar, 8 imágenes en duda y un error máximo de 3,5 píxeles.

**Falta comprobarlo en el teléfono.**

### Corrección 0.3.4: activo equivocado y ejes con números enteros

En la captura de Apple había tres pestañas abiertas. La app tomaba USD/JPY, que estaba en otra pestaña, y no aceptaba los números 345, 344 y 343 del eje.

| Causa | Corrección |
|---|---|
| Se elegía el único nombre de la lista conocida, aunque su pestaña no fuera la activa | En horizontal solo vale la pestaña resaltada. Si no se ve, no se elige otra: NO OPERAR |
| Solo se admitían precios con decimales | Se admiten enteros a la derecha del gráfico, si quedan alineados |
| El máximo o el mínimo podían pertenecer a una vela no leída y desviar la escala | La escala sale del eje. Los rótulos solo comprueban; si no hay eje, deben coincidir a 1,5 píxeles con el precio |
| Se perdían mechas muy finas, de color apagado | Se reconocen por el color dominante |

**Importante:** en las versiones anteriores, con varias pestañas abiertas, el nombre del activo mostrado podía no ser el del gráfico. No uses esos resultados.

Con la captura real, la lectura sigue siendo correcta aunque falte cualquiera de los seis números. Los textos se transcribieron a mano. **Falta comprobarlo en el teléfono.**

### Estrategias complementarias (0.4.0)

En 649.200 velas aleatorias, donde nadie puede acertar más de la mitad:

| Estrategia | Señales | Acierto a 1 vela | Acierto a 5 velas |
|---|---|---|---|
| Fibonacci | 4.032 | 50,9 % | 49,7 % |
| Medias | 8.056 | 50,0 % | 49,9 % |
| Rango | 566 | 50,7 % | 50,0 % |

- Con las tres, aparece una señal cada 51 velas de media; solo con Fibonacci, una cada 161. **Más señales no significa mejores señales.**
- Desde la imagen se obtuvieron 58 de 60 señales de medias y 40 de 40 de rango. Ninguna salió en dirección contraria.
- La fase 11 debe medir cada estrategia por separado y retirar la que no aporte.

### Control en mercado aleatorio

649.200 velas al azar por ronda, tres rondas y unas 4.000 señales en cada una. El acierto quedó entre el **49 y el 51 %** en todos los plazos.

Es lo que debe ocurrir: en un mercado al azar nadie puede acertar más. Confirma que el motor no usa información futura. **No dice nada sobre su acierto en IQ Option.** Con un pago del 85 % hace falta superar el 54,05 % solo para no perder.

Solo con Fibonacci, allí apareció una señal cada 160 velas, aproximadamente. En velas de 1 minuto serían 2 o 3 horas de media; en un mercado real puede variar mucho.

### Emulador Android 14

| Prueba, con el gráfico inventado del simulador | Resultado |
|---|---|
| Señal desde la imagen | SUBIR con 79 puntos, igual que el motor con los datos exactos. 62 velas leídas |
| Semáforo encima del gráfico | La app no reconoció el activo y se quedó en NO OPERAR |
| Salir de la app | Se detuvo en 1,4 segundos; el objetivo es 1 segundo |
| Texto «Vence en… · válida hasta…» | Quedaba cortado. Corregido y visto en pantalla |
| La señal se apaga sola | **No se vio en pantalla**: el emulador se cerró antes. Está cubierto por pruebas automáticas; compruébalo en tu teléfono |

Tras esa prueba ajusté la hora límite: ahora es el cierre exacto de la vela siguiente, no una vela entera desde el aviso. Ese cambio solo tiene prueba automática.

Este emulador tardó de 1 a 2 minutos por lectura. Ese tiempo no representa el de un teléfono.

## Interpretaciones que debes conocer

El informe aprobado no detallaba estos puntos. Los concreté así y son valores iniciales:

| Punto | Cómo quedó |
|---|---|
| «Retroceso débil» (−10) | Dura menos de 3 velas o baja más rápido de lo que subió el impulso |
| «Confluencia contraria» (−10) | Media y RSI en contra, o menos de 1 ATR hasta el extremo anterior |
| CHoCH en contra (−15) | No resta puntos: bloquea, porque ya no hay tendencia clara o se perdió el origen. Es más estricto |
| Vencimiento | Los seis se admiten por igual. La app **no recomienda** ninguno: faltan datos |

## Limitaciones

- **Señales sin estadísticas.** La app no guarda todavía ni las señales ni sus resultados. Eso llega en la fase 9; hasta entonces, anótalos a mano.
- **Retraso.** Entre el cierre de la vela y el aviso pasan varias lecturas. En 1:00 y 1:30 ese retraso pesa mucho. Falta medirlo en tu teléfono.
- **Límite de compra.** Con hora fija se supone que la compra cierra 30 segundos antes; la app no lee ese límite.
- **50 velas.** Sin ellas siempre dirá NO OPERAR.
- **Precios OTC.** Los fija la plataforma; un resultado en OTC no sirve para el mercado normal, ni al revés.

## Pendiente

1. Probar las señales en tu teléfono con IQ Option.
2. Fase 8: interfaz definitiva.
3. Fase 9: historial y medición de los seis vencimientos.
4. Fase 10: capital, riesgo y límite diario (V16).
5. Fase 11: backtesting con datos históricos y evaluación en DEMO. Solo entonces podrá decirse si un vencimiento funciona.

## Prueba en tu teléfono

Hazla en la **cuenta de práctica**, como acordamos para las pruebas iniciales.

1. Instala la 0.4.0 encima de la anterior.
2. Abre un gráfico de velas con más de 50 visibles y un vencimiento de 1 minuto o más.
3. Déjalo quieto. Es normal ver NO OPERAR durante horas.
4. Con cada motivo nuevo, comprueba si coincide con lo que ves en el gráfico.
5. Si aparece SUBIR o BAJAR, despliega el semáforo y haz una captura en ese momento. Comprueba que se apaga a la hora indicada.
6. Anota el precio de la señal y el de 1:00, 1:30, 3, 5, 10 y 15 minutos después.

## Archivos

| Ruta | Cambio |
|---|---|
| `nucleo-analisis/…/Patrones.kt` | Nuevo: patrones, rechazo, media y RSI |
| `nucleo-analisis/…/MotorDecision.kt` | Nuevo: bloqueos, puntos y decisión |
| `nucleo-analisis/…/GestorSenal.kt` | Nuevo: vigencia y una señal por impulso |
| `nucleo-analisis/…/Fibonacci.kt`, `Parametros.kt` | Motivos nuevos, fuerza de la ruptura y valores iniciales |
| `nucleo-vision/…/Lectura.kt`, `TextosPropios.kt` | Vencimiento con hora fija y nuevos textos del semáforo |
| `app/…/ServicioAnalisis.kt`, `Estado.kt`, `SemaforoFlotante.kt`, `MainActivity.kt` | Señales, desglose y noticias |
| `simulador/…/Grafico.kt` | Escenario con señal |
| Pruebas | `MotorDecisionTest.kt` y `DictamenTest.kt` nuevos; `DeImagenAFibonacciTest.kt` ampliado |
