# Seller Dashboard: Órdenes y Preguntas V2 (Gradle y npm)

## Desafío

El objetivo de este challenge es entender tus habilidades de código, diseño e IA, tanto en backend como en frontend. Simula a un Product Manager con poco contexto técnico que te pide armar una solución para un problema de negocio.

---

## Contexto

Alex, Product Manager del equipo de Seller Experience, se contactó con tu equipo:

> "Nuestros vendedores nos dicen todo el tiempo que no pueden ver en un solo lugar qué pasa con sus órdenes. Cada vendedor tiene su propio catálogo de productos, y cuando alguien compra, el vendedor necesita saber qué le pidieron, cuántas unidades de cada producto y a qué precio. A veces el mismo comprador pide tres productos distintos de una. Y cuando un comprador tiene una pregunta o un problema con una orden, el vendedor no tiene una forma fácil de verla y contestarle: todo termina en cadenas de mails. Necesitamos una sola herramienta donde los vendedores puedan ver sus órdenes recientes y responder las preguntas de los compradores directamente. Algo simple pero útil. Ah, y el equipo de Ops quiere ver primero las preguntas más importantes, pero la verdad es que todavía no definimos qué significa 'importante'. Eso te lo dejo a vos."

Unos días después, Alex vuelve a escribir:

> "Me olvidé de dos cosas.
>
> La gente de liderazgo pregunta todo el tiempo '¿cómo les está yendo a nuestros vendedores?' y nadie tiene una buena respuesta. Necesitamos *algunos* números básicos en el dashboard. Todavía no sé cuáles; elegí vos unos pocos que de verdad ayuden a un vendedor a decidir qué hacer después.
>
> Y te aviso: el equipo está creciendo rápido. El próximo trimestre voy a sumar 2 o 3 ingenieros nuevos, y la empresa acaba de dar licencias de herramientas de código con IA para todos, así que van a trabajar codo a codo con sus asistentes de IA desde el primer día. Cuando agarren tu código (con sus herramientas al lado), no quiero que pierdan días tratando de entender las convenciones y el razonamiento que vos ya resolviste. Cualquier cosa que los ayude a ellos, y a sus herramientas, a arrancar rápido vale oro."

Tu tarea es construir una **aplicación full stack** (API de backend + interfaz de frontend) que resuelva las necesidades de Alex.

---

## Objetivo #1: API de órdenes y dashboard

- Los vendedores tienen un catálogo de productos que venden. Construí una API de backend que devuelva los datos de órdenes de un vendedor.
- Cada orden puede tener uno o más productos, cada uno con su propia cantidad y su precio unitario al momento de la compra. Una orden también tiene que incluir, como mínimo, datos del comprador, estado de la orden y fecha.
- Las órdenes pasan por distintas etapas durante su ciclo de vida (por ejemplo, una orden nueva no es lo mismo que una que se está enviando o una que ya se entregó). Las etapas y las transiciones válidas quedan a tu criterio.
- Construí un dashboard de frontend que liste las órdenes recientes del vendedor, con la posibilidad de filtrar o buscar (por ejemplo, por estado, rango de fechas o comprador).
- Incluí un dataset precargado que muestre el sistema funcionando con escenarios realistas (varios productos, órdenes en distintas etapas, etc.). Se tiene que poder cargar con un script, un archivo seed o algún mecanismo parecido.
- Cualquier otro campo de datos o elemento de UI que haga falta para que el sistema sea funcional y profesional queda a tu criterio.

> **Alex:** "Una cosa: los datos de las órdenes son **muy** sensibles. Son facturación, datos de contacto de compradores, márgenes. Cada vendedor tiene que ver sus propias órdenes y nada más. Si un vendedor llega a ver datos de otro, eso es un incidente legal, no un bug. Así que, por favor, sé conservador con cómo manejás el acceso a esto."

> **Alex:** "Además, todos los años en Black Friday y Navidad el tráfico explota: tenemos picos de unas 10 veces el volumen normal, con todo el mundo comprando a la vez. El año pasado tuvimos un incidente grave en Black Friday y, la verdad, el equipo estuvo horas sin tener idea de qué estaba pasando. Estábamos a ciegas. El sistema no necesita bancarse ese volumen *hoy*, pero no quiero enterarme en noviembre de que hay que reescribir todo, o pasar otra vez por lo mismo. Tenelo en cuenta cuando elijas cómo construir y monitorear las cosas."

