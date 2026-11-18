# Auditoría y refactorización de EnSer

Se conservaron los cambios JSON-Patch existentes y los archivos de datos de `uploads`. No se arrancaron servicios de negocio, no se ejecutaron semillas ni migraciones y no se modificó `repomix-output.xml` (comprobado mediante SHA-256).

## Fases verificadas

| Fase | Correcciones | Verificación |
| --- | --- | --- |
| 1. Usuarios | Password de entrada sin serialización; DTO sin hashes; alta con identidad, fechas, puntos y rol elegidos por el servidor; validación por grupos. | Suite Java completa aprobada. |
| 2. Sesiones | Resultado de login separado de credenciales; JWT verificado; errores del filtro centralizados; refresh sin JWT, de un solo uso; generación de sesión y revocación en Redis; logout con eliminación de cookies; recuperación del frontend sin usuario ficticio ni cola manual. | Suite Java y pruebas de sesión del cliente aprobadas. |
| 3. Configuración y datos | Valores locales de desarrollo con sobrescrituras opcionales y keys.p12 incluido por petición del usuario; inicialización y DDL desactivados; semillas aditivas sin cuentas predeterminadas; puertos Docker locales. | Suite Java completa y pruebas de configuración aprobadas; no se ejecutó SQL. |
| 4. Integridad | Bloqueos de reseña, usuario y baño; orden de adquisición; validación de coordenadas y paginación; errores de almacenamiento seguros; nombres y tipos de imagen controlados; rechazo de traversal y symlinks externos; limpieza de archivos propios tras fallo/rollback. | Suite Java completa aprobada; persistencia simulada, sin base real. |
| 5. Limpieza | Eliminación de utilidades y plantillas sin uso; ProblemDetail compartido; consultas Redis de eliminación explícita; perfil con React Query; tipos e imports comprobados; dependencias de build clasificadas; dependencia vulnerable follow-redirects actualizada. | Suite Java, pruebas/build/lint del frontend y empaquetado aprobados. |

## Resultado final de pruebas

- `./gradlew test bootJar --no-daemon`: 125 casos contabilizados, 122 aprobados, 0 fallos, 3 omitidos por requerir PostgreSQL desechable.
- Se mantienen los 60 casos HTTP de JSON-Patch y las pruebas anteriores de PUT, cursores y caché.
- `npm test`: 3 escenarios de recuperación de sesión más el test contenedor, todos aprobados.
- `npm run build`: correcto; aviso existente de bundle mayor de 500 kB.
- `npm run lint`: sin avisos.
- `npm audit --omit=dev`: 0 vulnerabilidades informadas. La auditoría completa mantiene 5 avisos altos en herramientas de desarrollo derivados de picomatch, sin parche publicado: https://github.com/advisories/GHSA-fc5q-39xc-vjpf . No se aplicó un downgrade mayor automático.
- El JAR incluye `keys.p12` como almacén JWT de desarrollo por petición del usuario. La comprobación de diferencias no encuentra errores de whitespace en los archivos trabajados.

## Configuración necesaria y pendientes

- El arranque local no requiere variables ni claves externas. Las sobrescrituras para despliegues se describen en README; los servicios PostgreSQL/Redis y el esquema siguen siendo prerrequisitos.
- Se conserva y reutiliza `src/main/resources/keys.p12` para desarrollo, conforme a la petición posterior del usuario. El historial y el snapshot generado no se han reescrito.
- Falta una verificación con Redis y PostgreSQL reales desechables, especialmente carreras entre procesos y comportamiento de bloqueos. Las pruebas actuales verifican lógica, uso de locks y callbacks con colaboradores simulados.
- Una restricción única de BD para `(user_id, toilet_id)` sería defensa adicional frente a escritores externos. Requiere revisar duplicados y preparar/aprobar migración; no se ha alterado ningún esquema ni dato.
- No se han cambiado las versiones mayores ni SNAPSHOT/RC de Spring Boot y springdoc. Requieren una actualización separada y compatible.
- El banner del baño del mes aún llama al backend sin ciudad. La API exige ciudad; queda pendiente definir qué ciudad debe representar el banner sin cambiar su contrato.
- Se conservan las reglas actuales de autorización de lecturas. Las rutas permitidas por el filtro siguen sujetas a los permisos de método.
- Si logout falla por falta de conexión se limpia el estado local; la revocación remota requiere que el servidor reciba la petición.
- Se aceptan imágenes raster JPEG/PNG/GIF/WebP/BMP/AVIF; SVG activo y archivos arbitrarios se rechazan. La inspección de cabecera no sustituye un análisis antimalware.

## Archivos eliminados

Se eliminaron 22 archivos comprobados sin consumidores; las imágenes subidas existentes se conservaron.

- `src/main/java/gal/usc/etse/es/utils/patch/JsonPatchUtil.java`
- `src/main/java/gal/usc/etse/es/utils/patch/JsonPatchOperation.java`
- `src/main/java/gal/usc/etse/es/utils/patch/JsonPatch.java`
- `src/main/java/gal/usc/etse/es/utils/patch/JsonPatchOperationType.java`
- `src/main/java/gal/usc/etse/es/utils/patch/exceptions/JsonPatchFailedException.java`
- `src/test/java/gal/usc/etse/es/shitandrun/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/mapper/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/model/entity/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/model/enums/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/service/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/dto/response/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/dto/request/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/controller/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/repository/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/exception/.gitkeep`
- `src/main/java/gal/usc/etse/es/shitandrun/config/.gitkeep`
- `src/main/resources/.gitkeep`
- `frontend/src/App.css`
- `frontend/src/assets/react.svg`
- `frontend/src/assets/vite.svg`
- `frontend/src/assets/hero.png`
- `frontend/public/icons.svg`
