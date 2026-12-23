# IQ OPTION AI ANALYZER: arquitectura (fase 3)

Estado: **aprobada por el usuario**. El avance real está en el [informe de las fases 4 y 5](fase-4-5-informe.md).

**Cambio al aprobarla:** la app funciona en cuentas PRACTICE y REAL. Muestra la modalidad y no se bloquea por ella; si no puede leerla, indica «Desconocida». Se retira por eso el bloqueo V02.

Las reglas V01–V16 y la puntuación vienen del [informe de las fases 1 y 2](fase-1-2-informe-estrategias.md). Los valores marcados **[P]** son propuestas mías que se ajustarán con datos.

## 0. Resumen

- **Es viable en principio, con una condición sin comprobar:** que IQ Option permita capturar su pantalla en tu teléfono. Todo depende de eso.
- **Todo funciona dentro del teléfono.** La app no tendrá permiso de internet ni servicio de accesibilidad, así que no podrá enviar capturas ni pulsar nada.
- **Para ver el semáforo sin salir de IQ Option hace falta una ventana flotante pequeña.** Si abres la app para mirarlo, IQ Option deja el primer plano y el análisis se detiene.
- **La primera versión usa reglas, no un modelo de IA.** Cada resultado se puede explicar y repetir. Pese al nombre, no presentaré la app como "IA que predice".
- **Cada señal se medirá a la vez en tus seis vencimientos.** Así los comparas sin operar más.

### Lo que cambia con lo investigado

| Hallazgo | Consecuencia |
|---|---|
| El blog de IQ Option indica que las opciones digitales vencen a **1, 5 o 15 minutos** y las binarias desde 1 minuto hasta 1 mes [1][2] | 1:30, 3 y 10 minutos no estarían disponibles en digitales. La app registrará también el **tipo de opción** |
| En las digitales el pago depende del precio de ejercicio (*strike*) [2] | No se puede aplicar un pago fijo del 80 %: se guarda el de cada señal |
| El vencimiento aparece en el gráfico como línea roja y el límite de compra como línea blanca punteada [1] | Son dos referencias visuales para leer el tiempo restante |
| Las condiciones vigentes (21/10/2026) no mencionan herramientas de análisis visual. Sí sancionan el software de alta frecuencia destinado a manipular la plataforma [3] | No encontré una prohibición expresa, pero **tampoco una autorización**. Conviene preguntar a su soporte |
| Esas condiciones prohíben usar la marca **IQOPTION** sin permiso escrito (anexo 1, 6.5) [3] | El nombre actual puede ser un problema si distribuyes la app. Propongo un nombre visible neutro |
| Los gráficos son "indicativos" y su precio es (compra + venta)/2 (anexo 1, 5.2–5.3) [3] | El resultado calculado puede diferir del oficial en cierres ajustados |
| El precio OTC se forma con datos de órdenes de los clientes (anexo 1, 10.2) [3] | Los resultados OTC se separan siempre |

Leí las condiciones buscando estos temas; no es una revisión legal completa ni específica de tu país.

## 1. Arquitectura general

Tres principios:

1. **Ante la duda, NO OPERAR.** Cada etapa entrega un dato confirmado o un motivo de rechazo. Nunca un valor supuesto.
2. **Núcleo separado de Android.** Visión, Fibonacci, puntuación, estadísticas y capital son código Kotlin puro. Se prueban en un ordenador, sin teléfono.
3. **Flujo en un solo sentido.** La app recibe imágenes y muestra un resultado. No existe ningún camino de vuelta hacia IQ Option.

```mermaid
flowchart LR
    IQ["IQ Option: PRACTICE o REAL"] -->|"imagen autorizada"| CAP["Captura"]
    CAP --> GUA{"Guardián: primer plano"}
    GUA -->|"no"| PAR["Detener"]
    GUA -->|"sí"| VIS["Visión: gráfico confirmado"]
    VIS -->|"dudoso"| NO["NO OPERAR y motivo"]
    VIS --> MOT["Motor: Fibonacci y confirmaciones"]
    MOT --> BLO{"Bloqueos V01 a V16"}
    BLO -->|"alguno activo"| NO
    BLO -->|"ninguno"| PUN["Puntuación"]
    PUN --> SEM["Semáforo flotante"]
    NO --> SEM
    SEM --> TU["Tú decides y operas"]
    PUN --> HIS[("Historial local")]
    NO --> HIS
```

