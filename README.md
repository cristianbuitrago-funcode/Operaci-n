# Fibo Analyzer

Asistente **visual** de análisis para IQ Option en Android. Observa el gráfico cuando tú lo autorizas y analiza Fibonacci, medias móviles y rangos. No opera, no toca la pantalla y no tiene permiso de internet.

> Versión de prueba 0.4.0 (fases 4 a 7). Emite SUBIR, BAJAR o NO OPERAR, **sin validar**: ninguna estadística demuestra todavía que gane.

## Módulos

| Módulo | Contenido |
|---|---|
| `nucleo-analisis` | Estructura, Fibonacci, medias, rango, patrones, confirmaciones, puntuación, decisión y vigencia de la señal |
| `nucleo-vision` | Lectura de velas, escala, activo, cuenta, temporalidad y vencimiento |
| `captura` | Captura autorizada, primer plano y lectura de textos |
| `app` | Pantalla, servicio y semáforo flotante |
| `simulador` | Gráfico inventado para probar sin IQ Option |

## Compilar y probar

Requiere JDK 21 y el SDK de Android 36 (`ANDROID_HOME`).

```bash
./gradlew :nucleo-analisis:test :nucleo-vision:test :captura:testDebugUnitTest
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
```

La compilación falla si aparece un permiso no aprobado, como internet, o un servicio de accesibilidad.

Para revisar imágenes reales sin subirlas: `FIBO_IMAGENES=/ruta ./gradlew :nucleo-vision:test --rerun`. El resultado queda en `nucleo-vision/build/lecturas`.

## Documentos

- [Estrategias y reglas (fases 1 y 2)](docs/fase-1-2-informe-estrategias.md)
- [Arquitectura (fase 3)](docs/fase-3-arquitectura.md)
- [Informe de las fases 4 y 5](docs/fase-4-5-informe.md)
- [Informe de las fases 6 y 7](docs/fase-6-7-informe.md)
