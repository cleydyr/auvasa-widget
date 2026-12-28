# auvasa-widget

**Português** · [Español](README.es.md)

Widget de Android para os ônibus urbanos de **Valladolid (AUVASA)**, usando os
[dados abertos da AUVASA](https://www.auvasa.es/empresa/datos-abiertos/).

## O que faz

- **Widget de paradas** – ao colocar o widget na tela inicial você escolhe até
  5 paradas (e a ordem delas); para cada uma ele mostra as linhas que passam
  ali, o destino e quantos minutos faltam para os próximos dois ônibus. Com
  várias paradas, a lista rola dentro do widget. Para mudar as paradas, toque
  e segure o widget e escolha reconfigurar. Toque no ícone ↻ para atualizar; ele
  também se atualiza sozinho cerca de uma vez por minuto com a tela ligada. O
  Android pode atrasar essa atualização; na economia de bateria os minutos
  continuam contando, mas a AUVASA só é consultada a cada 15 min ou mais.
  Tocar no widget abre a parada no app.
- **Tempo real + horário** – os minutos vêm do feed GTFS‑Realtime da AUVASA.
  Quando um ônibus não tem dado em tempo real, mostra-se o horário teórico
  marcado com `≈`.
- **Horários por linha e parada** – no app, escolha uma linha → sentido →
  parada (ou uma parada → linha) para ver o quadro de horários do dia, com
  navegação entre dias (dias úteis, sábados, feriados via `calendar_dates`).
- Busca de paradas por nome ou número.

## Fontes de dados

| Dado | URL |
| --- | --- |
| GTFS estático (paradas, linhas, horários) | `http://212.170.201.204:50080/GTFSRTapi/api/GTFSFile` |
| GTFS‑Realtime (trip updates) | `http://212.170.201.204:50080/GTFSRTapi/api/tripupdate` |

O servidor da AUVASA só fala HTTP, por isso `network_security_config.xml`
libera tráfego sem TLS **apenas** para esse IP. O GTFS estático é baixado na
primeira execução e atualizado semanalmente (Wi‑Fi) ou pelo botão
"Actualizar".

## Estrutura

- `core/` – Kotlin/JVM puro, sem Android: leitor CSV do GTFS, calendário de
  serviço (`calendar` + `calendar_dates`), parser do GTFS‑Realtime e o cálculo
  de chegadas (hora absoluta, atraso da própria parada, propagação do atraso
  da parada anterior, viagens canceladas/paradas puladas). Tem testes.
- `app/` – app Android (Jetpack Compose + Material 3), widget com Jetpack
  Glance, atualização com WorkManager, banco SQLite local com o GTFS.

## Compilar

Requer JDK 17 e o Android SDK (API 35).

```bash
./gradlew :app:assembleDebug
```

Somente os testes do módulo `core` (não precisa do Android SDK):

```bash
./gradlew -PcoreOnly :core:test
```

O workflow `.github/workflows/build.yml` roda os testes e gera o APK de debug
como artefato a cada push.