## 2. Módulos y comunicación

| Módulo | Tipo | Responsabilidad |
|---|---|---|
| `app` | Android | Pantallas, permisos y semáforo flotante |
| `captura` | Android | Captura, detección de primer plano y lectura de textos |
| `datos` | Android | Base de datos local y exportación |
| `nucleo-vision` | Kotlin puro | Imagen → velas, escala, activo, temporalidad y vencimiento |
| `nucleo-analisis` | Kotlin puro | Estructura, Fibonacci, confirmaciones, bloqueos y puntuación |
| `nucleo-registro` | Kotlin puro | Resultados, estadísticas, capital y riesgo |

```mermaid
flowchart TD
    app --> captura
    app --> datos
    app --> V["nucleo-vision"]
    app --> A["nucleo-analisis"]
    app --> R["nucleo-registro"]
    captura --> V
    datos --> A
    datos --> R
    V --> A
    R --> A
```

Las flechas significan "depende de". `nucleo-analisis` no depende de nadie: no sabe si las velas vienen de una pantalla o de un archivo histórico. Por eso **el mismo motor sirve para DEMO y para backtesting**.

### Datos que se intercambian

| Mensaje | Contenido | De → a |
|---|---|---|
| `Fotograma` | Imagen, tamaño y hora. Solo en memoria | captura → visión |
| `LecturaGrafico` | Activo, OTC sí/no, tipo de opción, temporalidad, vencimiento, velas y confianza de cada dato | visión → análisis |
| `Contexto` | Activo + temporalidad + vencimiento + tipo de opción. Si cambia, se anula todo | visión → análisis |
| `Dictamen` | SUBIR, BAJAR o NO OPERAR; puntuación, motivos, bloqueos y niveles | análisis → semáforo e historial |
| `Resultado` | Precio final en cada vencimiento medido | registro → historial |

### Estados

```mermaid
stateDiagram-v2
    [*] --> Detenido
    Detenido --> Verificando: Inicias y autorizas la captura
    Verificando --> Leyendo: IQ Option visible
    Verificando --> Detenido: No se confirma a tiempo
    Leyendo --> Vigilando: Gráfico leído con seguridad
    Vigilando --> Senal: Vela cerrada, sin bloqueos y puntuación suficiente
    Senal --> Vigilando: Caduca
    Vigilando --> Leyendo: Cambia el contexto
    Senal --> Leyendo: Cambia el contexto
    Leyendo --> Detenido: IQ Option deja el primer plano
    Vigilando --> Detenido: IQ Option deja el primer plano
    Senal --> Detenido: IQ Option deja el primer plano
```

Salvo en `Senal`, el semáforo muestra NO OPERAR o "detenido". Para reanudar tras una detención, tú vuelves a iniciar el análisis.

## 3. Tecnologías

| Tecnología | Uso | Por qué |
|---|---|---|
| Kotlin y corrutinas | Toda la app | Lenguaje recomendado en Android; permite el núcleo sin Android |
| Jetpack Compose | Interfaz | Menos código para una interfaz oscura y simple |
| MediaProjection | Captura | Es el mecanismo oficial y exige tu consentimiento |
| ML Kit, versión incluida en la app | Leer activo, precios y tiempos | Gratuito y local. Suma unos 4 MB por arquitectura [4] |
| Room (SQLite) | Historial | Base de datos local oficial |
| Procesado propio en Kotlin | Detectar velas por color y forma | Se prueba en PC y no añade librerías nativas |
| JUnit | Pruebas automáticas | Se ejecutan sin teléfono |

**Aplazadas:**

- **OpenCV**: potente, pero pesada. Solo se añade si las capturas demuestran que el procesado propio no basta.
- **Modelo de IA**: necesitaría muchas capturas etiquetadas y sería más difícil de explicar. No hace falta para medir velas en una imagen nítida.
- **Servicios en la nube**: ninguno. No hay coste mensual.

