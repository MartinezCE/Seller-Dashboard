# Backend Architecture Audit — Technical Challenge

Quiero que realices una auditoría técnica completa del backend de este proyecto, utilizando como referencia obligatoria las reglas de arquitectura y convenciones definidas a continuación.

## Contexto

El proyecto está desarrollado con Java y Spring Boot.

La arquitectura definida es por capas bajo el paquete raíz:

`com.hackerrank.challenge`

El objetivo es garantizar que el backend cumpla con las convenciones establecidas, mantenga una correcta separación de responsabilidades y evite malas prácticas de diseño.

## 1. Arquitectura y convenciones obligatorias

### Organización de paquetes

La estructura debe respetar la siguiente organización:

- `controller`
- `service`
- `repository`
- `dto`
- `mapper`
- `domain`
- `service/scoring`
- `service/notification`
- `config`

Los paquetes `dto` y `mapper` se incorporan progresivamente desde los hitos 2 y 3.

Verificar que las clases estén ubicadas correctamente y que las dependencias entre capas respeten la arquitectura.

### Controllers

- Los controllers deben encargarse exclusivamente de la exposición de endpoints HTTP.
- No deben contener lógica de negocio.
- No deben acceder directamente a repositories.
- Deben delegar las operaciones en services.
- Deben utilizar DTOs para entrada y salida de datos.
- Deben respetar los códigos HTTP correspondientes.
- Deben evitar lógica de transformación compleja.

### Services

- Los services deben contener la lógica de negocio.
- Deben ser clases concretas.
- Crear interfaces solamente cuando exista una variación real de implementación o una necesidad arquitectónica justificada.
- Evitar interfaces creadas únicamente para replicar patrones innecesarios.
- La inyección de dependencias debe realizarse exclusivamente por constructor.
- No utilizar `@Autowired` en campos.
- Verificar el uso correcto de `@Transactional`.
- Evitar que los services dependan directamente de controllers.

### Repositories

- Deben encargarse exclusivamente del acceso a datos.
- No deben contener lógica de negocio.
- Verificar el uso correcto de Spring Data JPA.
- Revisar consultas customizadas, relaciones, joins y posibles problemas N+1.
- Evaluar el uso de índices y restricciones cuando corresponda.
- Verificar que las consultas respeten las reglas de aislamiento entre vendedores, si aplica.

### DTOs

- Los DTOs deben implementarse utilizando Java records.
- Deben incorporar Bean Validation cuando corresponda.
- Las entidades JPA nunca deben exponerse directamente en la API.
- Verificar que los DTOs de request y response tengan responsabilidades claras.
- Evitar DTOs innecesariamente genéricos.
- Verificar las validaciones de entrada y sus mensajes.

### Mappers

- Utilizar MapStruct para el mapeo entre entidades y DTOs.
- Configurar `unmappedTargetPolicy = ERROR`.
- Verificar que no existan mapeos manuales innecesarios.
- Detectar campos omitidos, conversiones incorrectas o mapeos ambiguos.
- Evitar introducir lógica de negocio dentro de los mappers.

### Entidades JPA

- Deben permanecer dentro del paquete `domain`.
- No deben exponerse directamente en los endpoints.
- Verificar las relaciones entre entidades.
- Revisar el uso de `FetchType.LAZY` y `FetchType.EAGER`.
- Detectar problemas de cascadas, ciclos de serialización y relaciones innecesarias.
- Verificar la consistencia entre entidades y migraciones de Flyway.

### Lombok

- El uso de Lombok debe limitarse a `@Getter` y anotaciones de constructores.
- `@Data` está prohibido.
- Detectar setters innecesarios.
- Revisar si existen problemas con `equals`, `hashCode` o `toString` en entidades JPA.

### Manejo de errores

- Los errores de API deben representarse mediante `ProblemDetail`, conforme a RFC 7807.
- El manejo de errores debe estar centralizado en `GlobalExceptionHandler`.
- Verificar que las excepciones de negocio se traduzcan correctamente a respuestas HTTP.
- Evitar exponer stack traces, detalles internos o información sensible.
- Revisar el manejo de errores de validación.
- Detectar excepciones genéricas o capturas innecesarias.

### Arquitectura adicional

Auditar también:

- Estrategias de scoring en `service/scoring`.
- Canales de notificación, dispatcher, eventos y jobs en `service/notification`.
- Configuraciones en `config`.
- Correcta aplicación de patrones de diseño.
- Separación de responsabilidades.
- Acoplamiento entre clases.
- Cohesión de los componentes.
- Consistencia de las transacciones.
- Concurrencia y posibles race conditions.
- Idempotencia cuando corresponda.

## 2. Fase de auditoría

Realizá una inspección completa del código fuente.

No te limites a revisar nombres de clases o estructura de carpetas.

Analizá las implementaciones reales, las dependencias y los flujos de ejecución.

Identificá:

- Incumplimientos de las convenciones.
- Problemas de diseño.
- Problemas de mantenibilidad.
- Errores potenciales.
- Riesgos de seguridad.
- Problemas de consistencia de datos.
- Sobreingeniería.
- Abstracciones innecesarias.
- Código duplicado.
- Posibles regresiones.

No inventes problemas ni marques como incorrecta una decisión que sea válida y esté justificada.

## 3. Clasificación de hallazgos

Clasificá cada hallazgo según su severidad:

- Critical: vulnerabilidades graves o corrupción de datos.
- High: incumplimientos arquitectónicos importantes o errores funcionales graves.
- Medium: problemas de mantenibilidad, diseño o eficiencia.
- Low: mejoras menores de calidad o consistencia.

Cada hallazgo debe incluir:

- ID.
- Severidad.
- Archivo y ubicación.
- Regla incumplida.
- Descripción del problema.
- Impacto.
- Solución recomendada.

## 4. Reporte

Generá un documento:

`backend-audit-report.md`

Debe contener:

1. Resumen ejecutivo.
2. Evaluación general de la arquitectura.
3. Nivel de cumplimiento de las convenciones.
4. Hallazgos clasificados por severidad.
5. Evidencias concretas del código.
6. Recomendaciones.
7. Plan de remediación priorizado.

## 5. Restricciones

Durante esta auditoría:

- No modificar código.
- No modificar configuraciones.
- No agregar dependencias.
- No eliminar funcionalidades.
- No cambiar contratos de API.
- No modificar migraciones.
- No realizar refactors.
- No corregir automáticamente los hallazgos.

La auditoría debe ser exclusivamente diagnóstica.

## 6. Verificaciones adicionales

- Revisá los tests: que cubran reglas de negocio, errores, límites y aislamiento entre vendedores, y que fallen si se rompe la lógica. No rompas código para comprobarlo; si no está demostrado, indicá "no verificado".
- Verificá que ningún GET modifique datos, que las URLs no tengan verbos, que los códigos HTTP sean correctos, que no haya dependencias sin usar ni compilados commiteados y que las entradas se validen (regex con anclas, longitudes, tipos).
- Cada punto va como cumple, parcial, no cumple o no verificado, con evidencia. No marques "cumple" sin haberlo comprobado.
- Si una regla de este prompt contradice AGENTS.md o el plan, reportalo como conflicto y preguntame; no lo cuentes como incumplimiento.
- No uses git. El único archivo que podés crear es docs/backend-audit-report.md.

Al finalizar, esperá mi aprobación del plan de remediación antes de realizar cualquier modificación.

El objetivo es asegurar un backend profesional, consistente con las convenciones definidas y adecuado para un challenge técnico de Mercado Pago, sin introducir sobreingeniería.