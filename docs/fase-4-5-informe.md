# Fibo Analyzer: informe de las fases 4 y 5

Versión de prueba 0.2. **No emite SUBIR ni BAJAR**: siempre muestra NO OPERAR y el motivo. Las confirmaciones y el motor de decisión son las fases 6 y 7.

## Estado

| Módulo | Estado |
|---|---|
| Motor Fibonacci (`nucleo-analisis`) | Implementado y probado con datos generados |
| Lectura visual (`nucleo-vision`) | Implementada y probada con gráficos generados. **Falta validarla con tu app móvil** |
| Captura y detención (`captura`) | Implementada y probada en emulador. **Falta probarla en tu teléfono** |
| Pantalla y semáforo (`app`) | Versión mínima para las pruebas. La interfaz definitiva es la fase 8 |
| Historial, capital, backtesting | Sin empezar (fases 9 a 11) |

**Las fases 4 y 5 no están cerradas.** Falta la prueba P0 en un teléfono real con IQ Option. Según la arquitectura, si la captura o la detención fallan ahí, el proyecto se para y lo revisamos.

## Funcionalidades

**Fase 4, visual**

- Captura con el permiso oficial de Android, solo después de que lo autorices.
- Detección del cuerpo, la mecha y la dirección de cada vela. Los precios salen de la escala visible.
- Lectura de cuenta, activo, OTC, pago, temporalidad y vencimiento.
- Cuenta PRACTICE, REAL o Desconocida, siempre visible en el semáforo. No bloquea el análisis.
- Temporalidad y vencimiento separados. Puedes indicarlos a mano si la pantalla no los muestra.
- Al cambiar de activo o temporalidad se descarta lo acumulado.
- Una lectura dudosa se rechaza; no se completa con suposiciones.
- El análisis se detiene al salir de IQ Option, con el botón o con la ×.

**Fase 5, Fibonacci**

- ATR, pivotes, tendencia e impulso A→B.
- Retrocesos, zonas y extensiones.
- Bloqueos V07, V08, V09, V10, V12 y V13.
- Solo usa velas cerradas. El trazado no cambia mientras se forma la vela actual.

**Seguridad**

- Sin permiso de internet ni servicio de accesibilidad. No hay código que toque o deslice la pantalla.
- La compilación falla si aparece un permiso no aprobado. Se comprobó añadiendo internet a propósito.
- El registro técnico no guarda el saldo ni imágenes.

## Pruebas y resultados

### Automáticas: 48 pruebas, 46 correctas y 2 omitidas

Las omitidas necesitan imágenes externas; se ejecutaron aparte.

| Prueba | Resultado |
|---|---|
| Motor Fibonacci | 19 de 19 |
| Visión | 19 de 19 |
| Imagen → Fibonacci | 197 gráficos: 0 impulsos distintos, 3 zonas distintas, 0,09 puntos de diferencia máxima en el retroceso |
| Primer plano y detención | 7 de 7 |
| Precisión en 300 gráficos generados | 13.163 velas: 0 direcciones erróneas y 1 a más de 1,5 píxeles (1,56). 34 gráficos rechazados y 14 leídos solo en parte |
| Errores introducidos a propósito en el motor | 8 errores: 5 detectados al principio, 2 no detectados y 1 mal planteado. Tras añadir pruebas se detectan los 8 |

Los gráficos generados los dibuja este proyecto. **No demuestran la precisión con IQ Option.**

### Imágenes reales de IQ Option

Ocho imágenes públicas de la versión de escritorio, no de la móvil:

- 3 leídas completas (24, 28 y 20 velas). En una se comparó cada dirección con una anotación manual y coincidieron las 24; las otras dos se revisaron a simple vista.
- 2 leídas solo en parte.
- 3 rechazadas, sin inventar datos.

### Emulador Android 14 con el simulador del proyecto

| Prueba | Resultado |
|---|---|
| Cuenta PRACTICE | 62 velas cerradas y zona del 38,2 % identificada. El cálculo a mano con el precio en curso da un 39,7 %, coherente con esa zona |
| Cuenta REAL | Mismo resultado: 62 velas, tendencia alcista y retroceso del 38,2 %. No bloquea |
| Cuenta sin leer | Muestra «Desconocida» |
| Salir de la app | Se detuvo las 4 veces: 0,8, 1,1, 1,1 y 3,2 segundos. **Tres superan el objetivo de 1 segundo**; hay que medirlo en tu teléfono |
| Pantalla protegida | Avisa de que la imagen llega negra y no inventa datos |
| Cierre con la × | Se detiene y libera la captura |