**Android mínimo propuesto: 11; recomendado: 14 o superior.** Android 14 añadió la captura de una sola app y avisos de visibilidad [5]. Lo confirmo cuando sepa tu versión. Las versiones de las librerías se fijarán al empezar la fase 4, usando solo versiones estables.

## 4. Captura y permisos

### Funcionamiento

1. Pulsas **Iniciar análisis**.
2. Android pide permiso. Debes elegir **"Una sola app" → IQ Option**.
3. Un servicio visible mantiene la captura, con una notificación permanente para detenerla.
4. Se analizan 1 o 2 imágenes por segundo [P]; las demás se descartan.
5. Al detenerse, se liberan la captura y la memoria.

Android exige permiso **en cada sesión** y corta la captura si bloqueas la pantalla en Android 15 QPR1 o posterior [5].

La opción de una sola app excluye notificaciones y barras del sistema [5]. La app recomendará siempre esa opción, pero quien elige en el diálogo de Android eres tú.

### Permisos

| Permiso | Motivo | ¿Obligatorio? |
|---|---|---|
| Captura de pantalla | Observar el gráfico | Sí, en cada sesión |
| Servicio en primer plano de captura | Lo exige Android 14 | Sí, automático |
| Mostrar sobre otras apps | Semáforo flotante | Sí para usarlo sin salir de IQ Option |
| Acceso a datos de uso | Confirmar que IQ Option está delante | Sí, se activa en Ajustes |
| Notificaciones | Mostrar el aviso con el botón de detener | Recomendado |

**Permisos que no tendrá:** internet, accesibilidad, SMS, contactos, almacenamiento general, cámara, micrófono y ubicación.

### Semáforo flotante

- Pequeño, movible y colocado fuera de los botones de IQ Option.
- Solo recibe toques en su propia superficie. No los reenvía ni los simula.
- En captura de una sola app no debería aparecer en la imagen. En pantalla completa sí, por lo que se excluiría su zona. Ambas cosas se prueban en P0.

### Privacidad

- Las imágenes no se guardan. Solo se conservan datos del gráfico.
- De la zona del saldo solo se usa el rótulo de la cuenta. **El saldo no se registra.**
- Guardar capturas para corregir errores será una opción manual, apagada por defecto.

## 5. Detectar que IQ Option está en primer plano

Ninguna señal basta por sí sola. Se exigen todas las disponibles:

| Comprobación | Qué aporta | Límite |
|---|---|---|
| Datos de uso de Android | Identifica la app `com.iqoption` al abrirse o pausarse | Puede llegar con retraso |
| Aviso de visibilidad de la captura (Android 14+) | Avisa si lo capturado deja de verse | Visible no equivale a primer plano, por ejemplo en pantalla dividida |
| Aspecto de la pantalla | Reconoce elementos propios de IQ Option | Cambia si actualizan su diseño |

Si una falla o se contradicen, la captura se pausa y el análisis se detiene (V01). En Android 15 o posterior, la consulta de uso se puede limitar a IQ Option [6]. En versiones anteriores Android devuelve eventos de otras apps: se descartan al momento y no se guardan.

**Modalidad de cuenta:** se lee del rótulo (PRACTICE o REAL) y es informativa. Si no se ve o aparecen ambas, se muestra «Desconocida». No se deduce por el saldo ni por su color.

## 6. Reconocimiento visual

| Dato | Método | Cuándo se rechaza |
|---|---|---|
| Zona del gráfico | Ejes, rejilla y márgenes | Gráfico tapado o menú abierto |
| Tipo de gráfico | Comprobar que son velas japonesas | Línea, área o Heikin Ashi |
| Escala de precio | Leer el eje y ajustar píxel → precio | Menos de 3 etiquetas o ajuste incoherente |
| Velas | Separar por color; medir cuerpo y mechas | Velas superpuestas, cortadas o demasiado pequeñas |
| Vela abierta | Última vela y tiempo restante | No se distingue si cerró |
| Activo y OTC | Texto comparado con una lista cerrada | No coincide con claridad |
| Temporalidad | Etiqueta en pantalla **y** separación entre horas del eje | No coinciden |
| Vencimiento | Hora o duración visible y línea de vencimiento | No se ve y tú no lo indicaste |
| Pago y tipo de opción | Texto en pantalla | Se guarda como "desconocido"; no se inventa |