---

## Objetivo #2: Preguntas de compradores

- Los compradores pueden dejar preguntas o comentarios en sus órdenes. Cada pregunta tiene que estar vinculada a una orden e incluir, como mínimo, un texto. El comprador puede hacer referencia a un producto puntual dentro de la orden.
- Los vendedores tienen que poder ver las preguntas de cada orden y responderlas desde el frontend.
- Las preguntas tienen un ciclo de vida (abierta / resuelta / lo que te parezca adecuado). A Operaciones solo le importan las que no están resueltas.
- Operaciones necesita que las preguntas sin resolver vengan **ordenadas por importancia**. El equipo de negocio no tiene una fórmula definida: vos decidís e implementás la lógica (por ejemplo, valor de la orden, tiempo de espera, categoría del producto, palabras clave). Queremos ver cómo manejás esta ambigüedad.

> **Alex:** "Ojo con esto: las preguntas de los compradores son texto libre que escribe cualquiera con internet. Tuvimos casos de compradores que pegaron cosas raras ahí y terminaron apareciendo en el dashboard del vendedor. No quiero ni pensar qué pasa si alguien se quiere hacer el vivo."

> **Alex:** "Ah, algo que siempre me olvido de decir. Tenemos un montón de preguntas en el sistema, pero en la práctica los vendedores casi nunca miran nada de más de un mes. Las preguntas viejas ya están respondidas o directamente ya no importan. Me mataría ver que el dashboard se pone lento o que suben los costos solo porque cargamos años de historial cada vez que alguien abre la página."

---

## Objetivo #3: Sistema de notificaciones flexible

- Cuando tu lógica clasifica una pregunta como "Prioridad alta" o "Crítica", el sistema tiene que disparar una notificación.
- Requerimiento actual: mandarle un **mail** al vendedor (simulalo con un log por consola).
- Marketing nos avisó que la semana que viene van a querer alertas por **Slack**, y la siguiente por **SMS**. Diseñá en consecuencia.

---

## Objetivo #4: Métricas del vendedor (Seller Insights)

- El dashboard tiene que incluir un conjunto chico de números que ayuden al vendedor a responder *"¿cómo le está yendo a mi tienda esta semana?"* y que le den a la gente de liderazgo de Ops una lectura rápida de la salud de un vendedor.
- Implementá al menos un endpoint de backend que devuelva métricas agregadas de un vendedor. Vos decidís *cuáles*: elegí las que de verdad lleven a tomar una decisión (por ejemplo, órdenes por estado, productos más vendidos, tiempo promedio de respuesta a preguntas, tendencia de facturación, backlog de preguntas sin resolver).
- Mostrá al menos dos de esas métricas en el frontend, con el formato visual que prefieras (cards, mini gráficos, etc.).
- Pensalo bien: los números de vanidad no le sirven a nadie.

> **Alex:** "Un número suelto de 'esta semana' no le dice mucho a un vendedor. Lo que quieren saber es si les va mejor o peor que la semana pasada, y hacia dónde va la tendencia en el último mes, más o menos. La pregunta que realmente me hacen es '¿la línea sube o baja?'."

> **Alex:** "Una cosa más sobre estos números: algunos pueden estar un poco desactualizados y no pasa nada. 'La facturación de la semana pasada' no necesita actualizarse al segundo. Pero cosas como la cantidad de preguntas sin resolver se tienen que sentir en vivo: si un vendedor responde una pregunta y refresca, no la puede seguir viendo como pendiente. Lo que de verdad no quiero es que el dashboard se ponga lento porque un vendedor tiene años de historial encima. Tenemos vendedores con cientos de miles de órdenes."

---

## Uso de herramientas

**Herramientas permitidas:** podés usar, y te alentamos a que uses, herramientas de IA generativa, IDEs agénticos y otras herramientas de asistencia de código para generar ideas o código. **Esto es parte de lo que evaluamos.** Nos interesa cómo colaborás con la IA, no solo si la usás.

## Documentación y visión estratégica

Incluí un README que cubra:

- Cómo configurar y levantar la aplicación (backend y frontend).

## Notas técnicas

- Podés usar el stack tecnológico que prefieras (lenguaje, framework, base de datos).
- No hace falta una base de datos externa; podés usar persistencia en memoria o archivos locales. Igual, tu enfoque de persistencia tiene que soportar las relaciones entre las distintas entidades del sistema.
- Dalo todo.
