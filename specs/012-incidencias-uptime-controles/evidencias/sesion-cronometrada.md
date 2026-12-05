# T120: sesión cronometrada de SC-101 y SC-108

El 5 de diciembre de 2026, de 15:54 a 15:58 (hora de Ecuador), en el sandbox `Feature012BrowserSandbox` con datos sintéticos y el frontend en `127.0.0.1:4208`. No se usó producción. El responsable inició la sesión en el navegador; **los registros los operó Claude** en el panel del navegador, a 1440 × 900 px, con la orden del responsable de realizar los pendientes. Los tiempos son de reloj: desde que la pantalla del Registro queda lista hasta el aviso «Incidencia registrada sin ticket». Ya incluyen la latencia de cada acción del agente.

Este cronómetro no reemplaza a una persona: comprueba que el flujo cabe con holgura en la meta y muestra dónde se detiene quien registra. El cronómetro con un analista queda como seguimiento con el primer uso real, igual que SC-001 y SC-007 en la Feature 010.

## SC-101: cinco registros sin ticket (meta: menos de 90 s cada uno)

| # | Caso | Clase | Tipo | Tiempo | Resultado |
|---|---|---|---|---|---|
| 1 | A1: puesto 2 de una estación en espera de conexión | Equipo, conector 2 | Espera de conexión | **20,5 s** | `Sin ticket · 84E48CDC`, T0 registrado |
| 2 | A2: equipo desconectado, reinicio remoto desde Wallbox | Equipo completo | Desconexión | **24,9 s** | `Sin ticket · 36BC5ED1` |
| 3 | A3: el chatbot no responde | Servicio de chatbot, parcial | Falla del servicio de chatbot | **20,5 s** | `Sin ticket · D367E917` |
| 4 | Otra clase: barrera de ingreso | Elemento del sitio | Falla de elemento del sitio | **53,9 s** | `Sin ticket · 592F5DB3` |
| 5 | Otro tipo sobre un equipo con un caso abierto | Equipo, conector 1 | Paro de emergencia | **31,5 s** | `Sin ticket · 22F2A684`, con «Registrar de todos modos» y su motivo |

- Los cinco cumplen la meta; el más lento usó el 60 % del tiempo.
- El registro 4 se demoró porque «Equipo de referencia del sitio» es obligatorio y no se llenó a la primera. El error «Elija el equipo de referencia del sitio.» apareció junto al campo y lo escrito se conservó.
- El registro 5 mostró el aviso de casos abiertos del mismo equipo y pidió el motivo antes de guardar.
- Ninguno consumió número: «Numeración» siguió en `TICKET-9001` después de los cinco.
- Los hitos T1 a T4 y el cierre de una incidencia sin ticket se recorrieron en el sandbox el mismo día, al verificar la corrección de T121. No se repitieron aquí.

## SC-108: cinco cifras del tablero de Uptime (meta: menos de 10 s cada una)

Vista «Semanas oficiales», sin filtros, con el corte de las 15:57. Cada cifra tiene su método escrito junto a ella. Se leen sin abrir nada:

| # | Cifra | Qué es y con qué método, según la pantalla |
|---|---|---|
| 1 | 70,68 % | «Informe semanal oficial»: la media de los 4 pares conector-semana oficiales del 2 al 29 de noviembre. Se comprobó el cálculo: (97,68 + 0 + 88 + 97,02) / 4 |
| 2 | 61,89 % | Semana del 2 al 8 de noviembre, método «Informe semanal oficial»: la media de sus tres conectores |
| 3 | 97,02 % | Semana del 9 al 15 de noviembre: «Calculado con los cuatro estados entregados por Enerlink», con vía «Captura» y su horario real |
| 4 | 0,00 % | Conector 2, semana del 2 al 8 de noviembre: «Porcentaje informado por Enerlink», con vía «Excel semanal». Se muestra como 0,00 %, no como dato faltante |
| 5 | «En revisión» | Semana del 23 al 29 de noviembre: tiene un duplicado y queda fuera de la cifra; el bloque lo cuenta en «En revisión: 1» |

- La semana del 16 al 22 de noviembre se muestra «Sin medición», distinta de 0 %.
- No hubo una semana calendario exacta: el bloque dice «No hay semanas calendario exactas validadas en esta vista». La distinción entre los dos métodos está cubierta por las pruebas del tablero y por `quickstart.md`.
- La categoría «provisional» ya no existe: el responsable la retiró el 2026-12-05 (T122).

## Observaciones

1. **Corregida en esta sesión.** En una incidencia sin ticket, el diálogo de cierre se titulaba «Cerrar ticket». El de reapertura decía «Reabrir ticket» y que «el ticket conserva su número». El aviso de casos abiertos decía «tickets abiertos» aunque listaba casos sin ticket. Ahora:
   - Cierre: «Cerrar incidencia».
   - Reapertura: «Reabrir incidencia», con el aviso «La incidencia conserva sus episodios anteriores y sigue sin número de ticket».
   - Aviso de casos abiertos: «ya tiene casos abiertos» y «Agregar seguimiento a ese caso».

   Pruebas en `close-dialog.spec.ts`, `reopen-dialog.spec.ts` y `ticket-create-dialog.spec.ts`. Se verificó en el navegador.
2. **Para que la decida el responsable, no bloquea.** En «Más reciente», el encabezado dice «Semana de referencia 2026-11-23». El bloque oficial, en cambio, muestra la última semana con cifra oficial: del 9 al 15 de noviembre, con 97,02 %. Esto pasa porque la del 23 está en revisión. El bloque nombra su semana, así que la cifra se identifica bien. Aun así, quien mira puede no notar que la semana más reciente está pendiente. Una mejora posible: avisar «La semana del 23 de noviembre está en revisión» en esa vista.

## Resultado

SC-101 cumple con holgura: el peor caso tardó 53,9 s de 90. SC-108 cumple: cada cifra lleva su método al lado y se lee sin abrir nada. Queda como seguimiento el cronómetro con un analista en el primer uso real.