**Garantías:**

- Un dato solo se acepta si coincide en **3 imágenes seguidas** [P].
- Las velas cerradas no pueden cambiar. Si cambian, la lectura se descarta.
- El zoom o el desplazamiento obligan a leer la escala de nuevo.
- **Precisión mínima:** si el ATR mide menos de 8 píxeles [P], el error de lectura pesa demasiado y el resultado es NO OPERAR.
- **Velas insuficientes:** V07 exige 50 y quizá no quepan en vertical. La app irá sumando las que vea mientras el contexto no cambie. Puede haber una espera inicial.

### Temporalidad y vencimiento son datos distintos

- **Temporalidad:** cuánto dura cada vela.
- **Vencimiento:** cuánto falta para que se resuelva la operación.

En IQ Option el vencimiento puede ser una **hora fija**. Entonces el tiempo restante baja mientras esperas. La app guardará los segundos reales hasta el vencimiento, no solo la etiqueta "1 minuto".

La app solo lee estos valores. No puede cambiarlos.

## 7. Motor Fibonacci y confirmaciones

El motor se ejecuta **una vez por vela cerrada**, no con cada imagen.

```mermaid
flowchart TD
    A["Vela cerrada"] --> B{"¿Tendencia HH+HL o LH+LL?"}
    B -->|"no"| X["NO OPERAR"]
    B -->|"sí"| C{"¿Impulso válido con ruptura por cierre?"}
    C -->|"no"| X
    C -->|"sí"| D["Trazar Fibonacci una vez"]
    D --> E{"¿Retroceso en zona válida?"}
    E -->|"no"| X
    E -->|"sí"| F{"¿Vela de confirmación cerrada?"}
    F -->|"no"| X
    F -->|"sí"| G["Sumar confluencias"]
    G --> H{"¿Bloqueos o contradicciones?"}
    H -->|"sí"| X
    H -->|"no"| I["Puntuar"]
```

### Fibonacci

| Tramo | Tratamiento |
|---|---|
| 23,6 % | Se muestra; no origina señales |
| 38,2 % | Solo con tendencia fuerte y dos confluencias |
| **50–61,8 %** | Zona principal |
| 61,8–78,6 % | Válida con confirmación más estricta |
| 78,6–100 % | Sin señal nueva |
| Más de 100 % | Estructura invalidada |
| 127,2 y 161,8 % | Referencias de espacio disponible, no entradas |

El trazado queda fijo y ligado a un impulso con identificador. No se ajusta para que "encaje". Solo se sustituye si la estructura se rompe o nace otro impulso válido.

### Confirmaciones

- **Obligatoria:** patrón de vela a favor o rechazo claro de la zona.
- **Opcionales:** soporte/resistencia, media (SMA 21) y RSI respecto a 50.
- **Volatilidad:** ATR.
- **Desactivados al principio:** MACD, Bollinger, order blocks, FVG y figuras chartistas. Se activarán solo si mejoran resultados medidos.

Los indicadores se calculan con las velas leídas. No hace falta añadirlos al gráfico; de hecho, un gráfico limpio se lee mejor.

### Pocas señales

- **Una señal como máximo por impulso** [P].
- Umbral alto y mínimos obligatorios en Fibonacci y Price Action.
- Nada de avisos del tipo "casi señal". El semáforo sigue en NO OPERAR.

## 8. Puntuación y bloqueos

**Primero los bloqueos, después los puntos.** Con un bloqueo activo no hay señal, aunque la puntuación sea 100.

| Componente | Máx. | Cómo se obtiene [P] |
|---|---|---|
| Fibonacci | 25 | Impulso, hasta 13; zona, hasta 12: 50–61,8 % = 12, 61,8–78,6 % = 8, 38,2 % = 6 |
| Price Action | 20 | Patrón completo y rechazo claro = 20; solo uno = 12 |
| Tendencia | 15 | Dos secuencias HH+HL o LH+LL = 15; una = 9 |
| Estructura | 15 | Ruptura a favor con cierre = 15; débil = 8 |
| Soporte/resistencia | 10 | Coincide con la zona = 10 |
| Indicadores | 5 | Media = 3; RSI = 2 |
| Volatilidad | 5 | Dentro de lo normal = 5 |
| Reconocimiento | 5 | Todas las lecturas con confianza alta = 5 |

