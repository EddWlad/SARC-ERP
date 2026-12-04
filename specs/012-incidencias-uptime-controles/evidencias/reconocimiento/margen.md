# Margen de 7 días del reconocimiento (FR-120.6, quickstart §B3)

**Fecha**: 2026-12-01 · **Copia**: nocturna `sarc-20261201T0700Z` (última migración V022) restaurada en un PostgreSQL 18 desechable · **Política**: `012-WEEKLY-1` · **Resumen agregado**: [`preview-2026-12-01.json`](preview-2026-12-01.json)

## Resultado

| Dato | Valor |
|------|------:|
| Lecturas evaluadas | 373 |
| Capturas con horario real (con margen calculado) | 259 (el margen solo se calcula si la lectura llega a ese punto de la política; el resto de las 265 con rango real se descartó antes por otro motivo) |
| Fin de la ventana **posterior** en más de 7 días al fin de la semana | **0** |
| Fin de la ventana **anterior** al fin de la semana | **1** (0,39 % de 259) |
| Reconocidas como oficiales | 363 |

Histograma del margen (días entre el fin de la semana y el fin real de la captura):

| `<0` | `0-1` | `1-3` | `3-7` | `7-10` | `>10` |
|-----:|------:|------:|------:|-------:|------:|
| 0 | 258 | 0 | 1 | 0 | 0 |

Sensibilidad (lecturas elegibles según el margen permitido): 3 días → 365 · **7 días → 366** · 10 días → 366.

## Lectura

- **El margen de 7 días no deja fuera ninguna captura**: ninguna termina más de 7 días después de la semana. La única lectura que acepta con margen mayor de 3 días termina 7 días menos un minuto después (`3-7`); con 3 días quedaría fuera. Con 10 días no se gana ninguna lectura más.
- **Criterio de §B3** («menos del 1 %»): se cumple por el lado posterior (0 de 259).
- **Hallazgo para la revisión humana**: una captura de «Últimos 7 días» de la semana 2026-11-23 termina **60 segundos antes** del fin de la semana (domingo 23:59:00 en vez de lunes 00:00:00). FR-120.6 pide que su fin «no sea anterior al fin de la semana», así que la política la manda a revisión como `INCOHERENT_WEEK` (motivo interno `WINDOW_MARGIN`) y **no entra en la cifra oficial** hasta que un analista la decida. Es 1 de 259 capturas con horario (0,39 %), pero es una semana operativamente válida, por lo que §B3 pide llevar el caso a la revisión humana antes de publicar.
  - **Decisión del responsable (2026-12-01): la decide el analista** desde «Casos semanales»; FR-120.6 no cambia y no se admite tolerancia. En «Casos semanales» las lecturas fuera del margen muestran «Aceptar como oficial» (decisión `CHOOSE` con justificación, vigente mientras la lectura siga en la misma revisión validada) y «Mantener provisional»; la lectura nunca cambia.
  - Opciones que se consideraron (no se cambió nada): (a) dejar la regla como está y que el analista decida este caso desde «Casos semanales»; (b) admitir una tolerancia de unos minutos antes del fin de la semana en FR-120.6, lo que sí es un cambio de política.
  - Las demás 258 capturas terminan exactamente a las 00:00:00 del lunes (257) o 7 días menos un minuto después (1).

## Cómo se obtuvo

`GET /api/v1/uptime/weekly-official/recognition/preview` sobre la copia, sin escribir nada. El margen por lectura quedó además en el libro (`margin_days`) tras aplicar. No se guardan datos identificables: solo conteos y distribuciones.
