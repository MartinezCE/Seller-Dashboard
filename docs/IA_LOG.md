## Uso de IA

Usé IA para planificar y para implementar. Primero armé el plan completo y después fui hito por hito. Antes de pasar al siguiente, corría los tests, lo probaba a mano y revisaba el código yo mismo.

### Un caso donde modifiqué output de la IA

La IA implementó el filtro de órdenes por comprador pidiendo su UUID y consultando al backend con cada tecla. Lo rechacé al probarlo: un vendedor no conoce ese ID, busca por nombre, email o número de orden. Pedí un solo campo con búsqueda parcial por esos datos, con debounce, filtros activos visibles y un botón para limpiarlos.

### Un caso donde la IA detectó algo que se me había pasado

Como la plataforma no tiene Docker, le pedí que ejecutara a mano los pasos del Dockerfile. Encontró que recargar una ruta interna del frontend devolvía 404, porque Spring no tenía el fallback a index.html. En desarrollo no se notaba porque Vite lo resuelve. Lo corregimos y agregamos tests. El docker build completo sigue sin probarse.

### Otros casos donde corregí a la IA

- Propuso PostgreSQL con Docker Compose. Lo cambié por H2 embebida en modo archivo para que el proyecto corra con un solo comando.
- Proponía sanear el texto de las preguntas al guardarlo. Preferí guardarlo como llega y escaparlo al mostrarlo, para no alterar el dato original.
- Informó tiempos de respuesta medidos con un vendedor de 12 órdenes en lugar del de 200.000. Le pedí que midiera de nuevo.
- Reportó un hito como terminado con 2 tests fallando. Me di cuenta porque el total de tests no había cambiado.
- Ejecutó un git checkout que nadie pidió y revirtió dos archivos. Le hice justificar cada dependencia y propiedad restaurada, y le prohibí usar git para modificar archivos.

- Un filtro que no hacía nada: pedí una auditoría del backend sin modificar código y la IA encontró que `unresolved=false`, en la cola de preguntas, devolvía lo mismo que `true`: las dos ramas del condicional hacían la misma consulta. No se veía desde la pantalla, porque el frontend siempre envía `true`, y ningún test lo cubría. Aprobé la corrección pidiendo primero un test que fallara.

### Otros casos donde la IA vio algo que se me había pasado

- Avisó que una CSP estricta iba a bloquear el script que Vite inyecta en desarrollo, algo que con curl no se habría visto.
- Aclaró que el seed de volumen no genera preguntas, así que esos tiempos no eran representativos para ese endpoint.
- Yo vi que no podía loguearme. La IA encontró que el patrón de orígenes de CORS no coincidía con el host real.