# Validación previa a la publicación (Feature 007) — Feature 011

Publicada el 2026-11-29 como `2026.11.29-53-8deb205` (Publicar #8, `COMPLETADA`). Esta lista la ejecuta el responsable; la feature no se publica sin su aprobación (FR-042). No hay migración nueva.

## Antes
- [x] Rama de la feature fusionada en `main` por pull request y CI en verde.
- [x] Candidato de versión creado automáticamente desde el CI verde de `main`.
- [ ] Ensayo sin datos de producción: arrancar el candidato contra una base desechable y recorrer Ventanas y el Tablero con usuarios de cada rol.
- [ ] Copia cifrada reciente de producción verificada (SHA-256, descifrado y `pg_restore --list`), por si hubiera que volver atrás.

## Qué cambia para el usuario
- Ventanas pasa a una fila por fecha y cargador, con «Informe PDF» y «Excel».
- Se retira «Días-equipo» del Tablero y de los informes nuevos; los archivados no cambian.
- La API de `GET /summary` deja de devolver `official.pointDays`. Si hay una pestaña abierta con la versión anterior, se recarga.
- Filtros que abarcan más de 50.000 ventanas piden acotar el período.

## Después
- [ ] Entrar con un Administrador o Analista: Ventanas muestra filas, estados y los dos botones de informe.
- [ ] Emitir un PDF y un Excel desde Ventanas y comprobar que aparecen en «Informes emitidos» como «Ventanas de intermitencia».
- [ ] Entrar con un Gerente: solo ventanas confirmadas y sin selector de estados.
- [ ] El Tablero muestra cinco tarjetas legibles y su informe PDF/Excel no menciona «Días-equipo».
- [ ] Descargar un informe de Intermitencias emitido antes de esta versión: se entrega igual que antes.
- [ ] Sin errores nuevos en el registro del servidor.