- Señal: **75 o más**, con mínimo 15 en Fibonacci y 12 en Price Action.
- Penalizaciones: retroceso débil −10, confluencia contraria −10, CHoCH en contra −15, reconocimiento dudoso −10.
- Si los datos no permiten distinguir "débil" de "claro", se elige el valor menor.

La pantalla dirá siempre: **"Calidad técnica, no probabilidad de ganar"**.

### Grupos de bloqueos

| Grupo | Reglas | Efecto |
|---|---|---|
| Seguridad | V01 primer plano | Detiene el análisis |
| Lectura | V03–V05, V07 | NO OPERAR; vuelve a leer |
| Técnicos | V06, V08–V14 | NO OPERAR; espera otra vela |
| Disciplina | V15 noticias, V16 límites | NO OPERAR; sigue registrando en segundo plano para estadísticas |

### Vigencia

Una señal caduca con lo primero que ocurra:

- cierra la vela siguiente;
- el precio se aleja más de 0,25 ATR [P];
- cambia el contexto;
- ya pasó el límite de compra visible.

### Ejemplo de detalle

> **SUBIR** · 82/100 · SIN VALIDAR
> EUR/USD · velas de 1 min · vence en 3:00
> Retroceso al 58 % · envolvente alcista cerrada · soporte coincidente
> ID 0042 · 10:31:02 · caduca a las 10:32:00

## 9. Historial, estadísticas y capital

### Medir seis vencimientos con una sola señal

Cuando aparece una señal, la app anota el precio y comprueba qué pasó a los **1:00, 1:30, 3:00, 5:00, 10:00 y 15:00**. El vencimiento que elegiste se marca aparte.

- Todos empiezan como **SIN VALIDAR** y tienen estadísticas independientes. Ninguno se descarta por lo que digan los documentos.
- Son resultados **hipotéticos**: no son operaciones tuyas.
- Para medir 15 minutos, IQ Option debe seguir visible con el mismo gráfico. Si no, queda "sin resultado", nunca como ganada o perdida.
- Las seis medidas nacen de la misma señal. No equivalen a seis operaciones independientes.
- Si el precio final iguala al inicial, se guarda como empate.
- Los precios se redondean al leer la imagen. Los resultados dentro del margen de error se marcan "dudoso" y no cuentan.

### Tablas

| Tabla | Contenido principal |
|---|---|
| `analisis` | Fecha, activo, OTC, tipo de opción, temporalidad, vencimiento, dictamen, puntos, nivel, confirmaciones, bloqueos y versión del método |
| `velas_analisis` | Velas que usó cada señal, para poder repetirla |
| `resultado_hipotetico` | Un registro por señal y vencimiento |
| `operacion` | Lo que tú registras a mano: monto, pago, resultado y si seguiste el plan |
| `movimiento_capital` | Ingresos, retiros y ajustes |
| `cambio_monto` | Fecha, monto anterior y nuevo, y condiciones cumplidas |
| `version_metodo` | Reglas y valores usados en cada etapa |

Los NO OPERAR repetidos por el mismo motivo se agrupan. Podrás exportar a CSV.

**Orígenes que nunca se mezclan:** histórico, hipotético, operado en PRACTICE, operado en REAL y cuenta desconocida. OTC y no OTC también van separados.

### Estadísticas

Por activo, vencimiento, temporalidad, patrón, hora y estado del mercado: señales, aciertos, fallos, empates, pago medio, resultado, racha perdedora y retroceso máximo.

Cada porcentaje mostrará **número de casos, intervalo del 95 % y acierto necesario según el pago**. Un vencimiento deja de ser SIN VALIDAR cuando [P]:

1. tiene al menos **500 señales** resueltas con la misma versión del método;
2. el extremo inferior de su intervalo supera el punto de equilibrio;
3. lo mantiene en datos que no se usaron para ajustar las reglas.

Con seis vencimientos es más fácil que uno destaque por azar, así que el intervalo se corregirá por comparar varios. "Validado" no significará rentable en el futuro.