El emulador no tiene aceleración y es muy lento: leer los textos tarda entre 27 y 55 segundos. Ese tiempo **no representa** el de un teléfono.

### Fallos encontrados y corregidos

- La línea discontinua del precio se confundía con una vela en gráficos con velas estrechas.
- La cuenta solo se veía al desplegar los detalles. Ahora está siempre visible.
- Una pantalla protegida se anunciaba como «Activo no identificado». Ahora avisa de que la captura llega negra.
- La app podía leer su propio rótulo de cuenta y confirmarse a sí misma. Ahora descarta su propia ventana.

## Primera prueba en el teléfono del usuario (versión 0.1)

**Comprobado:** IQ Option permite la captura y la app reconoció la cuenta en REAL y en PRACTICE.

**Fallos encontrados, corregidos en la 0.2:**

- Mostraba el vencimiento puesto a mano (1:00) aunque la pantalla decía «30 seg». Ahora, si el rótulo se ve, manda la pantalla.
- No reconocía OpenAI. Se añadió, y también se aceptan activos nuevos por su posición en la pestaña.
- La cuenta atrás y las líneas verticales se tomaban por velas ilegibles y se rechazaba el gráfico.
- En el móvil, los números del eje van encima de su línea. Sin corregirlo, los precios salían desplazados.
- Un vencimiento fuera de los seis acordados se avisa como «no admitido».

**Resultado con esas dos capturas:** 18 y 19 velas leídas con la dirección correcta. El mínimo calculado difiere menos de 0,006 del que escribe IQ Option. Los textos se transcribieron a mano: **la lectura automática de textos con la 0.2 falta probarla en el teléfono**. Las capturas no se guardan en el repositorio.

## Limitaciones

| Limitación | Alternativa |
|---|---|
| El motor necesita 50 velas cerradas | Alejar el zoom o dejar que se acumulen |
| El semáforo puede tapar el gráfico en pantalla completa | Usar «Una sola app» o moverlo |
| La captura de «Una sola app» no estaba disponible en el emulador | Se prueba en tu teléfono con Android 14 o superior |
| Los umbrales de Fibonacci son iniciales | Se ajustan en la fase 11 con datos |

## Pendiente

1. P0 en tu teléfono: captura, 20 salidas, llamada, bloqueo, giro, pantalla dividida y 30 minutos seguidos.
2. Validar la lectura con capturas reales de la app móvil, en PRACTICE y en REAL.
3. Ajustar los rótulos y colores que no coincidan.
4. Con lo anterior superado, fases 6 y 7.

## Prueba en tu teléfono

El APK va firmado con una firma de depuración: es solo para esta prueba. Al terminar, puedes desinstalarlo.

1. Instala el APK. Android pedirá permitir apps de origen desconocido.
2. Activa los dos primeros permisos en la app. Si «Saber si IQ Option está delante» aparece bloqueado, abre Ajustes > Aplicaciones > Fibo Analyzer > menú ⋮ > «Permitir ajustes restringidos».
3. Pulsa «Iniciar análisis», elige «Una sola app» y luego IQ Option.
4. Abre un gráfico de **velas** con al menos 50 visibles y espera un minuto.
5. Sal a la pantalla de inicio y vuelve a Fibo Analyzer.
6. Haz una captura de «Prueba de compatibilidad» y otra de «Estado».

## Archivos

| Ruta | Contenido |
|---|---|
| `nucleo-analisis/` | `Vela`, `Estructura`, `Fibonacci`, `Parametros` y sus pruebas |
| `nucleo-vision/` | `DetectorVelas`, `LectorTextos`, `LectorGrafico`, `Seguimiento`, `TextosPropios`, `Lectura`, `Imagen` y sus pruebas |
| `captura/` | `SesionCaptura`, `PrimerPlano`, `VigilanteUso`, `LectorMlKit` y su prueba |
| `app/` | `MainActivity`, `ServicioAnalisis`, `SemaforoFlotante`, `Estado`, manifiesto y recursos |
| `simulador/` | App de prueba con un gráfico inventado |
| Raíz | Configuración de compilación y `README.md` |
| `docs/` | Este informe. Modificados: fases 1-2 y fase 3, por el cambio de cuenta |
