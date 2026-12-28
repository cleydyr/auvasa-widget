# auvasa-widget

[Português](README.md) · **Español**

Widget de Android para los autobuses urbanos de **Valladolid (AUVASA)**, a partir de los
[datos abiertos de AUVASA](https://www.auvasa.es/empresa/datos-abiertos/).

## Qué hace

- **Widget de paradas:** al poner el widget en la pantalla de inicio eliges
  hasta 5 paradas (y su orden). Para cada una muestra las líneas que pasan por
  ella, su destino y cuántos minutos faltan para los dos próximos autobuses.
  Con varias paradas, la lista se desplaza dentro del widget. Para cambiarlas,
  mantén pulsado el widget y elige reconfigurar. Toca el icono ↻ para actualizarlo;
  también se actualiza solo más o menos una vez por minuto con la pantalla
  encendida. Android puede retrasar esa actualización; con el ahorro de batería
  los minutos siguen contando, pero AUVASA solo se consulta cada 15 min o más.
  Al tocar el widget se abre la parada en la app.
- **Tiempo real + horario:** los minutos vienen del feed GTFS‑Realtime de AUVASA.
  Cuando un autobús no tiene dato en tiempo real, se muestra el horario
  teórico marcado con `≈`.
- **Horarios por línea y parada:** en la app, elige una línea → sentido →
  parada (o una parada → línea) para ver el cuadro de horarios del día, con
  navegación entre días (laborables, sábados y festivos mediante `calendar_dates`).
- Búsqueda de paradas por nombre o número.

## Fuentes de datos

| Dato | URL |
| --- | --- |
| GTFS estático (paradas, líneas, horarios) | `http://212.170.201.204:50080/GTFSRTapi/api/GTFSFile` |
| GTFS‑Realtime (trip updates) | `http://212.170.201.204:50080/GTFSRTapi/api/tripupdate` |

El servidor de AUVASA solo funciona por HTTP, así que `network_security_config.xml`
permite tráfico sin TLS **solo** para esa IP. El GTFS estático se descarga en
la primera ejecución y se actualiza cada semana (con Wi‑Fi) o con el botón
"Actualizar".

## Estructura

- `core/`: Kotlin/JVM puro, sin Android. Contiene el lector CSV del GTFS, el
  calendario de servicio (`calendar` + `calendar_dates`), el parser de
  GTFS‑Realtime y el cálculo de llegadas (hora absoluta, retraso de la propia
  parada, propagación del retraso de la parada anterior, viajes cancelados y
  paradas omitidas). Tiene tests.
- `app/`: app Android (Jetpack Compose + Material 3), widget con Jetpack
  Glance, actualización con WorkManager y base de datos SQLite local con el GTFS.

## Compilar

Requiere JDK 17 y el Android SDK (API 35).

```bash
./gradlew :app:assembleDebug
```

Solo los tests del módulo `core` (no necesita el Android SDK):

```bash
./gradlew -PcoreOnly :core:test
```

El workflow `.github/workflows/build.yml` ejecuta los tests y genera el APK de
debug como artefacto en cada push.