Con pocas señales por día, reunir 500 puede llevar muchos meses. El histórico ayuda, pero no sustituye a DEMO.

### Capital: solo informativo

| Capital | 2.000 COP representan | Aviso |
|---|---|---|
| 70.000 | 2,86 % | Rojo: supera el 2 % |
| 100.000 | 2,00 % | Amarillo: supera el 1 % |
| 200.000 | 1,00 % | Dentro de la referencia |

El porcentaje se calcula con el capital actual y se ve siempre junto al monto. La app nunca lo llamará "seguro".

**Condiciones para considerar +1.000 COP.** Deben cumplirse las seis:

| # | Condición | Comprobación |
|---|---|---|
| 1 | ≥ 20.000 COP netos en el mes | Automática |
| 2 | ≥ 100 operaciones evaluadas con el mismo método | Automática; el contador reinicia si cambia el método |
| 3 | Resultado neto positivo en ese conjunto | Automática |
| 4 | Cumplimiento del plan superior al 90 % | Automática, según lo que registres |
| 5 | Rachas y retroceso máximo evaluados | La app los muestra y tú confirmas que los revisaste |
| 6 | El **nuevo** monto respeta los límites | Automática |

Si se cumplen, muestra "Condiciones cumplidas; decides tú". El cambio se escribe a mano. Si falta una, explica cuál.

**Consecuencia de la condición 6:** con un límite del 2 %, pasar a 3.000 COP exige un capital de **150.000 COP**; a 4.000, 200.000. Con 70.000 no se habilitaría aunque cumplas la meta.

## 10. Plan de pruebas

### P0. Compatibilidad de captura: lo primero de la fase 4

**Prueba previa sin instalar nada, puedes hacerla ya:**

1. Abre IQ Option en DEMO con un gráfico de velas.
2. Haz una captura normal.
3. Graba unos segundos con la grabadora del teléfono. En Android 14 o posterior, elige "una sola app" si aparece.
4. Comprueba si el gráfico se ve o sale negro.

Si sale negro, IQ Option probablemente bloquea la captura y este enfoque no sería viable. **No intentaré saltarme ese bloqueo.** Si se ve, es buena señal, pero no lo confirma del todo.

**Prueba técnica con una app mínima**, solo tras aprobar esta arquitectura. No llevará motor ni señales:

| Prueba | Se aprueba si |
|---|---|
| Captura de una sola app | El gráfico llega completo y nítido |
| Captura de pantalla completa | Igual, y se localiza el semáforo flotante |
| Salir de IQ Option | Se detiene en menos de 1 segundo, 20 de 20 veces |
| Pantalla dividida, llamada, bloqueo y giro | Siempre se detiene o vuelve a leer |
| Elegir otra app en el diálogo | No analiza nada |
| Semáforo flotante | IQ Option funciona normalmente y no se tapan sus botones |
| Sin internet | La lectura de textos funciona |
| 30 minutos seguidos | Sin cierres; se miden batería y temperatura |

Si falla la captura o la detención, **el proyecto se para y lo revisamos** antes de escribir más código.

### Pruebas siguientes

| Nivel | Qué se prueba | Criterio inicial [P] |
|---|---|---|
| Visión con gráficos generados | Velas conocidas al detalle | Error ≤ 1,5 píxeles; dirección correcta ≥ 99 % |
| Visión con tus capturas | Activo, temporalidad, vencimiento y DEMO | **Cero datos falsos aceptados**; rechazar es válido |
| Fibonacci y estructura | Casos calculados a mano | 100 % |
| Velas y patrones | Casos positivos, negativos y límite | 100 % |
| Bloqueos | Un caso por cada regla | 100 % |
| Sin mirar al futuro | Añadir velas posteriores no cambia una señal pasada | 100 % |
| Repetición | Mismos datos, mismo dictamen | 100 % |
| Capital | Las seis condiciones y sus límites | 100 % |
| Seguridad | La compilación falla si aparece accesibilidad, internet o simulación de toques | Siempre |

Cero errores en 300 lecturas solo indicaría un fallo real inferior a cerca del 1 %. Por eso se seguirá vigilando durante DEMO.

### Backtesting y DEMO (fase 11)

- Históricos en CSV que tú aportes o de una fuente pública autorizada. **Sin conexiones no oficiales a IQ Option.**
- Un histórico externo no reproduce los precios OTC de IQ Option.
- Datos separados: unos para ajustar y otros, posteriores en el tiempo, solo para comprobar.

## 11. Viabilidad

| Función | Estado |
|---|---|
| Motor Fibonacci, estructura y velas | **Viable** |
| Puntuación, bloqueos, historial, estadísticas y capital | **Viable** |
| Funcionar sin internet ni accesibilidad | **Viable**; confirmar con ML Kit en P0 |
| Semáforo flotante | **Viable en Android**; falta probarlo sobre IQ Option |
| Capturar IQ Option | **Requiere prueba**: decide el proyecto |
| Detener al salir de IQ Option | **Requiere prueba** de rapidez y fiabilidad |
| Leer velas con precisión | **Requiere prueba** con tus capturas |
| Leer activo, temporalidad y vencimiento | **Requiere prueba**; depende de lo que muestre la pantalla |
| Identificar PRACTICE o REAL | **Requiere prueba**; si no se logra, se muestra «Desconocida» |
| Medir hasta 15 minutos | **Viable** si mantienes el gráfico visible |
| Que tus vencimientos sean rentables | **Desconocido**; solo lo dirán los datos |
| Detectar noticias | **No viable** solo con el gráfico; las marcas tú |
| Garantizar ganancias | **No viable** |

## 12. Riesgos principales

| Riesgo | Respuesta |
|---|---|
| IQ Option bloquea la captura, ahora o en el futuro | Detener y revisar el enfoque; nunca eludirlo |
| IQ Option cambia su diseño | La lectura falla en NO OPERAR; se actualiza la visión |
| Condiciones de uso | Consultar a soporte y no usar su marca al distribuir |
| Señal tardía a 1 minuto | Medir el retraso y descartar señales caducadas |
| Ajustar las reglas hasta que el pasado "salga bien" | Versiones del método y datos de comprobación separados |

## 13. Qué necesito para avanzar

**Decisiones:**

1. **¿Apruebas esta arquitectura?** Incluye la ventana flotante y el permiso de datos de uso.
2. **¿Qué límite diario usamos en DEMO?** El informe fijó "2 pérdidas o 2 %". Con 2.000 COP sobre 70.000, la primera pérdida ya supera el 2 %. Recomiendo cortar a las **2 pérdidas** y mostrar el porcentaje como advertencia.
3. **¿Qué nombre visible usamos?** Propongo **"Fibo Analyzer"** y mantener el nombre actual solo como referencia interna.

**Materiales:**

- Resultado de la prueba previa de captura.
- Modelo del teléfono y versión de Android.
- Entre 10 y 20 capturas de DEMO. Tapa nombre, correo e ID, pero **deja visible el indicador de cuenta de práctica**, el activo, los ejes, la temporalidad y el vencimiento.
- Qué tipo de opción usas: binaria, digital o blitz.

Con tu aprobación, la fase 4 empieza por P0. El motor definitivo no se escribirá hasta superar esa prueba.

## Fuentes

Consultadas el 23/12/2026.

1. [IQ Option: guía de opciones binarias](https://blog.iqoption.com/en/how-to-trade-binary-options-an-a-z-guide-from-iq-option/)
2. [IQ Option: guía de opciones digitales](https://blog.iqoption.com/en/how-to-trade-digital-options-an-advanced-version-of-binary-options)
3. [IQ Option: condiciones, actualizadas el 21/10/2026](https://iqoption.com/en/terms-and-conditions/terms-conditions) ([PDF](https://static.cdnroute.io/files/storage/public/db/8c/qd2if3ts707ksqfg.pdf))
4. [Google: reconocimiento de texto con ML Kit](https://developers.google.com/ml-kit/vision/text-recognition/v2/android)
5. [Android: MediaProjection](https://developer.android.com/media/grow/media-projection)
6. [Android: UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager)

---

*Herramienta de análisis educativo. No es asesoramiento financiero. Las opciones pueden causar la pérdida total del monto invertido en cada operación.*
